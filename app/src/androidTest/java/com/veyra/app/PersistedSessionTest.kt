package com.veyra.app

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import com.veyra.app.core.DeviceVault
import com.veyra.app.core.LocalBinding
import com.veyra.app.core.SessionStore
import com.veyra.app.data.remote.BankApi
import com.veyra.app.data.remote.Credentials
import com.veyra.app.data.remote.TokenDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.UUID

class PersistedSessionTest {
    @Test fun restoreRotateExpireAndRespectPin() = runBlocking {
        val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
            override fun getSharedPreferences(name: String, mode: Int) =
                baseContext.getSharedPreferences("session_test_$name", Context.MODE_PRIVATE)
        }
        val prefs = context.getSharedPreferences("veyra_device", 0)
        prefs.edit().clear().commit()
        val api = Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL)
            .addConverterFactory(GsonConverterFactory.create()).build().create(BankApi::class.java)
        val credentials = Credentials("session-${UUID.randomUUID()}@example.com", UUID.randomUUID().toString())
        val user = api.register(credentials)
        val login = api.login(credentials)
        var wall = System.currentTimeMillis()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        fun restart() = SessionStore(scope, api, DeviceVault(context), { wall }) { 1000L }
        try {
            restart().open(login)
            val ciphertext = requireNotNull(prefs.getString("session", null))
            assertFalse(ciphertext.contains(requireNotNull(login.token)))
            assertFalse(ciphertext.contains(requireNotNull(login.refreshToken)))
            assertEquals(login.token, restart().token())
            // Advance only the client's clock; the server uses its normal TTL.
            wall += requireNotNull(login.expiresIn) * 1000 + 1
            val expiredAccess = restart()
            assertNull(expiredAccess.token())
            assertEquals(user.id, expiredAccess.authorized { api.user(it) }.id)
            val rotated = restart()
            assertNotEquals(login.refreshToken, DeviceVault(context).readSession()?.refresh)
            assertEquals(user.id, rotated.authorized { api.user(it) }.id)
            rotated.logoutRemote()
            assertFalse(restart().state.value.authenticated)

            val second = api.login(credentials)
            restart().open(second)
            wall += requireNotNull(second.refreshExpiresIn) * 1000 + 1
            assertTrue(restart().state.value.expired)
            assertFalse(prefs.contains("session"))

            val pinBound = restart()
            pinBound.open(TokenDto("access", "bearer", 60, "refresh", 600))
            DeviceVault(context).save(LocalBinding("device", "secret"))
            pinBound.open(TokenDto("pin-access", "bearer", 60, "pin-refresh", 600))
            assertFalse(restart().state.value.authenticated)
            assertFalse(prefs.contains("session"))
            api.logout(com.veyra.app.data.remote.RefreshRequest(requireNotNull(second.refreshToken)))
        } finally {
            scope.cancel()
            prefs.edit().clear().commit()
        }
        Unit
    }
}
