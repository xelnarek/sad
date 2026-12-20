package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceInstallationIdentityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists installationId across restarts when environment fingerprint matches`() {
        val storageFile = File(tempFolder.root, "no_backup/identity.json")
        val first = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_1",
            deviceName = "Zebra TC21",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_device_1"
        )
        assertFalse(first.cloneRegenerated)
        assertTrue(first.installationId.length in 8..64)

        val second = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_2",
            deviceName = "Zebra TC21",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_device_1"
        )
        assertFalse(second.cloneRegenerated)
        assertEquals(first.installationId, second.installationId)
        assertEquals("sess_2", second.sessionId)
    }

    @Test
    fun `regenerates distinct installationId when cloned package cert installTime or androidId changes`() {
        val storageFile = File(tempFolder.root, "no_backup/identity_clone.json")
        val original = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_orig",
            deviceName = "Phone 1",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )

        val clonedByPackage = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_pkg",
            deviceName = "Phone 1 Clone",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )
        assertTrue(clonedByPackage.cloneRegenerated)
        assertNotEquals(original.installationId, clonedByPackage.installationId)

        val clonedByCert = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_cert",
            deviceName = "Phone 2",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "bb".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_original"
        )
        assertTrue(clonedByCert.cloneRegenerated)
        assertNotEquals(clonedByPackage.installationId, clonedByCert.installationId)

        val clonedByAndroidId = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_clone_aid",
            deviceName = "Phone 3",
            appPackage = "com.aistudio.kapikluska.kf5f.clone",
            appVersion = "1.4",
            certSha256 = "bb".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_second_device"
        )
        assertTrue(clonedByAndroidId.cloneRegenerated)
        assertNotEquals(clonedByCert.installationId, clonedByAndroidId.installationId)
    }

    @Test
    fun `regenerates distinct installationId for Xiaomi Dual App userHandleId or dataDirHash even when package cert and androidId match`() {
        val storageFile = File(tempFolder.root, "no_backup/identity_dual_app.json")
        val primary = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_primary",
            deviceName = "Xiaomi 14",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_shared_phone",
            userHandleId = "0",
            dataDirHash = "hash_user_0"
        )
        assertFalse(primary.cloneRegenerated)

        val dualApp = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = storageFile,
            sessionId = "sess_dual",
            deviceName = "Xiaomi 14 (Dual App)",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_shared_phone",
            userHandleId = "999",
            dataDirHash = "hash_user_999"
        )
        assertTrue(dualApp.cloneRegenerated)
        assertNotEquals(primary.installationId, dualApp.installationId)
    }

    @Test
    fun `preserves existing installationId when upgrading legacy identity metadata without userHandleId`() {
        val legacyFile = File(tempFolder.root, "no_backup/legacy_identity.json")
        legacyFile.parentFile?.mkdirs()
        legacyFile.writeText(
            """
            {
              "installationId": "inst_legacy_preserved_1234",
              "packageName": "com.aistudio.kapikluska.kf5f.svotlh",
              "certSha256": "${"aa".repeat(32)}",
              "firstInstallTime": 1700000000000,
              "androidId": "aid_same_device"
            }
            """.trimIndent()
        )

        val upgraded = com.example.data.DeviceInstallationIdentity.resolveOrCreateForFingerprint(
            storageFile = legacyFile,
            sessionId = "sess_upgrade",
            deviceName = "Xiaomi 14",
            appPackage = "com.aistudio.kapikluska.kf5f.svotlh",
            appVersion = "1.4",
            certSha256 = "aa".repeat(32),
            firstInstallTime = 1700000000000L,
            androidId = "aid_same_device",
            userHandleId = "0",
            dataDirHash = "hash_user_0"
        )
        assertFalse(upgraded.cloneRegenerated)
        assertEquals("inst_legacy_preserved_1234", upgraded.installationId)
    }

    @Test
    fun `diagnoseBrowserGoogleSignInError translates invalid_client secret mismatch cleanly`() {
        val rawException = IllegalStateException(
            "The supplied auth credential is incorrect, malformed or has expired. [ Error getting access token from google.com, OAuth2 redirect uri is: https://gen-lang-client-0133869074.firebaseapp.com/__/auth/handler, response: OAuth2TokenResponse{params: error=invalid_client&error_description=The%20provided%20client%20secret%20is%20invalid., httpMetadata: HttpMetadata{status=401, crossOriginEmbedderPolicy=null, cookieList=[]}}]"
        )

        val diag = com.example.ui.diagnoseBrowserGoogleSignInError(
            error = rawException,
            webClientId = "145518545798-eavqt0qe7178ok4gs98dmfont11q1bvr.apps.googleusercontent.com",
            projectId = "gen-lang-client-0133869074"
        )

        assertTrue(diag.isInvalidClientSecret)
        assertTrue(diag.userMessage.contains("invalid_client"))
        assertTrue(diag.userMessage.contains("Web client secret"))
        assertTrue(diag.userMessage.contains("gen-lang-client-0133869074"))
        assertFalse(diag.userMessage.contains("crossOriginEmbedderPolicy"))
        assertFalse(diag.userMessage.contains("cookieList"))
    }

    @Test
    fun `classifyFirebaseIdTokenState invalidates keystore and clone PERMISSION_DENIED failures while preserving offline sessions`() {
        val permError = com.example.data.DeviceAuthManager.classifyFirebaseIdTokenState(
            email = "xelnarek2@gmail.com",
            forceRefreshRequested = true,
            forceRefreshedToken = null,
            forceRefreshSignInProvider = null,
            forceRefreshEmailVerified = null,
            forceRefreshAdminClaim = false,
            forceRefreshError = javax.crypto.AEADBadTagException("Keystore mismatch after clone"),
            cachedToken = "stale_cached_jwt",
            cachedSignInProvider = "google.com",
            cachedEmailVerified = true,
            cachedExpirationMs = System.currentTimeMillis() + 3_600_000L,
            cachedAdminClaim = true,
            userEmailVerifiedFallback = true,
            isNetworkOnline = true
        )
        assertEquals(com.example.data.TokenHealthState.INVALIDATED, permError.state)
        assertFalse(permError.diagnosticMessage.isNullOrBlank())

        val deniedOnline = com.example.data.DeviceAuthManager.classifyFirebaseIdTokenState(
            email = "xelnarek2@gmail.com",
            forceRefreshRequested = true,
            forceRefreshedToken = null,
            forceRefreshSignInProvider = null,
            forceRefreshEmailVerified = null,
            forceRefreshAdminClaim = false,
            forceRefreshError = IllegalStateException("PERMISSION_DENIED"),
            cachedToken = "stale_cached_jwt",
            cachedSignInProvider = "google.com",
            cachedEmailVerified = true,
            cachedExpirationMs = System.currentTimeMillis() + 3_600_000L,
            cachedAdminClaim = false,
            userEmailVerifiedFallback = true,
            isNetworkOnline = true,
            invokedFromPermissionDenied = true
        )
        assertEquals(com.example.data.TokenHealthState.INVALIDATED, deniedOnline.state)

        val offlineTransient = com.example.data.DeviceAuthManager.classifyFirebaseIdTokenState(
            email = "xelnarek2@gmail.com",
            forceRefreshRequested = false,
            forceRefreshedToken = null,
            forceRefreshSignInProvider = null,
            forceRefreshEmailVerified = null,
            forceRefreshAdminClaim = false,
            forceRefreshError = null,
            cachedToken = "valid_cached_jwt",
            cachedSignInProvider = "google.com",
            cachedEmailVerified = true,
            cachedExpirationMs = System.currentTimeMillis() + 3_600_000L,
            cachedAdminClaim = true,
            userEmailVerifiedFallback = true,
            isNetworkOnline = false
        )
        assertEquals(com.example.data.TokenHealthState.VALID, offlineTransient.state)
        assertTrue(offlineTransient.isAdminClaim)

        val offlineExpired = com.example.data.DeviceAuthManager.classifyFirebaseIdTokenState(
            email = "xelnarek2@gmail.com",
            forceRefreshRequested = true,
            forceRefreshedToken = null,
            forceRefreshSignInProvider = null,
            forceRefreshEmailVerified = null,
            forceRefreshAdminClaim = false,
            forceRefreshError = java.net.UnknownHostException("offline"),
            cachedToken = null,
            cachedSignInProvider = null,
            cachedEmailVerified = null,
            cachedExpirationMs = null,
            cachedAdminClaim = false,
            userEmailVerifiedFallback = true,
            isNetworkOnline = false
        )
        assertEquals(com.example.data.TokenHealthState.TRANSIENT_OFFLINE, offlineExpired.state)

        val validRefreshed = com.example.data.DeviceAuthManager.classifyFirebaseIdTokenState(
            email = "xelnarek2@gmail.com",
            forceRefreshRequested = true,
            forceRefreshedToken = "fresh_google_jwt",
            forceRefreshSignInProvider = "google.com",
            forceRefreshEmailVerified = true,
            forceRefreshAdminClaim = true,
            forceRefreshError = null,
            cachedToken = null,
            cachedSignInProvider = null,
            cachedEmailVerified = null,
            cachedExpirationMs = null,
            cachedAdminClaim = false,
            userEmailVerifiedFallback = true,
            isNetworkOnline = true
        )
        assertEquals(com.example.data.TokenHealthState.VALID, validRefreshed.state)
        assertTrue(validRefreshed.isAdminClaim)
    }

    @Test
    fun `AppViewModel resets login and exposes diagnostic when copied prefs mismatch installationId`() {
        val application = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        if (!FirebaseAppBootstrap.initialize(application) && com.google.firebase.FirebaseApp.getApps(application).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                application,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:145518545798:android:402171429ead1dacc13a07")
                    .setApiKey("test-api-key")
                    .setProjectId("gen-lang-client-0133869074")
                    .setStorageBucket("gen-lang-client-0133869074.firebasestorage.app")
                    .build()
            )
        }
        val prefs = application.getSharedPreferences("dta_warehouse_settings", android.content.Context.MODE_PRIVATE)
        prefs.edit()
            .putString("bound_installation_id", "copied_primary_phone_install_id")
            .putBoolean("is_logged_in", true)
            .commit()

        val viewModel = com.example.viewmodel.AppViewModel(application)
        assertFalse(viewModel.isLoggedIn.value)
        assertEquals(viewModel.installationIdentity.installationId, prefs.getString("bound_installation_id", ""))
        assertTrue(viewModel.pendingAuthDiagnostic.value?.contains("sklonowaną instalację", ignoreCase = true) == true)
    }
}
