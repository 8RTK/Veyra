package com.veyra.app.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray

class LocalBinding(val id: String, val secret: String, val pinLength: Int? = null)

internal class SavedSession(
    val access: String,
    val refresh: String,
    val accessUntil: Long,
    val refreshUntil: Long,
    val cacheId: String,
)

interface BindingStore {
    fun read(): LocalBinding?

    fun save(binding: LocalBinding)

    fun clear()
}

@android.annotation.SuppressLint("UseKtx")
@Singleton
class DeviceVault @Inject constructor(@ApplicationContext context: Context) : BindingStore {
    private val prefs = context.getSharedPreferences("veyra_device", Context.MODE_PRIVATE)
    private val alias = "veyra_device_v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey(alias, null) as? SecretKey)
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(
                                alias,
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                            )
                            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .build()
                    )
                }
                .generateKey()
    }

    @Synchronized
    override fun read(): LocalBinding? {
        val value = prefs.getString("binding", null) ?: return null
        return try {
            val plain = decrypt(value).split('\n', limit = 3)
            LocalBinding(
                plain[0],
                plain[1],
                plain.getOrNull(2)?.toIntOrNull()?.takeIf { it == 4 || it == 6 },
            )
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    override fun save(binding: LocalBinding) {
        val encrypted =
            encrypt(
                listOfNotNull(binding.id, binding.secret, binding.pinLength?.toString())
                    .joinToString("\n")
            )
        check(prefs.edit().putString("binding", encrypted).remove("session").commit())
    }

    private fun decrypt(value: String, purpose: String? = null): String {
        val parts = value.split('.')
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
        )
        purpose?.let { cipher.updateAAD(it.toByteArray(Charsets.UTF_8)) }
        return String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }

    private fun encrypt(value: String, purpose: String? = null): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        purpose?.let { cipher.updateAAD(it.toByteArray(Charsets.UTF_8)) }
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
            "." +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    @Synchronized
    internal fun sealSnapshot(data: String, context: String) = encrypt(data, "wallet-v1:$context")

    @Synchronized
    internal fun openSnapshot(data: String, context: String) = decrypt(data, "wallet-v1:$context")

    @Synchronized
    internal fun saveSession(session: SavedSession) {
        if (prefs.contains("binding")) return
        val json =
            JSONArray()
                .put(session.access)
                .put(session.refresh)
                .put(session.accessUntil)
                .put(session.refreshUntil)
                .put(session.cacheId)
        check(prefs.edit().putString("session", encrypt(json.toString(), "session-v1")).commit())
    }

    @Synchronized
    internal fun readSession(): SavedSession? {
        val value = prefs.getString("session", null) ?: return null
        if (prefs.contains("binding")) {
            clearSession()
            return null
        }
        return try {
            val data = JSONArray(decrypt(value, "session-v1"))
            SavedSession(
                data.getString(0),
                data.getString(1),
                data.getLong(2),
                data.getLong(3),
                if (data.length() > 4) UUID.fromString(data.getString(4)).toString()
                else UUID.randomUUID().toString(),
            )
        } catch (_: Exception) {
            clearSession()
            null
        }
    }

    @Synchronized
    internal fun clearSession() {
        check(prefs.edit().remove("session").commit())
    }

    @Synchronized
    override fun clear() {
        check(prefs.edit().remove("binding").commit())
    }
}
