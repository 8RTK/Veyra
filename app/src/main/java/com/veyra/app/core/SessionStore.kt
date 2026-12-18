package com.veyra.app.core

import android.os.SystemClock
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.RefreshRequest
import com.veyra.app.data.remote.TokenDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException

data class SessionState(
    val generation: Long = 0,
    val authenticated: Boolean = false,
    val expired: Boolean = false,
    internal val cacheId: String? = null,
)

@Singleton
class SessionStore
internal constructor(
    private val scope: CoroutineScope,
    private val api: BankApi? = null,
    private val vault: DeviceVault? = null,
    private val wallTime: () -> Long = System::currentTimeMillis,
    private val now: () -> Long,
) {
    @Inject
    constructor(
        api: BankApi,
        vault: DeviceVault,
    ) : this(defaultScope(), api, vault, now = { SystemClock.elapsedRealtime() })

    internal constructor() : this(defaultScope(), now = { SystemClock.elapsedRealtime() })

    private class Tokens(
        val access: String,
        val accessDeadline: Long?,
        val refresh: String?,
        val refreshDeadline: Long?,
    ) {
        val sessionDeadline
            get() = refreshDeadline ?: accessDeadline
    }

    private var tokens: Tokens? = null
    private val rotation = Mutex()
    private var expiry: Job? = null
    private val mutableState = MutableStateFlow(SessionState())
    val state = mutableState.asStateFlow()

    init {
        vault?.readSession()?.let { saved ->
            val wall = wallTime()
            if (saved.refreshUntil <= wall) {
                close(expired = true)
            } else {
                val elapsed = now()
                val pair =
                    Tokens(
                        saved.access,
                        elapsed + (saved.accessUntil - wall).coerceAtLeast(0),
                        saved.refresh,
                        elapsed + (saved.refreshUntil - wall),
                    )
                start(pair, persist = false, cacheId = saved.cacheId)
            }
        }
    }

    @Synchronized
    fun token(): String? {
        expireIfNeeded()
        return tokens?.takeUnless { it.accessDeadline?.let { end -> now() >= end } == true }?.access
    }

    @Synchronized
    fun expireIfNeeded() {
        if (tokens?.sessionDeadline?.let { now() >= it } == true) close(expired = true)
    }

    @Synchronized
    fun open(value: String, expiresInSeconds: Long? = null) {
        require(value.isNotBlank())
        start(Tokens(value, expiresInSeconds?.let(::deadline), null, null))
    }

    @Synchronized fun open(response: TokenDto) = start(readTokens(response))

    private fun deadline(seconds: Long): Long {
        require(seconds in 1..Long.MAX_VALUE / 1000)
        return Math.addExact(now(), seconds * 1000)
    }

    private fun readTokens(response: TokenDto): Tokens {
        require(response.type == "bearer")
        val access = requireNotNull(response.token).also { require(it.isNotBlank()) }
        val refresh = response.refreshToken?.also { require(it.isNotBlank()) }
        return Tokens(
            access,
            deadline(requireNotNull(response.expiresIn)),
            refresh,
            refresh?.let { deadline(requireNotNull(response.refreshExpiresIn)) },
        )
    }

    private fun start(
        pair: Tokens,
        persist: Boolean = true,
        cacheId: String = UUID.randomUUID().toString(),
    ) {
        val generation = mutableState.value.generation + 1
        install(pair, generation, cacheId, persist)
        mutableState.value = SessionState(generation, true, cacheId = cacheId)
    }

    private fun install(pair: Tokens, generation: Long, cacheId: String, persist: Boolean = true) {
        if (vault != null && persist) {
            if (
                pair.refresh != null && pair.refreshDeadline != null && pair.accessDeadline != null
            ) {
                val offset = wallTime() - now()
                try {
                    vault.saveSession(
                        SavedSession(
                            pair.access,
                            pair.refresh,
                            offset + pair.accessDeadline,
                            offset + pair.refreshDeadline,
                            cacheId,
                        )
                    )
                } catch (error: Exception) {
                    close(expired = true)
                    throw error
                }
            } else vault.clearSession()
        }
        expiry?.cancel()
        tokens = pair
        expiry =
            pair.sessionDeadline?.let { end ->
                scope.launch {
                    delay((end - now()).coerceAtLeast(0).milliseconds)
                    synchronized(this@SessionStore) {
                        if (mutableState.value.generation == generation) expireIfNeeded()
                    }
                }
            }
    }

    @Synchronized
    fun close(expired: Boolean = false) {
        expiry?.cancel()
        expiry = null
        tokens = null
        mutableState.value = SessionState(mutableState.value.generation + 1, expired = expired)
        vault?.clearSession()
    }

    @Synchronized
    fun reject(value: String) {
        if (tokens?.access == value) close(expired = true)
    }

    suspend fun <T> authorized(
        rejected: (HttpException) -> Boolean = { it.code() == 401 },
        block: suspend (String) -> T,
    ): T {
        val (generation, pair) =
            synchronized(this) {
                expireIfNeeded()
                state.value.generation to checkNotNull(tokens)
            }
        val access =
            if (pair.accessDeadline?.let { now() >= it } == true) refresh(generation, pair)
            else pair.access
        return try {
            block("Bearer $access")
        } catch (failure: HttpException) {
            if (!rejected(failure)) throw failure
            val refreshed = refresh(generation, pair, access, failure)
            try {
                block("Bearer $refreshed")
            } catch (retryFailure: HttpException) {
                if (rejected(retryFailure)) reject(refreshed)
                throw retryFailure
            }
        }
    }

    private suspend fun refresh(
        generation: Long,
        original: Tokens,
        rejectedAccess: String = original.access,
        failure: HttpException? = null,
    ): String =
        rotation.withLock {
            val current =
                synchronized(this) {
                    expireIfNeeded()
                    check(state.value.generation == generation) { "Session changed" }
                    checkNotNull(tokens)
                }
            if (
                current.access != rejectedAccess &&
                    current.accessDeadline?.let { now() < it } != false
            ) {
                return@withLock current.access
            }
            val refresh = current.refresh
            if (api == null || refresh == null) {
                reject(current.access)
                throw failure ?: IllegalStateException("Session expired")
            }
            // The server can rotate the token even if the requesting screen is dismissed.
            withContext(NonCancellable) {
                val replacement =
                    try {
                        readTokens(api.refresh(RefreshRequest(refresh))).also {
                            requireNotNull(it.refresh)
                        }
                    } catch (error: HttpException) {
                        if (error.code() == 401) reject(current.access)
                        throw error
                    }
                synchronized(this@SessionStore) {
                    check(state.value.generation == generation && tokens === current) {
                        "Session changed"
                    }
                    install(replacement, generation, checkNotNull(state.value.cacheId))
                }
                replacement.access
            }
        }

    suspend fun logoutRemote() =
        rotation.withLock {
            val (generation, refresh) =
                synchronized(this) { state.value.generation to tokens?.refresh }
            try {
                vault?.clearSession()
                if (refresh != null) api?.logout(RefreshRequest(refresh))
            } finally {
                synchronized(this) { if (state.value.generation == generation) close() }
            }
        }

    private companion object {
        fun defaultScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
