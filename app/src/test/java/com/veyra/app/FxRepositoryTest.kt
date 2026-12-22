package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.*
import com.veyra.app.data.repository.RemoteFxRepository
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class FxRepositoryTest {
    @Test
    fun unauthorizedClearsSession() = runTest {
        val session = SessionStore()
        session.open("test-token")
        val api =
            object : FxApi {
                override suspend fun accounts(auth: String): List<FxAccount> {
                    assertEquals("Bearer test-token", auth)
                    throw HttpException(Response.error<Any>(401, "{}".toResponseBody()))
                }

                override suspend fun rates(): FxRates = error("Unused")

                override suspend fun history(
                    base: String,
                    quote: String,
                    start: String,
                    end: String,
                ): FxHistory = error("Unused")

                override suspend fun quote(auth: String, body: QuoteRequest): FxQuote =
                    error("Unused")

                override suspend fun exchange(
                    auth: String,
                    key: String,
                    body: ConfirmRequest,
                ): FxExchange = error("Unused")

                override suspend fun exchanges(
                    auth: String,
                    limit: Int,
                    offset: Int,
                ): List<FxExchange> = error("Unused")
            }
        try {
            RemoteFxRepository(api, session).accounts()
            fail("Expected 401")
        } catch (_: HttpException) {}
        assertTrue(session.state.value.expired)
        assertNull(session.token())
    }
}
