package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class SecureVault(private val context: Context) {

    private val vaultPrefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(VAULT_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getSecret(key: String): String {
        val stored = vaultPrefs.getString(key, null)?.trim().orEmpty()
        if (stored.isBlank()) return ""
        return decrypt(stored)
    }

    fun putSecret(key: String, value: String): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) {
            vaultPrefs.edit().remove(key).apply()
            return true
        }
        val encrypted = encrypt(clean)
        if (encrypted.isBlank()) return false
        return vaultPrefs.edit().putString(key, encrypted).commit()
    }

    fun migrateLegacySecrets(legacyPrefs: SharedPreferences, legacyFile: File? = null) {
        var fileParsedSuccessfully = true
        val fileMap = mutableMapOf<String, String>()
        var legacyHost = ""
        var legacyUser = ""
        var legacyPort = 0

        if (legacyFile != null && legacyFile.exists()) {
            try {
                val raw = legacyFile.readText(StandardCharsets.UTF_8)
                val json = JSONObject(raw)
                listOf("gemini_api_key", "openai_api_key", "imap_pass").forEach { k ->
                    val v = json.optString(k, "").trim()
                    if (v.isNotEmpty()) fileMap[k] = v
                }
                legacyHost = json.optString("imap_host", "").trim()
                legacyUser = json.optString("imap_user", "").trim()
                legacyPort = json.optInt("imap_port", 0)
            } catch (e: Throwable) {
                fileParsedSuccessfully = false
                Log.w("SecureVault", "Could not parse legacy vault file; preserving recovery sources: ${e.message}")
            }
        }

        val mapping = listOf(
            "gemini_api_key" to KEY_GEMINI_API,
            "openai_api_key" to KEY_OPENAI_API,
            "imap_pass" to KEY_IMAP_PASS
        )

        val editor = legacyPrefs.edit()
        var prefsModified = false

        if (legacyHost.isNotBlank() && legacyPrefs.getString("imap_host", null).isNullOrBlank()) {
            editor.putString("imap_host", legacyHost)
            prefsModified = true
        }
        if (legacyUser.isNotBlank() && legacyPrefs.getString("imap_user", null).isNullOrBlank()) {
            editor.putString("imap_user", legacyUser)
            prefsModified = true
        }
        if (legacyPort > 0 && !legacyPrefs.contains("imap_port")) {
            editor.putInt("imap_port", legacyPort)
            prefsModified = true
        }

        for ((legacyKey, vaultKey) in mapping) {
            val existingEncrypted = getSecret(vaultKey)
            val fromFile = fileMap[legacyKey].orEmpty().trim()
            val fromPrefs = legacyPrefs.getString(legacyKey, null)?.trim().orEmpty()
            val candidate = fromPrefs.ifBlank { fromFile }

            if (existingEncrypted.isBlank() && candidate.isNotBlank()) {
                putSecret(vaultKey, candidate)
            }
            if (fileParsedSuccessfully && legacyPrefs.contains(legacyKey)) {
                editor.remove(legacyKey)
                prefsModified = true
            }
        }

        if (fileParsedSuccessfully) {
            if (prefsModified) {
                editor.commit()
            }
            if (legacyFile != null && legacyFile.exists()) {
                runCatching { legacyFile.delete() }
            }
        }
    }

    private fun encrypt(plaintext: String): String {
        val secretKey = getOrCreateSecretKey(allowFallback = true)
        val prefix = if (isAndroidKeyStoreKey(secretKey)) PREFIX_V1 else PREFIX_FALLBACK
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
        val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec)
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        return "$prefix:${b64(iv)}:${b64(ciphertext)}"
    }

    private fun decrypt(payload: String): String {
        return try {
            val parts = payload.split(":", limit = 3)
            if (parts.size != 3) return ""
            val prefix = parts[0]
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
            val key = when (prefix) {
                PREFIX_V1 -> getExistingAndroidKey() ?: getOrCreateSecretKey(allowFallback = false)
                PREFIX_FALLBACK -> getOrCreateJvmTestKey()
                else -> return ""
            }
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (e: Throwable) {
            Log.w("SecureVault", "Failed to decrypt secret: ${e.message}")
            ""
        }
    }

    private fun isAndroidKeyStoreKey(key: SecretKey): Boolean {
        return key !is SecretKeySpec
    }

    private fun getExistingAndroidKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.getKey(KEY_ALIAS, null) as? SecretKey
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(allowFallback: Boolean): SecretKey {
        getExistingAndroidKey()?.let { return it }
        return try {
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(false)
            keyGen.init(builder.build())
            keyGen.generateKey()
        } catch (e: Throwable) {
            if (!allowFallback) throw e
            getOrCreateJvmTestKey()
        }
    }

    private fun getOrCreateJvmTestKey(): SecretKey {
        val material = (context.packageName + ":" + KEY_FALLBACK_TEST_SPEC).toByteArray(StandardCharsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(material)
        return SecretKeySpec(digest, "AES")
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val KEY_ALIAS = "kapikluska_vault_aes256_gcm_v1"
        private const val KEY_FALLBACK_TEST_SPEC = "_jvm_test_key_material"
        private const val VAULT_PREFS_NAME = "dta_secure_vault"
        private const val PREFIX_V1 = "v1"
        private const val PREFIX_FALLBACK = "v1f"

        const val KEY_GEMINI_API = "sec_gemini_api_key"
        const val KEY_OPENAI_API = "sec_openai_api_key"
        const val KEY_IMAP_PASS = "sec_imap_pass"
    }
}
