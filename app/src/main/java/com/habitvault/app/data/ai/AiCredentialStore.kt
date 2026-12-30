package com.habitvault.app.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface CredentialCipher {
    fun encrypt(plaintext: String): Pair<String, String>
    fun decrypt(ciphertextBase64: String, ivBase64: String): String?
}

/**
 * Encrypts user-supplied cloud AI API credentials using an Android Keystore AES-256/GCM key.
 * Keys never leave the Keystore and are never written in plaintext or included in backups.
 */
class AndroidKeystoreCredentialCipher(
    private val keyAlias: String = KEY_ALIAS
) : CredentialCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plaintext: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val cipherB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        return cipherB64 to ivB64
    }

    override fun decrypt(ciphertextBase64: String, ivBase64: String): String? {
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val data = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "habitvault_ai_credential_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/**
 * Stores a user-configured cloud AI credential encrypted via [CredentialCipher].
 * Never exposes the credential in plaintext in UI or backups.
 */
class AiCredentialStore(
    context: Context,
    private val cipher: CredentialCipher = AndroidKeystoreCredentialCipher()
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            removeApiKey()
            return
        }
        val (ciphertext, iv) = cipher.encrypt(trimmed)
        prefs.edit()
            .putString(KEY_CIPHERTEXT, ciphertext)
            .putString(KEY_IV, iv)
            .apply()
    }

    fun readApiKey(): String? {
        val ciphertext = prefs.getString(KEY_CIPHERTEXT, null) ?: return null
        val iv = prefs.getString(KEY_IV, null) ?: return null
        return cipher.decrypt(ciphertext, iv)?.takeIf { it.isNotBlank() }
    }

    fun hasApiKey(): Boolean {
        return !prefs.getString(KEY_CIPHERTEXT, null).isNullOrBlank() &&
            !prefs.getString(KEY_IV, null).isNullOrBlank()
    }

    fun removeApiKey() {
        prefs.edit()
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_IV)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_ai_credentials"
        private const val KEY_CIPHERTEXT = "encrypted_api_key"
        private const val KEY_IV = "encrypted_api_key_iv"
    }
}
