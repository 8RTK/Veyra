package com.veyra.app

import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.AccountDeviceService
import com.veyra.app.di.BankModule
import com.veyra.app.di.NetworkModule
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountApiIntegrationTest {
    @Test
    fun sendsSessionHeaderAndDecodesPinStatus() = runBlocking {
        val client =
            NetworkModule.client()
                .newBuilder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    check(request.method == "GET")
                    check(request.url.encodedPath == "/auth/pin/status")
                    check(request.header("Authorization") == "Bearer local-test")
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"devices":[],"account_locked_until":"2026-01-01T12:00:00Z"}"""
                                .toResponseBody()
                        )
                        .build()
                }
                .build()
        val api = BankModule.accountDeviceApi(NetworkModule.retrofit(client))
        val session = SessionStore().apply { open("local-test") }
        val status = AccountDeviceService(api, session).call { api.status(it) }
        assertTrue(status.devices.isEmpty())
        assertEquals("2026-01-01T12:00:00Z", status.account_locked_until)
    }
}
