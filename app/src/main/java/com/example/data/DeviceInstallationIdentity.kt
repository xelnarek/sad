package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import androidx.annotation.VisibleForTesting
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class InstallationIdentitySnapshot(
    val installationId: String,
    val sessionId: String,
    val deviceName: String,
    val appPackage: String,
    val appVersion: String,
    val certSha256: String,
    val cloneRegenerated: Boolean
)

/**
 * Provides a persistent per-installation identifier stored in [Context.getNoBackupFilesDir]
 * together with environment clone-detection (packageName, signing cert SHA-256, firstInstallTime,
 * ANDROID_ID, Android UserHandle/serial, and app data directory path hash). If an app cloner
 * (e.g. Xiaomi Dual App / user 999) copies app files or re-signs the APK, a mismatch is detected
 * and a brand-new installationId is minted so cloned instances never collide on Firestore presence.
 */
object DeviceInstallationIdentity {
    private const val TAG = "DeviceInstallIdentity"
    private const val FILE_NAME = "kapi_installation_identity_v1.json"

    private val lock = Any()

    @Volatile
    private var cachedSnapshot: InstallationIdentitySnapshot? = null

    val processSessionId: String = UUID.randomUUID().toString().replace("-", "").take(12)

    fun getSnapshot(context: Context): InstallationIdentitySnapshot {
        cachedSnapshot?.let { return it }
        synchronized(lock) {
            cachedSnapshot?.let { return it }
            val appCtx = context.applicationContext
            val pkgName = appCtx.packageName
            val pkgInfo = runCatching { getPackageInfoCompat(appCtx, pkgName) }.getOrNull()
            val appVersion = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "dev"
            val firstInstallTime = pkgInfo?.firstInstallTime ?: 0L
            val certSha256 = computeAppSigningSha256(pkgInfo)
            val androidId = readAndroidId(appCtx)
            val profileFingerprint = readUserProfileFingerprint(appCtx)
            val dataDirHash = sha256Hex(appCtx.noBackupFilesDir.absolutePath)
            val deviceName = buildDeviceName(profileFingerprint)
            val storageFile = File(appCtx.noBackupFilesDir, FILE_NAME)

            val snapshot = resolveOrCreateForFingerprint(
                storageFile = storageFile,
                sessionId = processSessionId,
                deviceName = deviceName,
                appPackage = pkgName,
                appVersion = appVersion,
                certSha256 = certSha256,
                firstInstallTime = firstInstallTime,
                androidId = androidId,
                userHandleId = profileFingerprint.userHandleId,
                dataDirHash = dataDirHash
            )
            cachedSnapshot = snapshot
            return snapshot
        }
    }

    fun getInstallationId(context: Context): String = getSnapshot(context).installationId

    fun isDualAppProfile(context: Context): Boolean {
        return runCatching {
            readUserProfileFingerprint(context.applicationContext).isSecondaryProfile
        }.getOrDefault(false)
    }

    @VisibleForTesting
    internal fun resetCacheForTest() {
        synchronized(lock) {
            cachedSnapshot = null
        }
    }

    @VisibleForTesting
    internal fun resolveOrCreateForFingerprint(
        storageFile: File,
        sessionId: String,
        deviceName: String,
        appPackage: String,
        appVersion: String,
        certSha256: String,
        firstInstallTime: Long,
        androidId: String,
        userHandleId: String = "",
        dataDirHash: String = ""
    ): InstallationIdentitySnapshot {
        var existingId: String? = null
        var cloneDetected = false
        var needsMetadataUpgrade = false

        if (storageFile.exists()) {
            val parsed = runCatching { JSONObject(storageFile.readText(Charsets.UTF_8)) }.getOrNull()
            if (parsed != null) {
                val storedId = parsed.optString("installationId", "").trim()
                val storedPackage = parsed.optString("appPackage", "").trim()
                val storedCert = parsed.optString("certSha256", "").trim()
                val storedInstallTime = parsed.optLong("firstInstallTime", -1L)
                val storedAndroidId = parsed.optString("androidId", "").trim()
                val storedUserHandle = parsed.optString("userHandleId", "").trim()
                val storedDataDirHash = parsed.optString("dataDirHash", "").trim()

                val packageMismatch = storedPackage.isNotBlank() && storedPackage != appPackage
                val certMismatch = storedCert.isNotBlank() && certSha256.isNotBlank() && storedCert != certSha256
                val installTimeMismatch = storedInstallTime > 0L && firstInstallTime > 0L && storedInstallTime != firstInstallTime
                val androidIdMismatch = storedAndroidId.isNotBlank() && androidId.isNotBlank() && storedAndroidId != androidId
                val userHandleMismatch = storedUserHandle.isNotBlank() && userHandleId.isNotBlank() && storedUserHandle != userHandleId
                val dataDirMismatch = storedDataDirHash.isNotBlank() && dataDirHash.isNotBlank() && storedDataDirHash != dataDirHash

                if (packageMismatch || certMismatch || installTimeMismatch || androidIdMismatch || userHandleMismatch || dataDirMismatch) {
                    cloneDetected = true
                    Log.w(
                        TAG,
                        "Wykryto sklonowane dane lub zmianę środowiska (pkg=$packageMismatch, cert=$certMismatch, time=$installTimeMismatch, aid=$androidIdMismatch, user=$userHandleMismatch, dir=$dataDirMismatch) — generuję nowe installationId."
                    )
                } else if (storedId.matches(Regex("^[a-zA-Z0-9_-]{8,64}$"))) {
                    existingId = storedId
                    if ((storedUserHandle.isBlank() && userHandleId.isNotBlank()) ||
                        (storedDataDirHash.isBlank() && dataDirHash.isNotBlank())
                    ) {
                        needsMetadataUpgrade = true
                    }
                }
            }
        }

        val effectiveId = existingId ?: UUID.randomUUID().toString().replace("-", "").take(20)
        if (existingId == null || cloneDetected || needsMetadataUpgrade) {
            runCatching {
                storageFile.parentFile?.mkdirs()
                val json = JSONObject().apply {
                    put("installationId", effectiveId)
                    put("appPackage", appPackage)
                    put("certSha256", certSha256)
                    put("firstInstallTime", firstInstallTime)
                    put("androidId", androidId)
                    if (userHandleId.isNotBlank()) put("userHandleId", userHandleId)
                    if (dataDirHash.isNotBlank()) put("dataDirHash", dataDirHash)
                    put("updatedAt", System.currentTimeMillis())
                }
                storageFile.writeText(json.toString(), Charsets.UTF_8)
            }.onFailure {
                Log.w(TAG, "Nie udało się zapisać tożsamości instalacji: ${it.message}")
            }
        }

        return InstallationIdentitySnapshot(
            installationId = effectiveId,
            sessionId = sessionId,
            deviceName = deviceName,
            appPackage = appPackage,
            appVersion = appVersion,
            certSha256 = certSha256,
            cloneRegenerated = cloneDetected
        )
    }

    @Suppress("DEPRECATION")
    private fun getPackageInfoCompat(context: Context, packageName: String): PackageInfo {
        val pm = context.packageManager
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                // Android 9–12L expose GET_SIGNING_CERTIFICATES via the legacy Int overload.
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }
            else -> {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun computeAppSigningSha256(pkgInfo: PackageInfo?): String {
        if (pkgInfo == null) return ""
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            val signers = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }
        if (certBytes == null) return ""
        return runCatching {
            MessageDigest.getInstance("SHA-256")
                .digest(certBytes)
                .joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    @SuppressLint("HardwareIds")
    private fun readAndroidId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        }.getOrDefault("")
    }

    private data class UserProfileFingerprint(
        val userHandleId: String,
        val isSecondaryProfile: Boolean
    )

    private fun readUserProfileFingerprint(context: Context): UserProfileFingerprint {
        val userHandle = Process.myUserHandle()
        val handleHash = userHandle.hashCode()
        val serial = runCatching {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            um?.getSerialNumberForUser(userHandle) ?: 0L
        }.getOrDefault(0L)
        val dirPath = runCatching { context.noBackupFilesDir.absolutePath }.getOrDefault("")
        val isSecondaryByPath = Regex("""/(?:user|user_de)/([1-9]\d*)/""").containsMatchIn(dirPath)
        val isSecondary = serial > 0L || handleHash != 0 || isSecondaryByPath
        return UserProfileFingerprint(
            userHandleId = "uh=${handleHash}_sn=${serial}",
            isSecondaryProfile = isSecondary
        )
    }

    private fun sha256Hex(raw: String): String {
        if (raw.isBlank()) return ""
        return runCatching {
            MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(24)
        }.getOrDefault("")
    }

    private fun buildDeviceName(profile: UserProfileFingerprint? = null): String {
        val mfg = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        val combined = listOf(mfg, model).filter { it.isNotBlank() }.distinct().joinToString(" ")
        val base = combined.ifBlank { "Android Device" }
        val suffix = if (profile?.isSecondaryProfile == true) " (Dual App)" else ""
        return (base + suffix).take(64)
    }
}
