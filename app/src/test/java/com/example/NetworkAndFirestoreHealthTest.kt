package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.ActiveUserPresence
import com.example.data.NetworkTransportKind
import com.example.data.SnapshotHealthState
import com.example.data.SnapshotStreamHealth
import com.example.data.classifyNetworkCapabilities
import com.example.data.formatRelativeAgeShort
import com.example.gate.GateScreen
import com.example.ui.SummaryTab
import com.example.ui.components.DetailedNetworkAndSnapshotCard
import com.example.ui.components.GateCollectionsSnapshotBreakdown
import com.example.ui.components.MultiUserPresenceListCard
import com.example.ui.theme.KapiTheme
import com.example.viewmodel.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class NetworkAndFirestoreHealthTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun ensureFirebaseInitialized(context: Context) {
        if (!FirebaseAppBootstrap.initialize(context) && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:145518545798:android:402171429ead1dacc13a07")
                    .setApiKey("test-api-key")
                    .setProjectId("gen-lang-client-0133869074")
                    .setStorageBucket("gen-lang-client-0133869074.firebasestorage.app")
                    .build()
            )
        }
    }

    @Test
    fun `classifyNetworkCapabilities detects WiFi LTE metered VPN and captive unvalidated offline`() {
        val wifi = classifyNetworkCapabilities(
            hasInternet = true,
            isValidated = true,
            hasWifi = true,
            hasCellular = false,
            hasEthernet = false,
            hasVpn = false,
            isNotMetered = true
        )
        assertTrue(wifi.isOnline)
        assertEquals(NetworkTransportKind.WIFI, wifi.transportKind)
        assertFalse(wifi.isMetered)

        val lteVpn = classifyNetworkCapabilities(
            hasInternet = true,
            isValidated = true,
            hasWifi = false,
            hasCellular = true,
            hasEthernet = false,
            hasVpn = true,
            isNotMetered = false
        )
        assertTrue(lteVpn.isOnline)
        assertEquals(NetworkTransportKind.CELLULAR, lteVpn.transportKind)
        assertTrue(lteVpn.isMetered)
        assertEquals("5G / LTE + VPN", lteVpn.transportLabel)

        val captivePortal = classifyNetworkCapabilities(
            hasInternet = true,
            isValidated = false,
            hasWifi = true,
            hasCellular = false,
            hasEthernet = false,
            hasVpn = false,
            isNotMetered = true
        )
        assertFalse(captivePortal.isOnline)
        assertTrue(captivePortal.hasInternetCapability)
        assertEquals(NetworkTransportKind.WIFI, captivePortal.transportKind)
        assertTrue(captivePortal.detailedSummary().contains("captive/offline"))

        assertEquals("—", formatRelativeAgeShort(null, 10_000L))
        assertEquals("teraz", formatRelativeAgeShort(8_000L, 10_000L))
        assertEquals("25s", formatRelativeAgeShort(10_000L, 35_000L))
        assertEquals("3m", formatRelativeAgeShort(10_000L, 190_000L))
    }

    @Test
    fun `AppViewModel exposes all 5 onSnapshot streams and keeps sibling confirmation isolated`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(application)
        val viewModel = AppViewModel(application)

        val streams = viewModel.realtimeStreamsHealth.value
        assertEquals(5, streams.size)
        assertEquals(
            setOf("packages", "active_users", "gate_user_roles", "atypical_records", "gate"),
            streams.map { it.streamKey }.toSet()
        )

        // Updating GATE 6/8 health must update gateStreamHealth without faking core packages live status
        viewModel.notifyGateRealtimeHealthDetailed(
            isLive = false,
            confirmedCount = 6,
            expectedCount = 8,
            hasPendingWrites = true,
            diagnostic = "Brak potwierdzenia 2 kolekcji"
        )
        val updatedGate = viewModel.gateStreamHealth.value
        assertEquals(6, updatedGate.confirmedSubStreams)
        assertEquals(8, updatedGate.totalSubStreams)
        assertTrue(updatedGate.hasPendingWrites)
        assertFalse(viewModel.isFirestoreServerConfirmed.value)
    }

    @Test
    fun `DetailedNetworkAndSnapshotCard and MultiUserPresenceListCard render streams Dual App and 48dp actions`() {
        val now = System.currentTimeMillis()
        val transport = classifyNetworkCapabilities(
            hasInternet = true,
            isValidated = true,
            hasWifi = true,
            hasCellular = false,
            hasEthernet = false,
            hasVpn = false,
            isNotMetered = true,
            checkedAtMs = now
        )
        val streams = listOf(
            SnapshotStreamHealth("packages", "PACZKI", SnapshotHealthState.SERVER_LIVE, isFromCache = false, itemCount = 42, lastEventAtMs = now, lastServerConfirmedAtMs = now),
            SnapshotStreamHealth("active_users", "OBECNOŚĆ", SnapshotHealthState.CACHE_ONLY, isFromCache = true, lastEventAtMs = now),
            SnapshotStreamHealth("gate", "GATE 7/8", SnapshotHealthState.ERROR, isFromCache = true, confirmedSubStreams = 7, totalSubStreams = 8, errorMessage = "PERMISSION_DENIED")
        )
        val users = listOf(
            ActiveUserPresence(
                id = "u1",
                username = "Piotr",
                lastActive = now,
                installationId = "inst1",
                deviceName = "Pixel 8",
                appVersion = "10.0",
                appPackage = "com.example",
                pendingCount = 0,
                connectionState = "LIVE"
            ),
            ActiveUserPresence(
                id = "u2",
                username = "Marek",
                lastActive = now - 3000,
                installationId = "inst2",
                deviceName = "Xiaomi Klon",
                appVersion = "10.0",
                appPackage = "com.example.dual",
                pendingCount = 2,
                connectionState = "LIVE"
            )
        )

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    androidx.compose.foundation.layout.Column {
                        DetailedNetworkAndSnapshotCard(
                            transportInfo = transport,
                            cloudConnectionStatus = "LIVE",
                            streams = streams,
                            activeDbName = "ai-studio-android-kapiklus-99bcda336f",
                            authDiagnostic = "Google LIVE",
                            pendingPackagesCount = 1,
                            pendingAtypicalCount = 0,
                            pendingGateOpsCount = 2,
                            activeUsersCount = 2,
                            onRefreshSync = {},
                            onOpenMultiUserDialog = {}
                        )
                        GateCollectionsSnapshotBreakdown(
                            sourceStates = mapOf(
                                "gate_deliveries" to SnapshotHealthState.SERVER_LIVE,
                                "gate_units" to SnapshotHealthState.ERROR
                            )
                        )
                        MultiUserPresenceListCard(
                            users = users,
                            isNetworkOnline = true,
                            isCloudLive = true,
                            emptyMessage = "Brak"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("snapshot_health_streams_list").assertIsDisplayed()
        composeRule.onNodeWithTag("network_panel_refresh_button").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        composeRule.onNodeWithTag("network_panel_users_button").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        composeRule.onNodeWithTag("gate_collections_snapshot_breakdown").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("WIFI • 1/3 LIVE").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("DUAL APP").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Diagnostyka: PERMISSION_DENIED").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `SummaryTab shows always-visible network_detail_card with all onSnapshot stream badges on 360dp`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(application)
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    SummaryTab(viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("network_detail_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("snapshot_health_streams_list").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `GateScreen shows gate_network_detail_card on Pulpit and opens diagnostics dialog`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ensureFirebaseInitialized(context)
        context.deleteDatabase("gate_operations.db")

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    GateScreen(
                        activeUser = "Piotr",
                        isAdmin = true,
                        canReceive = true,
                        canDispatch = true,
                        canManage = true,
                        isNetworkOnline = true
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gate_network_detail_card").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("SIEĆ, GATE 8/8 ON-SNAPSHOT").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("snapshot_health_streams_list").assertIsDisplayed()
    }

    @Test
    fun `MultiUserPresenceListCard tags Xiaomi Dual App with identical appPackage and shows recovery buttons on PERMISSION_DENIED`() {
        val now = System.currentTimeMillis()
        val transport = classifyNetworkCapabilities(
            hasInternet = true,
            isValidated = true,
            hasWifi = true,
            hasCellular = false,
            hasEthernet = false,
            hasVpn = false,
            isNotMetered = true,
            checkedAtMs = now
        )
        val diag = "Obecność online: PERMISSION_DENIED: Missing or insufficient permissions."
        assertTrue(
            com.example.ui.components.hasAuthOrPermissionDiagnostic(
                cloudConnectionStatus = "RECONNECTING",
                hasActiveDeviceSession = true,
                diagnostic = diag
            )
        )
        val currentPkg = ApplicationProvider.getApplicationContext<Context>().packageName
        val dualAppUser = ActiveUserPresence(
            id = "u_dual",
            username = "Lobo x",
            lastActive = now,
            installationId = "inst_dual_999",
            deviceName = "Xiaomi 14 (Dual App)",
            appPackage = currentPkg,
            appVersion = "10.0",
            connectionState = "LIVE"
        )

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    androidx.compose.foundation.layout.Column {
                        DetailedNetworkAndSnapshotCard(
                            transportInfo = transport,
                            cloudConnectionStatus = "AUTH_REQUIRED",
                            streams = emptyList(),
                            activeDbName = "ai-studio-android-kapiklus-test",
                            authDiagnostic = "Wymagane logowanie Google",
                            cloudDiagnosticError = diag,
                            onGoogleSignIn = {},
                            onBrowserGoogleSignIn = {}
                        )
                        MultiUserPresenceListCard(
                            users = listOf(dualAppUser),
                            isNetworkOnline = true,
                            isCloudLive = true,
                            emptyMessage = "Brak"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("network_panel_google_button").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        composeRule.onNodeWithTag("network_panel_browser_google_button").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("DUAL APP").fetchSemanticsNodes().isNotEmpty())
    }
}
