package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.FxRepository
import com.veyra.app.presentation.v2.*
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AccountDeviceServiceTest {
    @Test
    fun reauthenticationKeepsTheOriginalErrorAfterSessionInspection() = runTest {
        val session = SessionStore()
        session.open("test")
        val service = AccountDeviceService(fake<V2Api> { _, _ -> error("unused") }, session)
        val failure =
            runCatching {
                    service.call<Unit> { throw unauthorized("password_reauthentication_failed") }
                }
                .exceptionOrNull() as AccountRequestFailure
        assertEquals(401, failure.status)
        assertEquals("password_reauthentication_failed", failure.code)
        assertTrue(session.state.value.authenticated)
    }

    private inline fun <reified T> fake(crossinline call: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args
            ->
            call(method.name, args ?: emptyArray())
        } as T

    private fun unauthorized(code: String) =
        HttpException(Response.error<Any>(401, "{\"detail\":\"$code\"}".toResponseBody()))

    @Test
    fun reauthentication401PreservesSessionButJwt401ClearsIt() = runTest {
        val session = SessionStore()
        session.open("test")
        val api = fake<V2Api> { _, _ -> error("unused") }
        val service = AccountDeviceService(api, session)
        try {
            service.call<Unit> { throw unauthorized("password_reauthentication_failed") }
        } catch (_: AccountRequestFailure) {}
        assertTrue(session.state.value.authenticated)
        try {
            service.call<Unit> { throw unauthorized("invalid_token") }
        } catch (_: AccountRequestFailure) {}
        assertFalse(session.state.value.authenticated)
    }

    @Test
    fun publicPinFailureDoesNotCloseOtherSession() = runTest {
        val session = SessionStore()
        session.open("test")
        val service = AccountDeviceService(fake<V2Api> { _, _ -> error("unused") }, session)
        try {
            service.call<Unit>(false) { throw unauthorized("pin_authentication_failed") }
        } catch (_: AccountRequestFailure) {}
        assertTrue(session.state.value.authenticated)
    }

    @Test
    fun transferRetryPreservesBodyAndKeyAndClearsOnLogout() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val accounts = listOf(FxAccount(1, "PLN", "100"), FxAccount(2, "PLN", "0"))
            val requests = mutableListOf<Pair<String, TransferRequest>>()
            val api =
                fake<V2Api> { method, args ->
                    when (method) {
                        "transfers" -> emptyList<Transfer>()
                        "transfer" -> {
                            requests += (args[1] as String) to (args[2] as TransferRequest)
                            if (requests.size == 1) throw IOException()
                            Transfer(
                                "operation",
                                1,
                                2,
                                "PLN",
                                "10.00",
                                null,
                                "90",
                                "10",
                                "2026-11-18T12:00:00Z",
                            )
                        }
                        else -> error(method)
                    }
                }
            val fx =
                fake<FxRepository> { method, _ ->
                    if (method == "accounts") accounts else error(method)
                }
            val model = AccountsViewModel(AccountDeviceService(api, session), fx, session)
            session.open("test")
            runCurrent()
            model.prepare(1, 2, "10,00", "")
            model.confirm()
            runCurrent()
            assertTrue(model.state.value.uncertain)
            model.prepare(1, 2, "20", "different")
            model.confirm()
            runCurrent()
            assertEquals(2, requests.size)
            assertEquals(requests.first(), requests.last())
            assertNull(model.state.value.pending)
            assertEquals("operation", model.state.value.history.single().id)
            session.close()
            runCurrent()
            assertTrue(model.state.value.accounts.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun transferRejectsSameAccountAndDifferentCurrency() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            val api = fake<V2Api> { _, _ -> emptyList<Transfer>() }
            val fx =
                fake<FxRepository> { _, _ ->
                    listOf(FxAccount(1, "PLN", "100"), FxAccount(2, "EUR", "100"))
                }
            val model = AccountsViewModel(AccountDeviceService(api, session), fx, session)
            session.open("test")
            runCurrent()
            model.prepare(1, 1, "10", "")
            assertNull(model.state.value.pending)
            model.prepare(1, 2, "10", "")
            assertNull(model.state.value.pending)
            session.close()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private class MemoryBinding : com.veyra.app.core.BindingStore {
        var binding: com.veyra.app.core.LocalBinding? =
            com.veyra.app.core.LocalBinding("device", "secret")

        override fun read() = binding

        override fun save(binding: com.veyra.app.core.LocalBinding) {
            this.binding = binding
        }

        override fun clear() {
            binding = null
        }
    }

    @Test
    fun pinLoginSendsBindingAndOpensSession() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore(backgroundScope) { testScheduler.currentTime }
            val store = MemoryBinding()
            val api =
                fake<V2Api> { method, args ->
                    assertEquals("login", method)
                    val request = args[0] as PinLogin
                    assertEquals("device", request.device_id)
                    assertEquals("secret", request.device_secret)
                    assertEquals("123456", request.pin)
                    TokenDto("access", "bearer", 900)
                }
            val model = PinViewModel(AccountDeviceService(api, session), store, session)
            runCurrent()
            model.login("123456")
            runCurrent()
            assertTrue(session.state.value.authenticated)
            assertNotNull(store.read())
            model.forget()
            runCurrent()
            assertFalse(session.state.value.authenticated)
            assertNull(store.read())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun offlineLogoutRemovesBindingAndExplainsRevocation() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val session = SessionStore()
            session.open("test")
            val store = MemoryBinding()
            val model =
                PinViewModel(
                    AccountDeviceService(fake<V2Api> { _, _ -> throw IOException() }, session),
                    store,
                    session,
                )
            runCurrent()
            model.logout()
            runCurrent()
            assertNull(store.read())
            assertFalse(session.state.value.authenticated)
            assertTrue(model.state.value.message!!.contains("serwerze"))
        } finally {
            Dispatchers.resetMain()
        }
    }
}
