package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "SecureVault"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "alchemist_algo_vault_key_v1"
private const val PREFS_NAME = "alchemist_secure_vault"
private const val GCM_TAG_BITS = 128

/**
 * Hardware-backed Android Keystore AES-GCM vault for broker API keys,
 * access tokens, and WhatsApp Cloud API credentials.
 */
class SecureVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun putSecret(key: String, value: String) {
        if (value.isBlank()) {
            prefs.edit().remove(key).remove("${key}_iv").apply()
            return
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(key, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("${key}_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed for key=$key", e)
        }
    }

    fun getSecret(key: String): String {
        val encB64 = prefs.getString(key, null) ?: return ""
        val ivB64 = prefs.getString("${key}_iv", null) ?: return ""
        return try {
            val encrypted = Base64.decode(encB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed for key=$key", e)
            ""
        }
    }

    fun hasSecret(key: String): Boolean = !prefs.getString(key, null).isNullOrBlank()

    fun maskSecret(value: String): String {
        if (value.isBlank()) return "Not set"
        return if (value.length <= 6) "••••••"
        else "${value.take(3)}••••${value.takeLast(3)}"
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val KEY_BROKER_API_KEY = "broker_api_key"
        const val KEY_BROKER_API_SECRET = "broker_api_secret"
        const val KEY_BROKER_ACCESS_TOKEN = "broker_access_token"
        const val KEY_WHATSAPP_TOKEN = "whatsapp_cloud_token"
    }
}
