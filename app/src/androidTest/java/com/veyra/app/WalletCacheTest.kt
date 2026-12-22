package com.veyra.app

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.veyra.app.core.DeviceVault
import com.veyra.app.core.SessionStore
import com.veyra.app.data.local.WalletCache
import com.veyra.app.data.local.WalletDatabase
import com.veyra.app.data.local.WalletSnapshot
import com.veyra.app.data.remote.AccountRequestFailure
import com.veyra.app.data.remote.TokenDto
import com.veyra.app.data.remote.TransactionPage
import com.veyra.app.data.remote.TransactionRow
import com.veyra.app.data.repository.RemoteBankRepository
import com.veyra.app.di.BankModule
import com.veyra.app.di.NetworkModule
import com.veyra.app.domain.repository.BankAccount
import com.veyra.app.domain.repository.BankOverview
import com.veyra.app.domain.repository.BankUser
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WalletCacheTest {
    private val name = "test-${UUID.randomUUID()}"
    private val context =
        object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getSharedPreferences(key: String, mode: Int) =
                baseContext.getSharedPreferences("$name-$key", Context.MODE_PRIVATE)
        }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val vault = DeviceVault(context)
    private lateinit var db: WalletDatabase
    private lateinit var session: SessionStore
    private lateinit var cache: WalletCache
    private val overview =
        BankOverview(
            BankUser(42, "user@example.test"),
            listOf(BankAccount(7, "PLN", "1234.50".toBigDecimal(), "Savings")),
        )

    private fun connect() {
        db = Room.databaseBuilder(context, WalletDatabase::class.java, name).build()
        session = SessionStore(scope, vault = vault) { 1000L }
        cache = WalletCache(db.wallet(), vault, session)
    }

    @Before
    fun setUp() {
        connect()
        session.open(TokenDto("access", "bearer", 300, "refresh", 600))
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
        context.deleteDatabase(name)
        context.deleteSharedPreferences("$name-veyra_device")
    }

    @Test
    fun dashboardReadsServerThenRoomThenNewServerBalance() = runBlocking {
        val balance = AtomicReference<String?>("1234.50")
        val client =
            NetworkModule.client()
                .newBuilder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    check(
                        request.method == "GET" &&
                            request.header("Authorization") == "Bearer access"
                    )
                    val current = balance.get() ?: throw IOException("offline")
                    val body =
                        when (request.url.encodedPath) {
                            "/users/me" -> """{"id":42,"email":"user@example.test"}"""
                            "/accounts" ->
                                """[{"account_id":7,"currency":"PLN","balance":"$current","name":"Savings","is_default":true}]"""
                            else -> error("Unexpected API request")
                        }
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody())
                        .build()
                }
                .build()
        val retrofit = NetworkModule.retrofit(client)
        val bank =
            RemoteBankRepository(
                BankModule.bankApi(retrofit),
                BankModule.fxApi(retrofit),
                BankModule.accountDeviceApi(retrofit),
                session,
                vault,
                cache,
            )
        assertEquals(overview, bank.overview())
        balance.set(null)
        val offline = bank.overview()
        assertNotNull(offline.cachedAt)
        assertEquals(overview.accounts, offline.accounts)
        balance.set("234.50")
        val synced = bank.overview()
        assertNull(synced.cachedAt)
        assertEquals("234.50", synced.accounts.single().balance.toPlainString())
    }

    @Test
    fun restoredSessionReadsEncryptedSnapshotAndRefreshesIt() = runBlocking {
        assertEquals(overview, cache.overview { overview })
        val owner = requireNotNull(session.state.value.cacheId)
        val row = requireNotNull(db.wallet().find(owner, "overview"))
        assertFalse(row.ciphertext.contains(overview.user.email))
        assertFalse(row.ciphertext.contains("1234.50"))
        db.close()
        connect()
        val offline = cache.overview { throw IOException() }
        assertEquals(overview.copy(cachedAt = row.savedAt), offline)
        val empty = overview.copy(accounts = emptyList())
        assertNull(cache.overview { empty }.cachedAt)
        assertTrue(cache.overview { throw IOException() }.accounts.isEmpty())
    }

    @Test
    fun historyKeepsFiltersAndCursorsSeparateAndPropagatesRejections() = runBlocking {
        val query = listOf("PLN", "7", null)
        val row =
            TransactionRow(
                "tx",
                "transfer",
                "2026-01-01T10:00:00Z",
                "rent",
                7,
                8,
                "PLN",
                "PLN",
                "10.00",
                "10.00",
            )
        val page = TransactionPage(listOf(row), "next")
        cache.transactions(query) { page }
        val offline = cache.transactions(query) { throw IOException() }
        assertEquals(page, offline.value)
        assertNotNull(offline.cachedAt)
        for (different in listOf(listOf("EUR", "7", null), listOf("PLN", "7", "next"))) {
            assertTrue(
                runCatching { cache.transactions(different) { throw IOException() } }
                    .exceptionOrNull() is IOException
            )
        }
        val denied = AccountRequestFailure("invalid_token", 401, null)
        assertEquals(
            denied,
            runCatching { cache.transactions(query) { throw denied } }.exceptionOrNull(),
        )
    }

    @Test
    fun logoutPurgesRowsAndAnotherSessionCannotReadThem() = runBlocking {
        val observer = scope.launch { cache.watchSessions() }
        val owner = requireNotNull(session.state.value.cacheId)
        cache.overview { overview }
        session.close()
        session.open("someone-else")
        assertTrue(
            runCatching { cache.overview { throw IOException() } }.exceptionOrNull() is IOException
        )
        withTimeout(5000) { while (db.wallet().find(owner, "overview") != null) delay(25) }
        observer.cancel()
    }

    @Test
    fun lateResponsesAndTamperedSnapshotsCannotCrossSessions() = runBlocking {
        val old = requireNotNull(session.state.value.cacheId)
        cache.overview { overview }
        val saved = requireNotNull(db.wallet().find(old, "overview"))
        assertTrue(
            runCatching {
                    cache.overview {
                        session.open("new")
                        overview
                    }
                }
                .isFailure
        )
        val current = requireNotNull(session.state.value.cacheId)
        assertNull(db.wallet().find(current, "overview"))
        db.wallet().save(saved.copy(sessionId = current))
        assertTrue(
            runCatching { cache.overview { throw IOException() } }.exceptionOrNull() is IOException
        )
    }

    @Test
    fun paginationLimitRetainsTheDashboard() = runBlocking {
        val owner = requireNotNull(session.state.value.cacheId)
        cache.overview { overview }
        repeat(101) {
            db.wallet().save(WalletSnapshot(owner, "history:$it", it.toLong(), "payload"))
        }
        assertNull(db.wallet().find(owner, "history:0"))
        assertNotNull(db.wallet().find(owner, "history:100"))
        assertNotNull(db.wallet().find(owner, "overview"))
    }
}
