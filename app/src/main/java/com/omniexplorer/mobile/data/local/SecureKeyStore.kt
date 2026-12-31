package com.omniexplorer.mobile.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed encrypted storage for the user's Gemini API key.
 * - Uses Android Keystore (AES-256-GCM) so the key is never stored in plaintext.
 * - Stored under `noBackupFilesDir`, automatically excluded from Android Auto Backup
 *   and outside `OmniVault/`, so it is never included in ZIP backups.
 * - No API key is ever hardcoded or embedded inside the APK.
 */
class SecureKeyStore(context: Context) {

    private val encryptedFile = File(context.noBackupFilesDir, KEY_FILE_NAME)

    fun saveApiKey(rawKey: String): Boolean {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            return clearApiKey()
        }
        return try {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))

            val payload = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
            encryptedFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val tmp = File(encryptedFile.parentFile, "$KEY_FILE_NAME.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(encryptedFile)) {
                tmp.copyTo(encryptedFile, overwrite = true)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getApiKey(): String? {
        if (!encryptedFile.exists()) return null
        return try {
            val raw = encryptedFile.readText(Charsets.UTF_8).trim()
            val sep = raw.indexOf(':')
            if (sep <= 0) return null
            val iv = Base64.decode(raw.substring(0, sep), Base64.NO_WRAP)
            val ciphertext = Base64.decode(raw.substring(sep + 1), Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun hasApiKey(): Boolean = !getApiKey().isNullOrBlank()

    fun getMaskedPreview(): String? {
        val key = getApiKey() ?: return null
        return if (key.length <= 10) "••••••"
        else "${key.take(6)}••••${key.takeLast(4)}"
    }

    fun clearApiKey(): Boolean {
        return try {
            if (encryptedFile.exists()) encryptedFile.delete()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "omniexplorer_gemini_key_v1"
        private const val KEY_FILE_NAME = "gemini_api_key.enc"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
