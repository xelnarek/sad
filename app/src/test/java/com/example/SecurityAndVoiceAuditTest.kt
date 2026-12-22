package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.aistudio.kapikluska.kf5f.BuildConfig
import com.aistudio.kapikluska.kf5f.R
import com.example.service.OpenAiService
import com.example.util.SecureVault
import com.example.viewmodel.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndVoiceAuditTest {

    @Test
    fun `presence heartbeat is sent only for logged-in online warehouse operators`() {
        assertTrue(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(false, true, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, false, true, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, false, true))
        assertFalse(com.example.viewmodel.shouldSendPresenceHeartbeat(true, true, true, false))
    }

    @Test
    fun `Google operator login requires matching verified non-anonymous Firebase Google identity`() {
        assertTrue(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "WAREHOUSE@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = true,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("password"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = false,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "warehouse@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = "someone-else@example.com"
            )
        )
        assertFalse(
            com.example.viewmodel.hasMatchingGoogleFirebaseSession(
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                firebaseEmail = "warehouse@example.com",
                requestedEmail = null
            )
        )
    }

    @Test
    fun `SecureVault encrypts secrets migrates legacy vault and scrubs plaintext`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val legacyPrefs = context.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        legacyPrefs.edit()
            .putString("gemini_api_key", "AIzaLegacySecret999")
            .putString("openai_api_key", "")
            .putString("imap_pass", "secretMailPass!")
            .apply()

        val legacyFile = File(context.filesDir, "kapi_credentials_vault.json")
        legacyFile.writeText(
            """
            {
              "gemini_api_key": "AIzaLegacySecret999",
              "openai_api_key": "sk-legacy-file-123456",
              "imap_pass": "filePassOverride",
              "imap_host": "imap.example.com",
              "imap_port": 993,
              "imap_user": "magazyn@example.com"
            }
            """.trimIndent()
        )

        val vault = SecureVault(context)
        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        // Secrets recovered into encrypted vault
        assertEquals("AIzaLegacySecret999", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertEquals("sk-legacy-file-123456", vault.getSecret(SecureVault.KEY_OPENAI_API))
        assertEquals("secretMailPass!", vault.getSecret(SecureVault.KEY_IMAP_PASS))

        // Plaintext preferences scrubbed and legacy JSON file removed
        assertFalse(legacyPrefs.contains("gemini_api_key"))
        assertFalse(legacyPrefs.contains("openai_api_key"))
        assertFalse(legacyPrefs.contains("imap_pass"))
        assertEquals("imap.example.com", legacyPrefs.getString("imap_host", ""))
        assertFalse(legacyFile.exists())

        // Raw encrypted prefs value must never contain plaintext secret
        val rawStored = context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE)
            .getString(SecureVault.KEY_OPENAI_API, "")
            .orEmpty()
        assertTrue(rawStored.startsWith("v1:") || rawStored.startsWith("v1f:"))
        assertFalse(rawStored.contains("sk-legacy-file-123456"))
    }

    @Test
    fun `SecureVault keeps a current encrypted secret instead of overwriting it from stale legacy backup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE).edit().clear().commit()
        val legacyPrefs = context.getSharedPreferences("secure_vault_current_wins_test", Context.MODE_PRIVATE)
        legacyPrefs.edit().clear().putString("gemini_api_key", "AIzaOldLegacySecret").commit()
        val legacyFile = File(context.filesDir, "secure_vault_current_wins.json")
        legacyFile.writeText("""{"gemini_api_key":"AIzaOldLegacySecret"}""")

        val vault = SecureVault(context)
        assertTrue(vault.putSecret(SecureVault.KEY_GEMINI_API, "AIzaCurrentEncryptedSecret"))

        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        assertEquals("AIzaCurrentEncryptedSecret", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertFalse(legacyPrefs.contains("gemini_api_key"))
        assertFalse(legacyFile.exists())
    }

    @Test
    fun `SecureVault preserves legacy recovery sources when the legacy file cannot be parsed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE).edit().clear().commit()
        val legacyPrefs = context.getSharedPreferences("secure_vault_corrupt_file_test", Context.MODE_PRIVATE)
        legacyPrefs.edit().clear().putString("gemini_api_key", "AIzaRecoverableSecret").commit()
        val legacyFile = File(context.filesDir, "secure_vault_corrupt.json")
        legacyFile.writeText("{ this is not valid JSON")

        val vault = SecureVault(context)
        vault.migrateLegacySecrets(legacyPrefs, legacyFile)

        assertEquals("AIzaRecoverableSecret", vault.getSecret(SecureVault.KEY_GEMINI_API))
        assertTrue("Legacy SharedPreferences must remain as a recovery source", legacyPrefs.contains("gemini_api_key"))
        assertTrue("An unreadable legacy vault file must not be deleted", legacyFile.exists())
    }

    @Test
    fun `AppViewModel diagnostic report never exposes API key prefixes and defaults OpenAI Vision fallback off`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        assertFalse(viewModel.allowOpenAiVisionFallback.value)

        val secretOpenAi = "sk-proj-TestPrefixLeak43210"
        viewModel.setOpenAiKey(secretOpenAi)
        viewModel.setAllowOpenAiVisionFallback(true)
        assertTrue(viewModel.allowOpenAiVisionFallback.value)

        val report = viewModel.generateFullDecryptedAppCodeAndDataReport()
        assertFalse("OpenAI key must not appear in report", report.contains(secretOpenAi))
        assertFalse("OpenAI key prefix must not appear in report", report.contains(secretOpenAi.take(6)))
        assertFalse("Removed microphone STT wording must not appear in report", report.contains("mikrofonu", ignoreCase = true))

        // Reset flag cleanly
        viewModel.setAllowOpenAiVisionFallback(false)
        assertFalse(viewModel.allowOpenAiVisionFallback.value)
    }

    @Test
    fun `OpenAiService parseVisionResponse respects real confidence and flags unverified reads`() {
        // 1. Model returns realistic confidence 0.72 -> must NOT be hardcoded 0.95 / 95
        val validJson = """
            [
              {
                "carrier": "FEDEX",
                "trackingNumber": "794801750851",
                "colli": 2,
                "weightKg": 14.5,
                "sector": "PATON",
                "confidence": 0.72,
                "trackingConfidence": 0.72,
                "evidence": "TRK# 7948 0175 0851"
              }
            ]
        """.trimIndent()
        val validParsed = OpenAiService.parseVisionResponse(validJson)
        assertEquals(1, validParsed.size)
        assertEquals("794801750851", validParsed[0]["awb"])
        assertEquals("0.72", validParsed[0]["confidence"])
        assertEquals("72", validParsed[0]["score"])
        assertEquals("OCZEKIWANIE", validParsed[0]["status"])

        // 2. Model omits confidence on sparse read -> conservative 0.55 fallback (not 0.95)
        val omittedConfJson = """
            [
              {
                "carrier": "DHL",
                "trackingNumber": "1234567890"
              }
            ]
        """.trimIndent()
        val omittedParsed = OpenAiService.parseVisionResponse(omittedConfJson)
        assertEquals(1, omittedParsed.size)
        assertEquals("0.55", omittedParsed[0]["confidence"])
        assertEquals("55", omittedParsed[0]["score"])

        // 3. Invalid carrier length / low confidence -> flagged for confirmation
        val lowConfInvalid = """
            [
              {
                "carrier": "UNKNOWN",
                "trackingNumber": "12345678",
                "confidence": 0.35
              }
            ]
        """.trimIndent()
        val invalidParsed = OpenAiService.parseVisionResponse(lowConfInvalid)
        assertEquals(1, invalidParsed.size)
        assertEquals("WYMAGA POTWIERDZENIA", invalidParsed[0]["status"])
        assertTrue(invalidParsed[0]["rejectionReason"].orEmpty().contains("Wymaga weryfikacji"))
    }

    @Test
    fun `Manifest removes RECORD_AUDIO permission after operator dictation removal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse(
            "RECORD_AUDIO must not be requested since operator STT was removed",
            requested.contains(android.Manifest.permission.RECORD_AUDIO)
        )
    }

    @Test
    fun `pruneTempCacheFiles cleans only temp cache and preserves Gate photo cache`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        val tempTts = File(application.cacheDir, "tts_openai_123.mp3").apply { writeText("mp3") }
        val tempExportDir = File(application.cacheDir, "exports").apply { mkdirs() }
        val tempCsv = File(tempExportDir, "raport.csv").apply { writeText("csv") }
        val gatePhotoCacheDir = File(application.cacheDir, "gate_camera_cache").apply { mkdirs() }
        val gatePhoto = File(gatePhotoCacheDir, "keep_me.jpg").apply { writeText("jpg") }

        val deleted = viewModel.pruneTempCacheFiles(maxAgeMs = 0L)
        assertTrue(deleted >= 2)
        assertFalse(tempTts.exists())
        assertFalse(tempCsv.exists())
        assertTrue("Gate camera cache must remain intact", gatePhoto.exists())
    }

    @Test
    fun `AuditReportPdfGenerator reflects baseline comparison and returns a real PDF`() {
        assertEquals(18, com.example.util.AuditReportPdfGenerator.TOTAL_PAGES)
        val fallback = com.example.util.AuditReportPdfGenerator.generateFallbackReportText()
        assertTrue(fallback.contains("ed32174"))
        assertTrue(fallback.contains("9cdea5a"))
        assertTrue(fallback.contains("17 commitów"))
        assertTrue(fallback.contains("39 plików"))
        assertTrue(fallback.contains("50435194671"))
        assertTrue(fallback.contains("BIEŻĄCY DEBUG SHA-1"))
        assertFalse(fallback.contains("Nie przeszły builda/testów CI"))
        assertTrue(fallback.contains("oryginalnego release keystore"))
        assertFalse(fallback.contains("92 testy"))
        assertFalse(fallback.contains("Gemini 4"))

        val application = ApplicationProvider.getApplicationContext<Application>()
        val pdfFile = com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(application)
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.length() > 1000L)
        val signature = pdfFile.inputStream().use { input ->
            ByteArray(4).also { input.read(it) }.decodeToString()
        }
        assertEquals("%PDF", signature)
    }

    @Test
    fun `AppViewModel staging status toggle and bulk update resolve review flags cleanly`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        viewModel.addParsedImagePackages(
            listOf(
                mapOf(
                    "awb" to "1234567890",
                    "confidence" to "0.42",
                    "score" to "42",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "rejectionReason" to "Niska pewność odczytu"
                ),
                mapOf(
                    "awb" to "794801750851",
                    "confidence" to "0.45",
                    "score" to "45",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "rejectionReason" to "Sprawdź cyfrę kontrolną"
                )
            )
        )

        val initial = viewModel.stagingList.value
        assertEquals(2, initial.size)
        assertTrue(initial.all { it.flowStatus == "WYMAGA POTWIERDZENIA" && it.status == "review" && it.issues.isNotEmpty() })

        viewModel.toggleStagingItemStatus("1234567890")
        val afterToggle = viewModel.stagingList.value.first { it.id == "1234567890" }
        assertEquals("OCZEKIWANIE", afterToggle.flowStatus)
        assertEquals("ok", afterToggle.status)
        assertTrue(afterToggle.issues.isEmpty())

        viewModel.setAllStagingStatus("ZOSTAJE")
        val afterBulk = viewModel.stagingList.value
        val updatedItem = afterBulk.first { it.id == "1234567890" }
        val protectedReview = afterBulk.first { it.id == "794801750851" }
        assertEquals("ZOSTAJE", updatedItem.flowStatus)
        assertEquals("ok", updatedItem.status)
        assertTrue(updatedItem.issues.isEmpty())
        assertEquals("WYMAGA POTWIERDZENIA", protectedReview.flowStatus)
        assertEquals("review", protectedReview.status)
        assertTrue(protectedReview.issues.isNotEmpty())
    }

    @Test
    fun `TextToSpeechHelper normalizes Polish logistics phrases and AppViewModel persists TTS preferences`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            assertEquals("Sektor Be dwadzieścia pięć", helper.normalizeSpeechForTest("B25", "short"))
            assertTrue(helper.normalizeSpeechForTest("Dodano dokument T1", "short").contains("te jeden"))
            assertTrue(helper.normalizeSpeechForTest("Błąd formatu AWB", "long").contains("DHL lub FedEx"))
        } finally {
            helper.shutdown()
        }

        val viewModel = AppViewModel(application)
        val initialVoice = viewModel.voiceMode.value
        viewModel.toggleVoiceMode()
        val toggledVoice = viewModel.voiceMode.value
        assertFalse(initialVoice == toggledVoice)

        viewModel.setTtsMode("OFFLINE")
        val prefs = application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        assertEquals(toggledVoice, prefs.getString("voice_mode", null))
        assertEquals("OFFLINE", prefs.getString("tts_mode", null))
    }

    @Test
    fun `Firebase config targets provisioned database and AppViewModel preserves cloud email across operator switch`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(
            "ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8",
            application.getString(R.string.firestore_database_id)
        )

        val viewModel = AppViewModel(application)
        viewModel.setSavedWorkspaceModule("PACZKI")
        assertEquals("PACZKI", viewModel.getSavedWorkspaceModule())

        viewModel.setSavedWorkspaceModule("GATE")
        assertEquals("GATE", viewModel.getSavedWorkspaceModule())

        viewModel.establishTestSessionForUnitTests(
            username = "Piotr",
            email = "shared-warehouse@example.com",
            isAdmin = true
        )
        assertTrue(viewModel.devicePresenceId.isNotBlank())
        assertEquals(viewModel.devicePresenceId, viewModel.installationIdentity.installationId)
        viewModel.logout()
        assertFalse(viewModel.isLoggedIn.value)
        assertEquals("shared-warehouse@example.com", viewModel.userEmail.value)

        viewModel.establishTestSessionForUnitTests(
            username = "Piotr",
            email = "xelnarek2@gmail.com",
            isAdmin = true
        )
        assertTrue(viewModel.assignGateRoles("MAG-01", setOf("RECEIVING", "DISPATCH")))
        assertEquals(setOf("WAREHOUSE"), viewModel.gateRolesFor("MAG-01"))
        assertFalse("MAGAZYN-only must not create deliveries", viewModel.canCreateDeliveryGate("MAG-01"))
        assertTrue("MAGAZYN handles receiving", viewModel.canReceiveGate("MAG-01"))
        assertTrue("MAGAZYN handles dispatches", viewModel.canDispatchGate("MAG-01"))

        assertTrue(viewModel.assignGateRoles("BIURO-01", setOf("OFFICE")))
        assertEquals(setOf("OFFICE"), viewModel.gateRolesFor("BIURO-01"))
        assertTrue("BIURO creates deliveries", viewModel.canCreateDeliveryGate("BIURO-01"))
        assertFalse("BIURO-only does not handle physical warehouse operations", viewModel.canOperateWarehouseGate("BIURO-01"))
    }

    @Test
    fun `AppViewModel executes instantaneous optimistic package mutations and updates local inbound and history`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        // 1. Add manual package with status OCZEKIWANIE
        viewModel.addManualPackage(
            awb = "1234567890",
            colli = 2,
            weight = 5.0,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val inbound = viewModel.inboundPackages.value
        val pkg = inbound.find { it.awb == "1234567890" }
        org.junit.Assert.assertNotNull("Package should appear immediately in inboundPackages", pkg)
        assertEquals("OCZEKIWANIE", pkg?.status)
        assertEquals(0, pkg?.scanned)
        assertEquals(2, pkg?.colli)

        // 2. Accept full package without destination -> transitions immediately to ZOSTAJE
        viewModel.acceptFullPackage("1234567890")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val accepted = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertEquals(2, accepted?.scanned)
        assertEquals("ZOSTAJE", accepted?.status)

        // 3. Update destination to PATON
        viewModel.updateDestination("1234567890", "PATON")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val withDest = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertEquals("PATON", withDest?.dest)

        // 4. Accept full package with PATON destination -> issues immediately to history
        viewModel.acceptFullPackage("1234567890")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val inbAfterIssue = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        val histAfterIssue = viewModel.historyPackages.value.find { it.awb == "1234567890" }
        org.junit.Assert.assertNull("Issued package must leave inboundPackages", inbAfterIssue)
        org.junit.Assert.assertNotNull("Issued package must appear in historyPackages", histAfterIssue)
        assertEquals("WYDANE", histAfterIssue?.status)
        assertEquals("PATON", histAfterIssue?.dest)

        // 5. Delete package
        viewModel.deletePackage(histAfterIssue!!.id)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        org.junit.Assert.assertNull(viewModel.historyPackages.value.find { it.awb == "1234567890" })
    }

    @Test
    fun `TextToSpeechHelper prioritizes native offline TTS in AUTO and OFFLINE modes and bounds pending queue`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            assertFalse("AUTO mode must prefer local offline TTS without OpenAI HTTP latency", helper.shouldPreferOnlineTts("AUTO", "sk-test-key"))
            assertFalse("OFFLINE mode must never use OpenAI HTTP TTS", helper.shouldPreferOnlineTts("OFFLINE", "sk-test-key"))
            assertFalse("ONLINE mode without API key must fall back to local TTS", helper.shouldPreferOnlineTts("ONLINE", ""))
            assertTrue("ONLINE mode with non-blank key uses OpenAI TTS", helper.shouldPreferOnlineTts("ONLINE", "Bearer sk-test-key"))

            repeat(6) { idx ->
                helper.speak("Skan $idx", voiceMode = "short", ttsMode = "AUTO")
            }
            assertTrue("Pending FIFO speech queue must stay bounded at <= 4", helper.pendingQueueCountForTest() <= 4)
        } finally {
            helper.shutdown()
        }
        assertEquals(0, helper.pendingQueueCountForTest())
    }

    @Test
    fun `Package status and sector normalization guards against legacy DOSTARCZONA status`() {
        assertEquals("OCZEKIWANIE", com.example.data.AwbValidator.normalizePackageStatus("DOSTARCZONA"))
        assertEquals("OCZEKIWANIE", com.example.data.AwbValidator.normalizePackageStatus(null))
        assertEquals("ZOSTAJE", com.example.data.AwbValidator.normalizePackageStatus(" zostaje "))
        assertEquals("WYDANE", com.example.data.AwbValidator.normalizePackageStatus("wydane"))
        assertEquals("B25", com.example.data.AwbValidator.normalizeSectorName(" b25 "))

        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)
        viewModel.addManualPackage(
            awb = "794801750851",
            colli = 1,
            weight = 3.2,
            dest = " b25 ",
            status = "DOSTARCZONA"
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val added = viewModel.inboundPackages.value.find { it.awb == "794801750851" }
        org.junit.Assert.assertNotNull(added)
        assertEquals("OCZEKIWANIE", added?.status)
        assertEquals("B25", added?.dest)
    }

    @Test
    fun `AppViewModel runSystemTests executes live database validator and server probes`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)

        viewModel.runSystemTests()
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && viewModel.testResults.value.any { it.status == "RUNNING" }) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(25)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val results = viewModel.testResults.value
        assertEquals(6, results.size)
        assertTrue("All diagnostics probes should finish", results.none { it.status == "RUNNING" })

        val dbCheck = results.first { it.name.contains("Room") }
        assertEquals("PASS", dbCheck.status)
        assertTrue(dbCheck.detail.contains("Room OK"))
        assertTrue(dbCheck.detail.contains("Brama SQLite OK"))

        val validatorCheck = results.first { it.name.contains("Walidator AWB") }
        assertEquals("PASS", validatorCheck.status)

        val lanCheck = results.first { it.name.contains("Serwer Web Admin LAN") }
        assertEquals("PASS", lanCheck.status)

        val aiCheck = results.first { it.name.contains("Silnik AI") }
        assertFalse(aiCheck.detail.equals("Brak klucza API", ignoreCase = true))
    }

    @Test
    fun `AtypicalViewModel unregisters connectivity callback cleanly on ViewModelStore clear`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val store = androidx.lifecycle.ViewModelStore()
        val vm = com.example.viewmodel.AtypicalViewModel(application)
        store.put("atypical_test", vm)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        store.clear()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    @Test
    fun `AppViewModel defaults workspace and IMAP email to primary admin email and preserves across cloud disconnect`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val prefs = application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
        prefs.edit().remove("active_user_email").remove("imap_user").commit()

        val viewModel = AppViewModel(application)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.userEmail.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.imapUser.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("active_user_email", null))
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("imap_user", null))

        viewModel.setUserEmail("other@example.com")
        assertEquals("other@example.com", viewModel.userEmail.value)

        viewModel.disconnectGoogleCloud()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, viewModel.userEmail.value)
        assertEquals(AppViewModel.DEFAULT_WORKSPACE_EMAIL, prefs.getString("active_user_email", null))
    }

    @Test
    fun `GeminiService uses exclusive keyless Firebase AI Logic Free Tier models without manual keys`() {
        assertEquals("gemini-helium", com.example.service.PRIMARY_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", com.example.service.FALLBACK_GEMINI_MODEL)
        assertEquals(1600, com.example.service.MAX_OCR_IMAGE_EDGE)
        assertEquals(82, com.example.service.OCR_JPEG_QUALITY)
        assertTrue(com.example.service.isTransientServerErrorMessage("503 Service Unavailable"))

        val vmMethods = AppViewModel::class.java.methods.map { it.name }.toSet()
        assertFalse("Legacy setGeminiApiKey must be removed", vmMethods.contains("setGeminiApiKey"))
        assertFalse("Legacy clearCustomGeminiKey must be removed", vmMethods.contains("clearCustomGeminiKey"))
        assertFalse("Legacy getGeminiApiKey must be removed", vmMethods.contains("getGeminiApiKey"))
    }

    @Test
    fun `OpenAI server credential is never bundled in BuildConfig`() {
        assertFalse(BuildConfig::class.java.fields.any { it.name == "OPENAI_API_KEY" })
        assertEquals("", OpenAiService.getEffectiveOpenAiKey())
    }

    @Test
    fun `Manifest does not declare REQUEST_INSTALL_PACKAGES for external APK updates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(
            "REQUEST_INSTALL_PACKAGES must not be declared",
            requested.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES)
        )
    }

    @Test
    fun `AppViewModel reports honest zero online users when offline and Paczki excludes GLOBAL tab`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val shadowCm = org.robolectric.Shadows.shadowOf(cm)
        shadowCm.setDefaultNetworkActive(false)
        @Suppress("DEPRECATION")
        shadowCm.setActiveNetworkInfo(null)

        val viewModel = AppViewModel(application)
        viewModel.refreshNetworkStatus()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(0, viewModel.activeUsersCount.value)
        assertTrue(viewModel.onlineUsersList.value.isEmpty())
        assertFalse(viewModel.isFirestoreServerConfirmed.value)

        // Verify Paczki tabs no longer include GLOBAL / Screen.Gate
        val paczkiRoutes = com.example.ui.Screen::class.sealedSubclasses.mapNotNull { it.objectInstance?.title }
        assertFalse("Paczki module must not include GLOBAL button", paczkiRoutes.any { it.equals("GLOBAL", ignoreCase = true) })
        assertEquals(6, paczkiRoutes.size)
        assertEquals(setOf("SKANUJ", "BUFOR", "T1/MRN", "BAZA", "RAPORT", "WEB"), paczkiRoutes.toSet())
    }

    @Test
    fun `FirestoreDatabaseProvider always returns the configured shared named database`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val expectedDatabaseId = application.getString(R.string.firestore_database_id)
        assertEquals("com.aistudio.kapikluska.kf5f.svotlh", BuildConfig.APPLICATION_ID)
        assertEquals("1.4", BuildConfig.VERSION_NAME)
        assertEquals(5, BuildConfig.VERSION_CODE)
        assertEquals("gen-lang-client-0133869074", application.getString(R.string.firebase_project_id))
        assertEquals("gen-lang-client-0133869074.firebasestorage.app", application.getString(R.string.firebase_storage_bucket))
        assertEquals("ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8", expectedDatabaseId)

        val first = com.example.data.FirestoreDatabaseProvider.getDatabase(application)
        val second = com.example.data.FirestoreDatabaseProvider.getDatabase(application)

        org.junit.Assert.assertNotNull(first)
        org.junit.Assert.assertSame("All modules must use the same Firestore instance.", first, second)
        assertEquals(expectedDatabaseId, com.example.data.FirestoreDatabaseProvider.getActiveDatabaseName(application))
    }

    @Test
    fun `TextToSpeechHelper synthesizes bounded anti-click PCM studio waveforms for all 7 events`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val helper = com.example.service.TextToSpeechHelper(application)
        try {
            val waveforms = helper.synthesizedWaveformsForTest()
            assertEquals(
                setOf("SUCCESS", "DUPLICATE", "ERROR", "COMPLETE", "SYNC", "TAP"),
                waveforms.keys
            )
            waveforms.forEach { (kind, samples) ->
                assertTrue("$kind buffer should not be empty", samples.size >= 1000)
                assertTrue("$kind start sample should fade in from silence", kotlin.math.abs(samples.first().toInt()) < 30)
                assertTrue("$kind end sample should fade out to silence", kotlin.math.abs(samples.last().toInt()) < 30)
                val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
                assertTrue("$kind peak ($peak) must have audible signal without digital rail clipping", peak in 5000..31000)
            }

            val stepSamples = helper.stepWaveformForTest()
            assertTrue("STEP buffer should not be empty", stepSamples.size >= 1000)
            assertTrue("STEP start sample should fade in from silence", kotlin.math.abs(stepSamples.first().toInt()) < 30)
            assertTrue("STEP end sample should fade out to silence", kotlin.math.abs(stepSamples.last().toInt()) < 30)
            val stepPeak = stepSamples.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("STEP peak ($stepPeak) must have audible signal without clipping", stepPeak in 5000..31000)

            // Verify rapid interleaved chimes, tap feedback, and queued speech shut down cleanly
            helper.playBeepStep()
            helper.playBeepTap()
            helper.playBeepError()
            helper.playBeepTap()
            helper.playBeepComplete()
        } finally {
            helper.shutdown()
        }
    }

    @Test
    fun `DeviceAuthManager validates verified Google sessions and recognizes primary admin email`() {
        assertTrue(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_admin_1",
                isAnonymous = false,
                emailVerified = true,
                providerIds = listOf("google.com"),
                email = "xelnarek2@gmail.com"
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_anon_1",
                isAnonymous = true,
                emailVerified = false,
                providerIds = emptyList(),
                email = null
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isVerifiedGoogleSession(
                uid = "uid_unverified_1",
                isAnonymous = false,
                emailVerified = false,
                providerIds = listOf("google.com"),
                email = "operator@example.com"
            )
        )
        assertTrue(
            com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
                email = "xelnarek2@gmail.com",
                emailVerified = true,
                providerIds = listOf("google.com"),
                isAnonymous = false
            )
        )
        assertTrue(
            com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
                email = "xelnarek@gmail.com",
                emailVerified = true,
                providerIds = listOf("google.com"),
                isAnonymous = false
            )
        )
        assertFalse(
            com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
                email = "employee@example.com",
                emailVerified = true,
                providerIds = listOf("google.com"),
                isAnonymous = false
            )
        )
    }

    @Test
    fun `isPresenceTimestampFresh tolerates slight forward device clock skew without dropping active users`() {
        val now = 1_700_000_000_000L
        assertFalse(com.example.viewmodel.isPresenceTimestampFresh(0L, now))
        assertFalse(com.example.viewmodel.isPresenceTimestampFresh(-100L, now))
        assertTrue(com.example.viewmodel.isPresenceTimestampFresh(now - 59_000L, now))
        assertTrue("Device clock ahead by 15s must remain online", com.example.viewmodel.isPresenceTimestampFresh(now + 15_000L, now))
        assertTrue("Device clock ahead within 5-min window must remain online", com.example.viewmodel.isPresenceTimestampFresh(now + 299_000L, now))
        assertFalse("Device clock ahead beyond 5-min window must be rejected", com.example.viewmodel.isPresenceTimestampFresh(now + 301_000L, now))
        assertFalse("Heartbeat older than 60s must expire", com.example.viewmodel.isPresenceTimestampFresh(now - 61_000L, now))
    }

    @Test
    fun `FirestoreRepository separates serverConfirmed LIVE from cleanBaseline when pending writes exist`() {
        assertFalse(com.example.data.isSnapshotServerConfirmed(isFromCache = true))
        assertTrue(com.example.data.isSnapshotServerConfirmed(isFromCache = false))

        // Server-delivered snapshot with buffered pending write stays LIVE without advancing clean baseline
        assertFalse(com.example.data.isSnapshotCleanBaseline(isFromCache = false, hasPendingWrites = true))
        assertTrue(com.example.data.isSnapshotCleanBaseline(isFromCache = false, hasPendingWrites = false))
        assertFalse(com.example.data.isSnapshotCleanBaseline(isFromCache = true, hasPendingWrites = false))
    }

    @Test
    fun `GeminiService classifies transient AI failures and formats HTTP errors cleanly`() {
        assertTrue(com.example.service.isTransientServerErrorMessage("503 Service Unavailable - high demand"))
        assertTrue(com.example.service.isTransientServerErrorMessage("HTTP 429 Resource Exhausted rate limit"))
        assertFalse(com.example.service.isTransientServerErrorMessage("HTTP 403 App Check token invalid"))
        assertFalse(com.example.service.isTransientServerErrorMessage("HTTP 400 INVALID_ARGUMENT ThinkingLevel.MINIMAL"))
        assertTrue(com.example.service.isTransientAiFailure(IllegalStateException("503 Service Unavailable")))
        assertFalse(com.example.service.isTransientAiFailure(IllegalStateException("HTTP 403 App Check token invalid")))

        val formatted = com.example.service.formatGoogleHttpError(
            403,
            """{"error":{"code":403,"message":"Permission denied","status":"PERMISSION_DENIED"}}"""
        )
        assertEquals("HTTP 403 (PERMISSION_DENIED: Permission denied)", formatted)
        assertFalse(formatted.endsWith(": "))
        assertEquals("HTTP 500", com.example.service.formatGoogleHttpError(500, ""))
    }

    @Test
    fun `rapid sequential multi-colli scans serialize without dropping colli increments`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "MAG-01", isAdmin = false)
        viewModel.multiColliStepByStep.value = true

        viewModel.addManualPackage(
            awb = "5566778899",
            colli = 3,
            weight = 9.0,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        // Fire 3 scans back-to-back concurrently before previous delay finishes
        viewModel.processScan("5566778899")
        viewModel.processScan("5566778899")
        viewModel.processScan("5566778899")

        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline &&
            (viewModel.isScanProcessing.value || viewModel.inboundPackages.value.find { it.awb == "5566778899" }?.status != "ZOSTAJE")
        ) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(50, java.util.concurrent.TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }

        val finalPkg = viewModel.inboundPackages.value.find { it.awb == "5566778899" }
        org.junit.Assert.assertNotNull(finalPkg)
        assertEquals(3, finalPkg?.scanned)
        assertEquals("ZOSTAJE", finalPkg?.status)
        assertFalse(viewModel.isScanProcessing.value)
    }

    @Test
    fun `GateWebFacade normalizes unified roles and embeds operator metadata in state JSON`() {
        val normalized = com.example.gate.GateWebFacade.normalizeWebGateRoles(
            setOf("RECEIVING", "DISPATCH", "BIURO", "KIEROWNIK")
        )
        assertEquals(setOf("OFFICE", "WAREHOUSE", "MANAGER"), normalized)
        assertEquals(
            setOf("WAREHOUSE"),
            com.example.gate.GateWebFacade.normalizeWebGateRoles(setOf("RECEIVING"))
        )

        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = com.example.gate.GateStore(context)
        val syncRepo = com.example.gate.GateCloudSyncRepository(context)
        val warehouseFacade = com.example.gate.GateWebFacade(
            context = context,
            store = store,
            syncRepository = syncRepo,
            operatorNameProvider = { "MAG-01" },
            isAdminProvider = { false },
            rolesProvider = { setOf("RECEIVING") },
            onAfterGateMutation = { _, _ -> }
        )
        val json = org.json.JSONObject(warehouseFacade.buildGateStateJson())
        val op = json.getJSONObject("operator")
        assertEquals("MAG-01", op.getString("name"))
        assertEquals("MAGAZYN", op.getString("roleLabel"))
        assertFalse(op.getBoolean("canCreateDelivery"))
        assertTrue(op.getBoolean("canOperateWarehouse"))
    }

    @Test
    fun `GeminiService classifies HTTP errors and formats clear Polish Free Tier messages`() {
        assertEquals(
            com.example.service.AiFailureCategory.QUOTA_429,
            com.example.service.classifyAiFailureMessage("HTTP 429 RESOURCE_EXHAUSTED")
        )
        assertEquals(
            "Chmura AI chwilowo zajęta — działa lokalny odczyt",
            com.example.service.formatPolishAiErrorMessage(com.example.service.AiFailureCategory.QUOTA_429)
        )
        assertEquals(
            com.example.service.AiFailureCategory.AUTH_401_403,
            com.example.service.classifyAiFailureMessage("HTTP 403 App Check token rejected")
        )
        assertTrue(
            com.example.service.formatPolishAiErrorMessage(com.example.service.AiFailureCategory.AUTH_401_403)
                .contains("App Check")
        )
        assertEquals(
            com.example.service.AiFailureCategory.BILLING_402,
            com.example.service.classifyAiFailureMessage("HTTP 402 Payment Required")
        )
        assertEquals(
            com.example.service.AiFailureCategory.INVALID_400,
            com.example.service.classifyAiFailureMessage("HTTP 400 Invalid Argument")
        )
        assertEquals(
            com.example.service.AiFailureCategory.TRANSIENT_503_TIMEOUT,
            com.example.service.classifyAiFailureMessage("HTTP 503 Unavailable")
        )
        assertEquals(
            com.example.service.AiFailureCategory.TRANSIENT_503_TIMEOUT,
            com.example.service.classifyAiFailureMessage("whatever", isTimeout = true)
        )
        assertTrue(
            com.example.service.formatPolishAiErrorMessage(com.example.service.AiFailureCategory.OFFLINE)
                .contains("ML Kit")
        )
    }

    @Test
    fun `shouldTriggerHighThinkingRetry triggers only on blank empty or low-confidence reads`() {
        assertTrue(com.example.service.shouldTriggerHighThinkingRetry(emptyList(), ""))
        assertTrue(com.example.service.shouldTriggerHighThinkingRetry(emptyList(), "[]"))
        assertTrue(
            com.example.service.shouldTriggerHighThinkingRetry(
                listOf(
                    mapOf(
                        "awb" to "385005576339",
                        "confidence" to "low",
                        "status" to "WYMAGA POTWIERDZENIA"
                    )
                ),
                "[{\"awb\":\"385005576339\"}]"
            )
        )
        assertFalse(
            com.example.service.shouldTriggerHighThinkingRetry(
                listOf(
                    mapOf(
                        "awb" to "385005576339",
                        "confidence" to "high",
                        "status" to "OCZEKIWANIE"
                    )
                ),
                "[{\"awb\":\"385005576339\"}]"
            )
        )
    }

    @Test
    fun `OCR bitmap scaling compression and tall manifest strip tiling obey Free Tier limits`() {
        val largeLabel = android.graphics.Bitmap.createBitmap(2400, 1800, android.graphics.Bitmap.Config.ARGB_8888)
        val scaled = com.example.service.scaleBitmapForOcr(largeLabel)
        assertEquals(1600, maxOf(scaled.width, scaled.height))
        assertEquals(1200, minOf(scaled.width, scaled.height))

        val jpegBytes = com.example.service.compressBitmapForInlineUpload(scaled)
        assertTrue("Compressed JPEG must be non-empty", jpegBytes.isNotEmpty())
        assertTrue("Compressed JPEG must stay below 7MB inline limit", jpegBytes.size < 7 * 1024 * 1024)

        val tallManifest = android.graphics.Bitmap.createBitmap(900, 3200, android.graphics.Bitmap.Config.ARGB_8888)
        val strips = com.example.service.sliceTallManifestIfNeeded(tallManifest)
        assertTrue("Tall manifest (ratio > 2.2) should split into 2-3 overlapping strips", strips.size in 2..3)
        strips.forEach { strip ->
            assertTrue("Each strip longer edge must be <= 1600px", maxOf(strip.width, strip.height) <= 1600)
        }
        assertEquals(
            1,
            com.example.service.sliceTallManifestIfNeeded(scaled).size
        )
    }

    @Test
    fun `AppViewModel Easter Egg enforces 3s click window toggles motto and avoids immediate repeats`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = com.example.viewmodel.AppViewModel(application)
        viewModel.audioEnabled.value = false

        // 5 clicks then >3s gap must reset progress instead of activating on click 7
        repeat(5) { idx ->
            assertEquals(idx + 1, viewModel.registerEasterEggClick(nowMs = 1_000L + idx * 200L))
        }
        assertEquals(1, viewModel.registerEasterEggClick(nowMs = 6_000L))
        assertFalse(viewModel.easterEggActive.value)

        // 6 more rapid clicks reach 7 and activate DTA mode with a non-blank motto
        for (step in 2..6) {
            assertEquals(step, viewModel.registerEasterEggClick(nowMs = 6_000L + step * 150L))
        }
        assertEquals(0, viewModel.registerEasterEggClick(nowMs = 7_100L) { 0 })
        assertTrue(viewModel.easterEggActive.value)
        val firstMotto = viewModel.easterEggMotto.value
        assertTrue(!firstMotto.isNullOrBlank())

        // Direct deactivation clears both flag and motto
        viewModel.deactivateEasterEgg()
        assertFalse(viewModel.easterEggActive.value)
        assertNull(viewModel.easterEggMotto.value)

        // Re-activating with the same random seed (0) must pick a different motto
        repeat(6) { idx ->
            viewModel.registerEasterEggClick(nowMs = 20_000L + idx * 100L) { 0 }
        }
        assertEquals(0, viewModel.registerEasterEggClick(nowMs = 20_700L) { 0 })
        assertTrue(viewModel.easterEggActive.value)
        val secondMotto = viewModel.easterEggMotto.value
        assertTrue(!secondMotto.isNullOrBlank())
        assertNotEquals(firstMotto, secondMotto)
    }
}
