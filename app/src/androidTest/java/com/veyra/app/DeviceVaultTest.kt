package com.veyra.app

import androidx.test.platform.app.InstrumentationRegistry
import com.veyra.app.core.DeviceVault
import com.veyra.app.core.LocalBinding
import org.junit.Assert.*
import org.junit.Test

class DeviceVaultTest {
    @Test
    fun encryptedRoundTripAndClear() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = DeviceVault(context)
        // Uses a dedicated test installation; does not contact backend.
        vault.clear()
        try {
            vault.save(LocalBinding("test-device", "random-test-secret"))
            assertEquals("random-test-secret", DeviceVault(context).read()?.secret)
            val stored = context.getSharedPreferences("veyra_device", 0).getString("binding", "")!!
            assertFalse(stored.contains("random-test-secret"))
            assertFalse(stored.contains("test-device"))
            vault.clear()
            assertNull(vault.read())
        } finally {
            vault.clear()
        }
    }
}
