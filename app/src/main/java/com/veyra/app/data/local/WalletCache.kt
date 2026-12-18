package com.veyra.app.data.local

import com.google.gson.Gson
import com.veyra.app.core.DeviceVault
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.TransactionPage
import com.veyra.app.domain.repository.BankOverview
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class WalletRead<T>(val value: T, val cachedAt: Long? = null)

/** Only successful GET responses are eligible. Mutations never enter this store. */
@Singleton
class WalletCache
@Inject
constructor(
    private val dao: WalletDao,
    private val vault: DeviceVault,
    private val session: SessionStore,
) {
    private val gson = Gson()
    private val writes = Mutex()

    suspend fun watchSessions() {
        session.state.collect {
            writes.withLock { bestEffort { dao.discardOtherSessions(session.state.value.cacheId) } }
        }
    }

    suspend fun overview(fetch: suspend () -> BankOverview): BankOverview {
        val result = load("overview", BankOverview::class.java, fetch)
        return result.value.copy(cachedAt = result.cachedAt)
    }

    suspend fun transactions(
        parameters: List<String?>,
        fetch: suspend () -> TransactionPage,
    ): WalletRead<TransactionPage> {
        // Keep filters, free text and pagination cursors out of SQLite indexes.
        val encoded = gson.toJson(parameters)
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray())
        val key = android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
        return load("history:$key", TransactionPage::class.java, fetch)
    }

    private suspend fun <T : Any> load(
        lookup: String,
        type: Class<T>,
        fetch: suspend () -> T,
    ): WalletRead<T> {
        val owner = checkNotNull(session.state.value.cacheId)
        val result =
            try {
                fetch()
            } catch (failure: IOException) {
                currentCoroutineContext().ensureActive()
                if (session.token() == null || session.state.value.cacheId != owner) throw failure
                val saved = bestEffort {
                    val row = dao.find(owner, lookup) ?: return@bestEffort null
                    val json = vault.openSnapshot(row.ciphertext, "$owner:$lookup:${row.savedAt}")
                    WalletRead(requireNotNull(gson.fromJson(json, type)), row.savedAt)
                }
                if (session.token() == null || session.state.value.cacheId != owner) throw failure
                return saved ?: throw failure
            }

        writes.withLock {
            check(session.state.value.cacheId == owner)
            bestEffort {
                val now = System.currentTimeMillis()
                val ciphertext = vault.sealSnapshot(gson.toJson(result), "$owner:$lookup:$now")
                dao.save(WalletSnapshot(owner, lookup, now, ciphertext))
            }
        }
        check(session.state.value.cacheId == owner)
        return WalletRead(result)
    }

    // A failed cache write must not turn a successful server response into a failed request.
    private suspend fun <T> bestEffort(block: suspend () -> T): T? =
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
}
