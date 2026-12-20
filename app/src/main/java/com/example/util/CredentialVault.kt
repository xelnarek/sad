package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CredentialVault(context: Context) {
    private val appContext = context.applicationContext
    private val preferences: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun put(key: String, value: String): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) return remove(key)
        return try {
            val secretKey = getOrCreateKey()
            val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val encrypted = cipher.doFinal(clean.toByteArray(StandardCharsets.UTF_8))
            val encoded = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(encrypted, Base64.NO_WRAP)}"
            preferences.edit().putString(key, encoded).commit()
        } catch (e: Throwable) {
            Log.e("CredentialVault", "Failed to store encrypted credential", e)
            false
        }
    }

    fun get(key: String): String {
        val raw = preferences.getString(key, null)?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return try {
            val parts = raw.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getExistingKey() ?: getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
        } catch (e: Throwable) {
            Log.w("CredentialVault", "Failed to decrypt credential $key: ${e.message}")
            ""
        }
    }

    fun remove(key: String): Boolean {
        return preferences.edit().remove(key).commit()
    }

    private fun getExistingKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.getKey(KEY_ALIAS, null) as? SecretKey
        }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        return try {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(false)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Throwable) {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest((appContext.packageName + KEY_ALIAS).toByteArray(StandardCharsets.UTF_8))
            SecretKeySpec(digest, "AES")
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val KEY_ALIAS = "com.aistudio.kapikluska.credentials.v1"
        private const val PREFS_NAME = "kapi_secure_credentials"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
