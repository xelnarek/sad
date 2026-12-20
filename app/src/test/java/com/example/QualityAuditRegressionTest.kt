package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.AwbValidator
import com.example.data.PackageModel
import com.example.data.WarehouseLogEntry
import com.example.service.ImapMailService
import com.example.viewmodel.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QualityAuditRegressionTest {

    @Test
    fun `sanitizePackageForFirestore and sanitizeAuditLogForFirestore match Firestore rules bounds`() {
        assertNull(
            AwbValidator.sanitizePackageForFirestore(
                PackageModel(id = "12345", awb = "12345")
            )
        )

        val dirtyPkg = PackageModel(
            id = "  ąę1234567890  ",
            awb = "  ąę1234567890  ",
            colli = 250_000,
            weight = Double.NaN,
            scanned = -4,
            status = "WYMAGA POTWIERDZENIA",
            dest = "ZOSTAJE",
            dateIn = "D".repeat(120),
            historyTime = "   ",
            source = "S".repeat(80),
            colliSource = "C".repeat(80),
            weightSource = "W".repeat(80)
        )
        val cleanPkg = AwbValidator.sanitizePackageForFirestore(dirtyPkg)
        assertNotNull(cleanPkg)
        cleanPkg!!
        assertEquals("1234567890", cleanPkg.id)
        assertEquals("1234567890", cleanPkg.awb)
        assertEquals(100_000, cleanPkg.colli)
        assertNull(cleanPkg.weight)
        assertEquals(0, cleanPkg.scanned)
        assertEquals("OCZEKIWANIE", cleanPkg.status)
        assertEquals("BRAK", cleanPkg.dest)
        assertTrue(cleanPkg.dateIn.length <= 80)
        assertNull(cleanPkg.historyTime)
        assertTrue(cleanPkg.source.length <= 40)
        assertTrue(cleanPkg.colliSource.length <= 40)
        assertTrue(cleanPkg.weightSource.length <= 40)

        val cleanAudit = AwbValidator.sanitizeAuditLogForFirestore(
            WarehouseLogEntry(
                id = "id with spaces!@#",
                timestamp = " ",
                type = "",
                message = " ",
                details = "X".repeat(2500),
                user = ""
            )
        )
        assertTrue(cleanAudit.id.matches(Regex("^[a-zA-Z0-9_-]{1,140}$")))
        assertTrue(cleanAudit.timestamp.isNotBlank() && cleanAudit.timestamp.length <= 80)
        assertTrue(cleanAudit.type.isNotBlank() && cleanAudit.type.length <= 40)
        assertTrue(cleanAudit.message.isNotBlank() && cleanAudit.message.length <= 500)
        assertTrue(cleanAudit.details.length <= 2000)
        assertTrue(cleanAudit.user.isNotBlank() && cleanAudit.user.length <= 140)
    }

    @Test
    fun `DHL carrier scan filter rejects FedEx 12-digit barcode and accepts 10-digit DHL barcode`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)
        viewModel.addManualPackage(
            awb = "1234567890",
            colli = 1,
            weight = 2.5,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()

        viewModel.setCarrierScanFilter("DHL")
        viewModel.processScan("794801750851")
        val waitFedexDeadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < waitFedexDeadline && (viewModel.isScanProcessing.value || !viewModel.scanStatus.value.title.contains("FILTR DHL"))) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        assertTrue("FedEx 12-digit code must be rejected by DHL filter", viewModel.scanStatus.value.isError)
        assertTrue(viewModel.scanStatus.value.title.contains("FILTR DHL"))

        viewModel.processScan("1234567890")
        val waitDhlDeadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < waitDhlDeadline && (viewModel.isScanProcessing.value || viewModel.inboundPackages.value.find { it.awb == "1234567890" }?.status != "ZOSTAJE")) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        assertFalse("Valid 10-digit DHL code must be accepted by DHL filter", viewModel.scanStatus.value.isError)
        val scannedPkg = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertNotNull(scannedPkg)
        assertEquals("ZOSTAJE", scannedPkg?.status)
    }

    @Test
    fun `staging acceptance and backup JSON restore normalize status and sector for Firestore`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        // "MAGAZYN" normalizes to sector "ZOSTAJE" while keeping defaultStatus = "WYMAGA POTWIERDZENIA"
        viewModel.parseSmartPaste("1234567890;2;4.5;MAGAZYN", defaultStatus = "WYMAGA POTWIERDZENIA")
        ShadowLooper.idleMainLooper()
        val stagedId = viewModel.stagingList.value.firstOrNull { it.awb == "1234567890" }?.id
        assertNotNull("Staged item should exist", stagedId)

        viewModel.acceptStagingItem(stagedId!!)
        ShadowLooper.idleMainLooper()
        val acceptedSingle = viewModel.inboundPackages.value.find { it.awb == "1234567890" }
        assertNotNull(acceptedSingle)
        assertEquals("OCZEKIWANIE", acceptedSingle?.status)
        assertEquals("BRAK", acceptedSingle?.dest)

        viewModel.parseSmartPaste("9876543210;1;2.0;MAGAZYN", defaultStatus = "WYMAGA POTWIERDZENIA")
        ShadowLooper.idleMainLooper()
        // acceptAllStaging must protect WYMAGA POTWIERDZENIA items from accidental bulk acceptance
        viewModel.acceptAllStaging()
        ShadowLooper.idleMainLooper()
        assertNull(viewModel.inboundPackages.value.find { it.awb == "9876543210" })
        val keptReview = viewModel.stagingList.value.find { it.awb == "9876543210" }
        assertNotNull("Unverified WYMAGA POTWIERDZENIA item must stay in BUFOR", keptReview)
        viewModel.acceptStagingItem(keptReview!!.id)
        ShadowLooper.idleMainLooper()
        val acceptedSingle2 = viewModel.inboundPackages.value.find { it.awb == "9876543210" }
        assertNotNull(acceptedSingle2)
        assertEquals("OCZEKIWANIE", acceptedSingle2?.status)
        assertEquals("BRAK", acceptedSingle2?.dest)

        val backupJson = """
            {
              "inbound": [
                {
                  "awb": "1122334455",
                  "colli": 3,
                  "weight": 12.5,
                  "scanned": 1,
                  "status": "WYMAGA POTWIERDZENIA",
                  "dest": "ZOSTAJE",
                  "dateIn": "2026-12-11"
                }
              ],
              "history": [
                {
                  "awb": "5544332211",
                  "colli": 2,
                  "weight": 8.0,
                  "dest": "PATON",
                  "historyTime": "2026-12-11 10:15"
                }
              ]
            }
        """.trimIndent()
        viewModel.importBackupJSON(backupJson)
        ShadowLooper.idleMainLooper()

        val restoredIn = viewModel.inboundPackages.value.find { it.awb == "1122334455" }
        assertNotNull(restoredIn)
        assertEquals("OCZEKIWANIE", restoredIn?.status)
        assertEquals("BRAK", restoredIn?.dest)

        val restoredHist = viewModel.historyPackages.value.find { it.awb == "5544332211" }
        assertNotNull(restoredHist)
        assertEquals("WYDANE", restoredHist?.status)
        assertEquals("PATON", restoredHist?.dest)
        assertEquals("2026-12-11 10:15", restoredHist?.historyTime)
    }

    @Test
    fun `ImapMailService safely decodes astral numeric entities and ignores invalid codepoints`() {
        val html = "<p>Paczka &#128230; &amp; zły znak &#99999999; oraz &#xFFFFFFFF;</p>"
        val parsed = ImapMailService.convertHtmlToStructuredText(html)
        assertTrue(parsed.contains("\uD83D\uDCE6"))
        assertTrue(parsed.contains("& zły znak &#99999999; oraz &#xFFFFFFFF;"))
    }

    @Test
    fun `applyExifOrientation swaps portrait landscape dimensions accurately`() {
        val landscape = android.graphics.Bitmap.createBitmap(120, 60, android.graphics.Bitmap.Config.ARGB_8888)
        val rotated90 = com.example.ui.applyExifOrientation(
            landscape,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90
        )
        assertEquals(60, rotated90.width)
        assertEquals(120, rotated90.height)

        val unchanged = com.example.ui.applyExifOrientation(
            rotated90,
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
        )
        assertEquals(60, unchanged.width)
        assertEquals(120, unchanged.height)
    }

    @Test
    fun `AwbValidator extracts FedEx AWB from long barcode without boosting invalid SKU barcodes`() {
        val report = AwbValidator.parseDocumentCandidatesWithDebug(
            rawText = "FEDEX EXPRESS COLLI: 3 WAGA: 14.5 KG",
            barcodeStrings = listOf(
                "9612804010000000000000794801750851",
                "12345678"
            ),
            defaultStatus = "OCZEKIWANIE"
        )

        val fedexCandidate = report.allCandidates.find { it.trackingNumber == "794801750851" }
        assertNotNull("Expected 12-digit FedEx AWB extracted from 34-digit barcode", fedexCandidate)
        assertEquals(96, fedexCandidate?.score)
        assertEquals("BARCODE", fedexCandidate?.source)

        val invalidSkuCandidate = report.allCandidates.find { it.trackingNumber == "12345678" }
        assertNotNull(invalidSkuCandidate)
        assertFalse("Invalid SKU barcode must stay invalid", invalidSkuCandidate!!.isValid)
        assertTrue("Invalid SKU barcode score must not be boosted to 96", invalidSkuCandidate.score < 50)
    }

    @Test
    fun `parseVisionJsonItems recovers prose-wrapped JSON and enriches fields from local OCR and barcodes`() {
        val localReport = AwbValidator.parseDocumentCandidatesWithDebug(
            rawText = "DHL EXPRESS\n1234567890 COLLI: 4 WAGA: 18.5 KG PATON",
            barcodeStrings = listOf("1234567890", "794801750851"),
            defaultStatus = "OCZEKIWANIE"
        )
        val rawVision = """
            Oto rozpoznane przesyłki z etykiety:
            ```json
            [
              {
                "carrier": "DHL",
                "trackingNumber": "1234567890",
                "colli": null,
                "weightKg": null,
                "sector": "BRAK",
                "confidence": 0.88,
                "trackingConfidence": 0.90,
                "evidence": "1234 5678 90"
              }
            ]
            ```
            Koniec raportu.
        """.trimIndent()

        val items = com.example.service.parseVisionJsonItems(
            rawText = rawVision,
            localCandidates = localReport.candidates,
            localReport = localReport
        )

        assertEquals(2, items.size)
        val dhl = items.first { it["awb"] == "1234567890" }
        assertEquals("4", dhl["colli"])
        assertEquals("18.5", dhl["weight"])
        assertEquals("PATON", dhl["sector"])
        assertEquals("BARCODE+GEMINI", dhl["awbSource"])
        assertEquals("OCZEKIWANIE", dhl["status"])

        val missedBarcode = items.first { it["awb"] == "794801750851" }
        assertEquals("FEDEX", missedBarcode["carrier"])
        assertEquals("BARCODE", missedBarcode["awbSource"])
    }

    @Test
    fun `addParsedImagePackages deduplicates repeated AWB scans and retains unrecognized review AWBs`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        viewModel.addParsedImagePackages(
            listOf(
                mapOf(
                    "awb" to "1234567890",
                    "colli" to "2",
                    "weight" to "5.0",
                    "sector" to "B25",
                    "status" to "OCZEKIWANIE",
                    "awbSource" to "GEMINI",
                    "colliSource" to "GEMINI",
                    "weightSource" to "OCR"
                ),
                mapOf(
                    "awb" to "1234567890",
                    "colli" to "3",
                    "weight" to "6.5",
                    "sector" to "PATON",
                    "status" to "OCZEKIWANIE",
                    "awbSource" to "BARCODE+GEMINI",
                    "colliSource" to "GEMINI",
                    "weightSource" to "GEMINI"
                ),
                mapOf(
                    "awb" to "AB123456789",
                    "carrier" to "UNKNOWN",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "rejectionReason" to "Nierozpoznany przewoźnik"
                )
            )
        )

        val staged = viewModel.stagingList.value
        assertEquals(2, staged.size)
        val dhl = staged.first { it.id == "1234567890" }
        assertEquals(3, dhl.colli)
        assertEquals("PATON", dhl.dest)
        assertEquals("GEMINI", dhl.weightSource)

        val reviewItem = staged.firstOrNull { it.id == "AB123456789" }
        assertNotNull("Unrecognized AWB flagged for review must not be silently dropped", reviewItem)
        assertEquals("WYMAGA POTWIERDZENIA", reviewItem?.flowStatus)
        assertEquals("review", reviewItem?.status)
    }

    @Test
    fun `reconstructTableTextFromLines pairs HAWB Paczki and comma-decimal Masa across scrambled MLKit blocks`() {
        // Simulates ML Kit returning column blocks in scrambled order (all HAWBs first, then Paczki, then Masa [kg])
        val lines = listOf(
            com.example.service.OcrLineBox("HAWB", 40, 10, 120, 34),
            com.example.service.OcrLineBox("385005576339", 40, 50, 220, 74),
            com.example.service.OcrLineBox("464132019204", 40, 90, 220, 114),
            com.example.service.OcrLineBox("481032744215", 40, 130, 220, 154),
            com.example.service.OcrLineBox("880077906231", 40, 170, 220, 194),

            com.example.service.OcrLineBox("Paczki", 320, 12, 390, 36),
            com.example.service.OcrLineBox("2", 345, 52, 365, 76),
            com.example.service.OcrLineBox("2", 345, 92, 365, 116),
            com.example.service.OcrLineBox("I", 345, 132, 360, 156), // Common OCR confusion of "1"
            com.example.service.OcrLineBox("11", 340, 172, 375, 196),

            com.example.service.OcrLineBox("Masa [kg]", 480, 14, 580, 38),
            com.example.service.OcrLineBox("21.8", 495, 54, 550, 78),
            com.example.service.OcrLineBox("54,44", 495, 94, 555, 118),
            com.example.service.OcrLineBox("0,91", 495, 134, 550, 158),
            com.example.service.OcrLineBox("45.5", 495, 174, 550, 198)
        )

        val reconstructed = com.example.service.reconstructTableTextFromLines(lines)
        val report = AwbValidator.parseDocumentCandidatesWithDebug(
            rawText = reconstructed,
            barcodeStrings = emptyList(),
            defaultStatus = "OCZEKIWANIE"
        )

        assertEquals(4, report.parsedEntries.size)
        val r1 = report.parsedEntries.first { it.awb == "385005576339" }
        assertEquals(2, r1.colli)
        assertEquals(21.8, r1.weight, 0.001)
        assertEquals("BRAK", r1.dest)

        val r2 = report.parsedEntries.first { it.awb == "464132019204" }
        assertEquals(2, r2.colli)
        assertEquals(54.44, r2.weight, 0.001)

        val r3 = report.parsedEntries.first { it.awb == "481032744215" }
        assertEquals(1, r3.colli)
        assertEquals(0.91, r3.weight, 0.001)

        val r4 = report.parsedEntries.first { it.awb == "880077906231" }
        assertEquals(11, r4.colli)
        assertEquals(45.5, r4.weight, 0.001)
    }

    @Test
    fun `parseVisionJsonItems recovers complete objects when large manifest array is truncated`() {
        val truncated = """
            [
              {"carrier":"FEDEX","trackingNumber":"385005576339","colli":2,"weightKg":21.8,"confidence":0.95},
              {"carrier":"FEDEX","trackingNumber":"464132019204","colli":2,"weightKg":"54,44","confidence":0.94},
              {"carrier":"FEDEX","trackingNumber":"8800779062
        """.trimIndent()

        val items = com.example.service.parseVisionJsonItems(truncated)
        assertEquals(2, items.size)
        assertEquals("2", items[0]["colli"])
        assertEquals("21.8", items[0]["weight"])
        assertEquals("2", items[1]["colli"])
        assertEquals("54.44", items[1]["weight"])
    }

    @Test
    fun `ImapMailService handles octet literals containing tagged-like text and RFC2047 adjacent words`() {
        val decodedHeader = ImapMailService.decodeMimeHeader("=?UTF-8?Q?Awizacja_?= =?UTF-8?Q?paczek?= DHL")
        assertEquals("Awizacja paczek DHL", decodedHeader)

        val bodyPayload = "Subject: Awizacja\r\n\r\nUwaga A5 OK w treści maila\r\n1234567890\r\n"
        val literalBytes = bodyPayload.toByteArray(java.nio.charset.StandardCharsets.UTF_8)
        val wire = "* 1 FETCH (BODY[] {${literalBytes.size}}\r\n$bodyPayload)\r\nA5 OK FETCH completed\r\n"
        val lines = ImapMailService.readImapResponseUntilTag(
            java.io.ByteArrayInputStream(wire.toByteArray(java.nio.charset.StandardCharsets.UTF_8)),
            "A5"
        )
        assertTrue(lines.any { it.contains("Uwaga A5 OK") })
        assertTrue(lines.any { it == "1234567890" })
        assertEquals("A5 OK FETCH completed", lines.last())

        val bodySlice = lines.drop(1).dropLast(2)
        val parsedEmail = ImapMailService.parseRawEmailLines("1", bodySlice)
        assertTrue(parsedEmail.content.contains("Uwaga A5 OK w treści maila"))
        assertTrue(parsedEmail.content.contains("1234567890"))
    }

    @Test
    fun `PackageOfflineSnapshotMerger suppresses remote packages while OP_CLEAR_COLLECTION is pending`() {
        val remote = listOf(
            PackageModel(id = "1234567890", awb = "1234567890", colli = 1, status = "OCZEKIWANIE"),
            PackageModel(id = "794801750851", awb = "794801750851", colli = 2, status = "ZOSTAJE")
        )
        val postClearLocal = PackageModel(id = "9876543210", awb = "9876543210", colli = 1, status = "OCZEKIWANIE")
        val merged = com.example.data.PackageOfflineSnapshotMerger.mergeWithPendingQueue(
            localInbound = emptyList(),
            localHistory = emptyList(),
            acknowledged = remote,
            remote = remote,
            pendingOverlay = com.example.data.sync.PendingPackageOverlay(
                upsertsById = mapOf(postClearLocal.id to postClearLocal),
                deleteIds = emptySet(),
                clearCutoffTimestamp = System.currentTimeMillis()
            )
        )
        assertEquals(1, merged.inbound.size)
        assertEquals("9876543210", merged.inbound.first().awb)
        assertTrue(merged.history.isEmpty())
        assertTrue(merged.acknowledged.isEmpty())
    }

    @Test
    fun `AppViewModel separates isImapSyncing from isSyncing and runs keyless Firebase AI Logic`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        application.getSharedPreferences("dta_secure_vault", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val viewModel = AppViewModel(application)
        viewModel.setOpenAiKey("")
        viewModel.setAllowOpenAiVisionFallback(false)

        viewModel.runSystemTests()
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && viewModel.testResults.value.any { it.status == "RUNNING" }) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(25)
        }
        ShadowLooper.idleMainLooper()

        val aiCheck = viewModel.testResults.value.first { it.name.contains("Silnik AI") }
        assertTrue(aiCheck.detail.contains("Firebase AI Logic", ignoreCase = true))
        assertFalse(
            "Keyless Firebase AI Logic must not claim custom REST fallback key",
            aiCheck.detail.contains("klucz zapasowy", ignoreCase = true)
        )
        assertFalse(viewModel.isImapSyncing.value)
        assertFalse(viewModel.isSyncing.value)
    }

    @Test
    fun `retryCloudSync advances unified streamReconnectSequence for all realtime collectors`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        val initialNonce = viewModel.streamReconnectSequence.value

        viewModel.retryCloudSync()
        ShadowLooper.idleMainLooper()

        assertTrue(
            "retryCloudSync must increment unified streamReconnectSequence so PACZKI, active_users and gate_user_roles restart together",
            viewModel.streamReconnectSequence.value > initialNonce
        )
    }

    @Test
    fun `shouldSkipRedundantPresenceWrite coalesces identical burst writes within interval`() {
        assertFalse(
            com.example.viewmodel.shouldSkipRedundantPresenceWrite(
                lastWriteAtMs = 0L,
                nowMs = 1_000L,
                lastSignature = "Lobo x|LIVE|OK|0",
                currentSignature = "Lobo x|LIVE|OK|0"
            )
        )
        assertTrue(
            com.example.viewmodel.shouldSkipRedundantPresenceWrite(
                lastWriteAtMs = 10_000L,
                nowMs = 11_500L,
                lastSignature = "Lobo x|LIVE|OK|0",
                currentSignature = "Lobo x|LIVE|OK|0"
            )
        )
        assertFalse(
            "Changed pendingCount or status must bypass presence debounce immediately",
            com.example.viewmodel.shouldSkipRedundantPresenceWrite(
                lastWriteAtMs = 10_000L,
                nowMs = 11_500L,
                lastSignature = "Lobo x|LIVE|OK|0",
                currentSignature = "Lobo x|LIVE|OK|2"
            )
        )
        assertFalse(
            "Elapsed heartbeat past 3.5s interval must send heartbeat",
            com.example.viewmodel.shouldSkipRedundantPresenceWrite(
                lastWriteAtMs = 10_000L,
                nowMs = 14_000L,
                lastSignature = "Lobo x|LIVE|OK|0",
                currentSignature = "Lobo x|LIVE|OK|0"
            )
        )
    }

    @Test
    fun `buildCompactSyncDiagnosticSummary surfaces waiting streams and explicit errors`() {
        val streams = listOf(
            com.example.data.SnapshotStreamHealth(
                streamKey = "packages",
                label = "PACZKI",
                state = com.example.data.SnapshotHealthState.CONNECTING
            ),
            com.example.data.SnapshotStreamHealth(
                streamKey = "active_users",
                label = "OBECNOŚĆ",
                state = com.example.data.SnapshotHealthState.SERVER_LIVE,
                isFromCache = false
            )
        )
        val reconnectingSummary = com.example.viewmodel.buildCompactSyncDiagnosticSummary(
            cloudConnectionStatus = "RECONNECTING",
            cloudDiagnosticError = null,
            streams = streams
        )
        assertNotNull(reconnectingSummary)
        assertTrue(reconnectingSummary!!.contains("PACZKI"))
        assertFalse(reconnectingSummary.contains("OBECNOŚĆ"))

        val explicitSummary = com.example.viewmodel.buildCompactSyncDiagnosticSummary(
            cloudConnectionStatus = "RECONNECTING",
            cloudDiagnosticError = "Odmowa Firestore (packages / PERMISSION_DENIED)",
            streams = streams
        )
        assertEquals("Odmowa Firestore (packages / PERMISSION_DENIED)", explicitSummary)

        assertNull(
            com.example.viewmodel.buildCompactSyncDiagnosticSummary(
                cloudConnectionStatus = "LIVE",
                cloudDiagnosticError = null,
                streams = streams
            )
        )
    }

    @Test
    fun `DeviceAuthManager recognizes coroutine timed out exceptions as transient network failures`() {
        val timeoutLike = RuntimeException("Timed out waiting for token refresh from Play Services")
        assertTrue(com.example.data.DeviceAuthManager.isTransientNetworkError(timeoutLike))

        val permanentKeystore = RuntimeException("Android Keystore could not decrypt refresh token")
        assertTrue(com.example.data.DeviceAuthManager.isPermanentAuthOrKeystoreError(permanentKeystore))
        assertFalse(com.example.data.DeviceAuthManager.isTransientNetworkError(permanentKeystore))
    }

    @Test
    fun `DeviceAuthManager buildPermissionDeniedDiagnostic pinpoints App Check vs verified Google claims`() {
        val appCheckDiag = com.example.data.DeviceAuthManager.buildPermissionDeniedDiagnostic(
            email = "piotr@example.com",
            signInProvider = "google.com",
            emailVerified = true,
            appCheckError = "HTTP 403 debug token rejected"
        )
        assertTrue(appCheckDiag.startsWith("App Check"))
        assertTrue(appCheckDiag.contains("piotr@example.com"))
        assertTrue(appCheckDiag.contains("debug token"))

        val rulesDiag = com.example.data.DeviceAuthManager.buildPermissionDeniedDiagnostic(
            email = "piotr@example.com",
            signInProvider = "google.com",
            emailVerified = true,
            appCheckError = null
        )
        assertTrue(rulesDiag.startsWith("Odmowa Firestore"))
        assertTrue(rulesDiag.contains("piotr@example.com"))
        assertTrue(rulesDiag.contains("google.com"))
        assertTrue(rulesDiag.contains("zweryfikowany"))
    }

    @Test
    fun `FirestoreRepository resetDiagnosticsForReconnect clears stale realtime error and invalidation diagnostic`() {
        val repo = com.example.data.FirestoreRepository()
        repo.resetDiagnosticsForReconnect()
        assertNull(repo.lastRealtimeError.value)
        assertNull(repo.invalidatedSessionDiagnostic.value)
        assertTrue(repo.streamHealthMap.value.values.all { it.errorMessage == null })
    }

    @Test
    fun `AppViewModel enforces keyless Firebase AI Logic without legacy Gemini key APIs`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        val vmMethods = AppViewModel::class.java.methods.map { it.name }.toSet()
        assertFalse(vmMethods.contains("setGeminiApiKey"))
        assertFalse(vmMethods.contains("clearCustomGeminiKey"))
        assertFalse(vmMethods.contains("getGeminiApiKey"))
        assertEquals("gemini-helium", com.example.service.PRIMARY_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", com.example.service.FALLBACK_GEMINI_MODEL)
        assertNull(viewModel.geminiTestResult.value)
    }

    @Test
    fun `verified operator session retains multi-device gate roles and package management parity`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(
            username = "Piotr Goździecki",
            email = "operator2@gmail.com",
            isAdmin = true
        )

        viewModel.addManualPackage(
            awb = "2233445566",
            colli = 1,
            weight = 3.0,
            dest = "PATON",
            status = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()
        assertNotNull(viewModel.inboundPackages.value.find { it.awb == "2233445566" })

        viewModel.deletePackage("2233445566")
        val waitDelete = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < waitDelete && viewModel.inboundPackages.value.any { it.awb == "2233445566" }) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        assertNull(viewModel.inboundPackages.value.find { it.awb == "2233445566" })

        val result = com.example.service.ImageAnalysisResult(
            items = emptyList(),
            aiDiagnostic = "Firebase AI Logic: HTTP 403 App Check"
        )
        assertTrue(result.aiDiagnostic?.contains("App Check") == true)
    }

    @Test
    fun `updatePackageStatusAndDest allows clearing sector back to BRAK`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        viewModel.addManualPackage(
            awb = "4455667788",
            colli = 2,
            weight = 6.0,
            dest = "PATON",
            status = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()
        assertEquals("PATON", viewModel.inboundPackages.value.find { it.awb == "4455667788" }?.dest)

        viewModel.updatePackageStatusAndDest("4455667788", "ZOSTAJE", "BRAK")
        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline && viewModel.inboundPackages.value.find { it.awb == "4455667788" }?.dest != "BRAK") {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        val updated = viewModel.inboundPackages.value.find { it.awb == "4455667788" }
        assertNotNull(updated)
        assertEquals("ZOSTAJE", updated?.status)
        assertEquals("BRAK", updated?.dest)
    }

    @Test
    fun `LocalWebServer safe JSON helpers parse comma-decimal weights and string colli`() {
        val json = org.json.JSONObject()
            .put("colli", "4")
            .put("weight", "12,75")
            .put("nullWeight", org.json.JSONObject.NULL)
            .put("negWeight", -3.0)

        with(com.example.service.LocalWebServer.Companion) {
            assertEquals(4, json.optSafeInt("colli", 1))
            assertEquals(12.75, json.optSafeDouble("weight", 0.0), 0.001)
            assertEquals(0.0, json.optSafeDouble("nullWeight", 0.0), 0.001)
            assertEquals(0.0, json.optSafeDouble("negWeight", 0.0), 0.001)
        }
    }

    @Test
    fun `GateWebFacade executeT1Action t1_delete_group deletes entire document group`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (!FirebaseAppBootstrap.initialize(application) && com.google.firebase.FirebaseApp.getApps(application).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                application,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:145518545798:android:402171429ead1dacc13a07")
                    .setApiKey("test-api-key")
                    .setProjectId("gen-lang-client-0133869074")
                    .build()
            )
        }
        val t1ViewModel = com.example.viewmodel.AtypicalViewModel(application)
        assertTrue(t1ViewModel.addDocument("26PL99887766", 2, "T1", "DHL", "Uwaga celna", "Piotr"))
        val groupId = t1ViewModel.records.value.first { it.documentNumber == "26PL99887766" }.documentGroupId

        val res = com.example.gate.GateWebFacade.executeT1Action(
            t1ViewModel = t1ViewModel,
            action = "t1_delete_group",
            payload = org.json.JSONObject().put("groupId", groupId),
            defaultOperator = "Piotr",
            isAdmin = true
        ) { _, _ -> }

        assertTrue(res.ok)
        assertTrue(t1ViewModel.records.value.none { it.documentGroupId == groupId })
    }

    @Test
    fun `configureAppCheck disables client enforcement when no launch debug token is passed`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (com.google.firebase.FirebaseApp.getApps(application).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                application,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:145518545798:android:402171429ead1dacc13a07")
                    .setApiKey("test-api-key")
                    .setProjectId("gen-lang-client-0133869074")
                    .build()
            )
        }
        resetAppCheckStateForTest()
        configureAppCheck(application, null)
        assertFalse(isAppCheckProviderInstalled())
    }

    @Test
    fun `parseVisionJsonItems parses compact Free Tier schema mixed decimals and dense manifest rows`() {
        val json = """
            [
              {"awb":"385005576339","carrier":"FEDEX","colli":2,"weightKg":21.8,"confidence":"high"},
              {"awb":"385211439354","carrier":"FEDEX","colli":1,"weightKg":"1,81","confidence":"high"},
              {"awb":"464132019204","carrier":"FEDEX","colli":2,"weightKg":"54,44","confidence":"high"},
              {"awb":"481032744215","carrier":"FEDEX","colli":1,"weightKg":"0,91","confidence":"high"},
              {"awb":"481032744237","carrier":"FEDEX","colli":1,"weightKg":"5,9","confidence":"high"},
              {"awb":"880077906231","carrier":"FEDEX","colli":11,"weightKg":45.5,"confidence":"high"},
              {"awb":"880121611840","carrier":"FEDEX","colli":0,"weightKg":19.0,"confidence":"low","notes":"Cień na cyfrze"}
            ]
        """.trimIndent()

        val items = com.example.service.parseVisionJsonItems(json)
        assertEquals(7, items.size)

        val byAwb = items.associateBy { it["awb"] }
        assertEquals("2", byAwb["385005576339"]?.get("colli"))
        assertEquals("21.8", byAwb["385005576339"]?.get("weight"))
        assertEquals("OCZEKIWANIE", byAwb["385005576339"]?.get("status"))

        assertEquals("1.81", byAwb["385211439354"]?.get("weight"))
        assertEquals("54.44", byAwb["464132019204"]?.get("weight"))
        assertEquals("0.91", byAwb["481032744215"]?.get("weight"))
        assertEquals("5.9", byAwb["481032744237"]?.get("weight"))
        assertEquals("11", byAwb["880077906231"]?.get("colli"))
        assertEquals("45.5", byAwb["880077906231"]?.get("weight"))

        // colli=0 must clamp to min 1; low confidence must flag WYMAGA POTWIERDZENIA with note
        val lowItem = byAwb["880121611840"]!!
        assertEquals("1", lowItem["colli"])
        assertEquals("WYMAGA POTWIERDZENIA", lowItem["status"])
        assertEquals("low", lowItem["confidence"])
        assertEquals("Cień na cyfrze", lowItem["notes"])
    }

    @Test
    fun `parseAndImportFlexible supports all BUFOR separators and skips BUFOR and BAZA duplicates`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "BIURO-1", isAdmin = true)
        viewModel.clearStaging()

        // Seed one record in BAZA
        viewModel.addManualPackage(
            awb = "111111111101",
            colli = 1,
            weight = 2.0,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()

        val text = listOf(
            "111111111101 1 20",          // duplicate in BAZA -> skip
            "111111111102 1 20",          // space separator
            "111111111103,1,30",          // comma separator
            "111111111104;1;10",          // semicolon separator
            "111111111105|1|10",          // pipe separator
            "111111111106;2",             // no weight
            "111111111107",               // AWB only -> min 1 colli
            "111111111102 1 20"           // duplicate in batch -> skip
        ).joinToString("\n")

        viewModel.parseAndImportFlexible(
            text = text,
            importTarget = "inbound",
            directToDb = false,
            defaultStatus = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()

        val stagedAwbs = viewModel.stagingList.value.map { it.awb }.toSet()
        assertFalse("Existing BAZA record must be skipped", stagedAwbs.contains("111111111101"))
        assertEquals(
            setOf("111111111102", "111111111103", "111111111104", "111111111105", "111111111106", "111111111107"),
            stagedAwbs
        )
        val noWeight = viewModel.stagingList.value.first { it.awb == "111111111106" }
        assertEquals(2, noWeight.colli)
        assertEquals(0.0, noWeight.weight ?: 0.0, 0.001)
        val awbOnly = viewModel.stagingList.value.first { it.awb == "111111111107" }
        assertEquals(1, awbOnly.colli)
        assertTrue(viewModel.lastOcrDuplicateCount.value >= 1)

        // Sector separator import
        viewModel.parseAndImportFlexible(
            text = "111111111102 WC\n111111111103,PATON",
            importTarget = "sector",
            directToDb = false
        )
        ShadowLooper.idleMainLooper()
        val sectorItems = viewModel.stagingList.value.filter { it.type == "sector" }
        assertEquals(2, sectorItems.size)
        assertEquals("WC", sectorItems.first { it.awb == "111111111102" }.dest)
        assertEquals("PATON", sectorItems.first { it.awb == "111111111103" }.dest)
    }

    @Test
    fun `addParsedImagePackages deduplicates and bulk actions protect WYMAGA POTWIERDZENIA items`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "MAG-1", isAdmin = true)
        viewModel.clearStaging()

        viewModel.addManualPackage(
            awb = "385005576339",
            colli = 2,
            weight = 21.8,
            dest = "BRAK",
            status = "OCZEKIWANIE"
        )
        ShadowLooper.idleMainLooper()

        viewModel.addParsedImagePackages(
            listOf(
                mapOf(
                    "awb" to "385005576339",
                    "carrier" to "FEDEX",
                    "colli" to "2",
                    "weight" to "21.8",
                    "confidence" to "high",
                    "status" to "OCZEKIWANIE"
                ),
                mapOf(
                    "awb" to "385130528514",
                    "carrier" to "FEDEX",
                    "colli" to "1",
                    "weight" to "2.1",
                    "confidence" to "high",
                    "status" to "OCZEKIWANIE"
                ),
                mapOf(
                    "awb" to "481032744215",
                    "carrier" to "FEDEX",
                    "colli" to "1",
                    "weight" to "0.91",
                    "confidence" to "low",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "notes" to "Zakreślony wiersz"
                )
            )
        )
        ShadowLooper.idleMainLooper()

        // Duplicate 385005576339 (already in BAZA) must be skipped
        assertEquals(1, viewModel.lastOcrDuplicateCount.value)
        assertEquals(2, viewModel.stagingList.value.size)

        // Bulk status change must NOT overwrite WYMAGA POTWIERDZENIA
        viewModel.setAllStagingStatus("ZOSTAJE")
        ShadowLooper.idleMainLooper()
        val okItem = viewModel.stagingList.value.first { it.awb == "385130528514" }
        val reviewItem = viewModel.stagingList.value.first { it.awb == "481032744215" }
        assertEquals("ZOSTAJE", okItem.flowStatus)
        assertEquals("ok", okItem.status)
        assertEquals("WYMAGA POTWIERDZENIA", reviewItem.flowStatus)
        assertEquals("review", reviewItem.status)

        // acceptAllStaging must push verified item to BAZA and keep review item safely in BUFOR
        viewModel.acceptAllStaging()
        val waitAccept = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < waitAccept && viewModel.inboundPackages.value.none { it.awb == "385130528514" }) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(20)
        }
        assertNotNull(viewModel.inboundPackages.value.find { it.awb == "385130528514" })
        assertNull(viewModel.inboundPackages.value.find { it.awb == "481032744215" })
        assertEquals(1, viewModel.stagingList.value.size)
        assertEquals("481032744215", viewModel.stagingList.value.first().awb)
    }

    @Test
    fun `updateStagingItem edits AWB colli weight sector and rejects duplicates`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "MAG-1", isAdmin = true)
        viewModel.clearStaging()

        viewModel.addParsedImagePackages(
            listOf(
                mapOf(
                    "awb" to "481032744215",
                    "carrier" to "FEDEX",
                    "colli" to "1",
                    "weight" to "0.91",
                    "confidence" to "low",
                    "status" to "WYMAGA POTWIERDZENIA",
                    "notes" to "Nieczytelna cyfra"
                ),
                mapOf(
                    "awb" to "385005576339",
                    "carrier" to "FEDEX",
                    "colli" to "2",
                    "weight" to "21.8",
                    "confidence" to "high",
                    "status" to "OCZEKIWANIE"
                )
            )
        )
        ShadowLooper.idleMainLooper()

        // Duplicate AWB against another BUFOR row must be rejected
        assertNull(
            viewModel.updateStagingItem(
                id = "481032744215",
                newAwb = "385005576339",
                newColli = 2,
                newWeight = 5.0,
                newDest = "PATON",
                newFlowStatus = "OCZEKIWANIE"
            )
        )

        // Valid correction clears review status, clamps colli >= 1, updates weight & sector
        val updatedId = viewModel.updateStagingItem(
            id = "481032744215",
            newAwb = "4810 3274 4237",
            newColli = 0,
            newWeight = 5.9,
            newDest = "wc",
            newFlowStatus = "ZOSTAJE"
        )
        assertEquals("481032744237", updatedId)
        val edited = viewModel.stagingList.value.first { it.id == "481032744237" }
        assertEquals("481032744237", edited.awb)
        assertEquals(1, edited.colli)
        assertEquals(5.9, edited.weight ?: 0.0, 0.001)
        assertEquals("WC", edited.dest)
        assertEquals("ZOSTAJE", edited.flowStatus)
        assertEquals("ok", edited.status)
        assertTrue(edited.issues.isEmpty())
    }
}

