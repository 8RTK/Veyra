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

    private fun Tokens.hasValidAccess(): Boolean = accessDeadline == null || now() < accessDeadline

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
        return tokens?.takeIf { it.hasValidAccess() }?.access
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

    @Synchronized
    fun open(response: TokenDto) = start(readTokens(response))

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

    private fun persistSession(pair: Tokens, cacheId: String) {
        val store = vault ?: return
        if (pair.refresh == null || pair.refreshDeadline == null || pair.accessDeadline == null) {
            store.clearSession()
            return
        }

        val offset = wallTime() - now()
        try {
            store.saveSession(
                SavedSession(
                    access = pair.access,
                    refresh = pair.refresh,
                    accessUntil = offset + pair.accessDeadline,
                    refreshUntil = offset + pair.refreshDeadline,
                    cacheId = cacheId,
                )
            )
        } catch (error: Exception) {
            close(expired = true)
            throw error
        }
    }

    private fun install(pair: Tokens, generation: Long, cacheId: String, persist: Boolean = true) {
        if (persist) persistSession(pair, cacheId)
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
    internal fun reject(generation: Long, access: String) {
        if (state.value.generation == generation && tokens?.access == access) {
            close(expired = true)
        }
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
            if (pair.hasValidAccess()) pair.access else refresh(generation, pair.access)
        return try {
            block("Bearer $access")
        } catch (failure: HttpException) {
            if (!rejected(failure)) throw failure
            val refreshed = refresh(generation, access, failure)
            try {
                block("Bearer $refreshed")
            } catch (retryFailure: HttpException) {
                if (rejected(retryFailure)) reject(generation, refreshed)
                throw retryFailure
            }
        }
    }

    private suspend fun refresh(
        generation: Long,
        rejectedAccess: String,
        failure: HttpException? = null,
    ): String =
        rotation.withLock {
            val current =
                synchronized(this) {
                    expireIfNeeded()
                    check(state.value.generation == generation) { "Session changed" }
                    checkNotNull(tokens)
                }
            if (current.access != rejectedAccess && current.hasValidAccess()) {
                return@withLock current.access
            }
            val refresh = current.refresh
            if (api == null || refresh == null) {
                reject(generation, current.access)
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
                        if (error.code() == 401) reject(generation, current.access)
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

    suspend fun logoutRemote() {
        val generation = state.value.generation
        rotation.withLock {
            try {
                // Capture the session before waiting, but read its token after any rotation.
                val refresh =
                    synchronized(this) {
                        if (state.value.generation != generation) return
                        vault?.clearSession()
                        tokens?.refresh
                    }
                if (refresh != null) api?.logout(RefreshRequest(refresh))
            } finally {
                synchronized(this) {
                    if (state.value.generation == generation) close()
                }
            }
        }
    }

    private companion object {
        fun defaultScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
