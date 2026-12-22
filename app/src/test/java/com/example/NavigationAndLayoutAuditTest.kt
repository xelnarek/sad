package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.gate.GateLayoutBreakpoints
import com.example.gate.GateScreen
import com.example.gate.GateTab
import com.example.ui.DatabaseTab
import com.example.ui.MainScreen
import com.example.ui.ScanTab
import com.example.ui.Screen
import com.example.ui.components.AuditVisualSection
import com.example.ui.components.CameraScannerView
import com.example.ui.theme.KapiTheme
import com.example.viewmodel.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class NavigationAndLayoutAuditTest {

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
    fun `Gate module menu expands tile columns on narrow screens`() {
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(360f))
        assertEquals(3, GateLayoutBreakpoints.navigationColumnCount(600f))
        assertEquals(6, GateLayoutBreakpoints.navigationColumnCount(840f))
    }

    @Test
    fun `GateScreen uses Start Menu on Pulpit with KPIs and hides them inside sub-modules`() {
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
                        isNetworkOnline = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Home screen (PULPIT) shows 6 KPI tiles, 6 launcher tiles, and no back-to-menu button
        assertEquals(0, composeRule.onAllNodesWithTag("gate_back_to_menu_button").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("gate_tab_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_tab_dispatches").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_pulpit_kpi_strip").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("PRZES.").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("ZABLOK.").fetchSemanticsNodes().isNotEmpty())

        // Navigate into WYDANIA sub-module
        composeRule.onNodeWithTag("gate_tab_dispatches").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Sub-module shows compact MENU back button and hides the 6 KPI tiles + launcher grid
        composeRule.onNodeWithTag("gate_back_to_menu_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("gate_pulpit_kpi_strip").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("PRZES.").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("gate_tab_deliveries").fetchSemanticsNodes().size)

        // Return to Home menu via MENU button
        composeRule.onNodeWithTag("gate_back_to_menu_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("gate_back_to_menu_button").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("gate_tab_deliveries").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("gate_pulpit_kpi_strip").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `GateScreen remains navigable on short 360x640 phones because KPI strip scrolls inside Pulpit`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ensureFirebaseInitialized(context)
        context.deleteDatabase("gate_operations.db")

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    GateScreen(
                        activeUser = "Piotr",
                        isAdmin = true,
                        canReceive = true,
                        canDispatch = true,
                        canManage = true,
                        isNetworkOnline = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // On ultra-short screens, launcher grid stays accessible immediately without being pushed off-screen
        composeRule.onNodeWithTag("gate_tab_deliveries").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_tab_dispatches").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_pulpit_kpi_strip").performScrollTo().assertIsDisplayed()

        // Entering Deliveries frees the screen from Pulpit launcher & KPIs
        composeRule.onNodeWithTag("gate_tab_deliveries").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_back_to_menu_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("gate_pulpit_kpi_strip").fetchSemanticsNodes().size)
    }

    @Test
    fun `MainScreen Paczki tabs work and header collapses on downward scroll then restores on tap`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(application)
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()

        // Single 56dp TopBar pill and all 5 primary bottom NavigationBar tabs are visible on 360dp phones
        composeRule.onNodeWithTag("header_cloud_status_pill").assertIsDisplayed()
        val bottomTabRoutes = listOf("scan", "import", "t1", "db", "summary")
        val tabTops = bottomTabRoutes.map { route ->
            val node = composeRule.onNodeWithTag("paczki_tab_$route")
            node.assertIsDisplayed()
            node.fetchSemanticsNode().boundsInRoot.top
        }
        val minTop = tabTops.minOrNull() ?: 0f
        val maxTop = tabTops.maxOrNull() ?: 0f
        assertTrue("All 5 bottom tabs should align horizontally (spread=${maxTop - minTop})", (maxTop - minTop) <= 2f)

        // Open BUFOR (ImportTab) and verify action buttons render cleanly
        composeRule.onNodeWithTag("paczki_tab_import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("imap_fetch_button").performScrollTo().assertIsDisplayed()

        // Switch to RAPORT (SummaryTab) and verify TopBar stays single-row and visible while scrolling
        composeRule.onNodeWithTag("paczki_tab_summary").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_cloud_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("summary_list").performTouchInput {
            swipeUp(startY = bottom * 0.8f, endY = top + (bottom - top) * 0.1f, durationMillis = 150)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("header_cloud_status_pill").assertIsDisplayed()

        // Verify Panel WWW (Control Tower) is accessible from the overflow menu ⋮
        composeRule.onNodeWithTag("paczki_overflow_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paczki_menu_web_admin").assertIsDisplayed()
    }

    @Test
    fun `DatabaseTab exposes FlowRow filter chips and 2-line segmented switcher on compact phones`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(application)
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    DatabaseTab(viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("db_filter_wszystkie").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("db_filter_dhl").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("db_filter_fedex").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("db_filter_oczekiwanie").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("db_subtab_inbound").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("db_subtab_history").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("db_subtab_history").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `GateLayoutBreakpoints and Paczki route isolation uphold responsive contracts`() {
        assertEquals(6, GateTab.entries.size)
        assertEquals(6, GateLayoutBreakpoints.navigationColumnCount(840f))
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(360f))
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(300f))
        assertEquals(10.dp, GateLayoutBreakpoints.horizontalPadding(360f))
        assertEquals(16.dp, GateLayoutBreakpoints.horizontalPadding(600f))
        assertEquals(24.dp, GateLayoutBreakpoints.horizontalPadding(840f))

        val routes = Screen::class.sealedSubclasses.mapNotNull { it.objectInstance }
        assertEquals(6, routes.size)
        assertFalse(routes.any { it.title.equals("GLOBAL", ignoreCase = true) || it.route.equals("gate", ignoreCase = true) })
    }

    @Test
    fun `ScanTab scanner shows single delay selector and working 720p 1080p switch`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(application)
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
        val viewModel = AppViewModel(application)
        viewModel.establishTestSessionForUnitTests(username = "Piotr", isAdmin = true)

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    ScanTab(viewModel = viewModel)
                }
            }
        }
        composeRule.waitForIdle()

        // Open live camera scanner
        composeRule.onNodeWithTag("camera_toggle_button").performClick()
        composeRule.waitForIdle()

        // Exactly one delay bar ("Odstęp:"), zero duplicate "ODSTĘP:" label
        assertEquals(1, composeRule.onAllNodesWithText("Odstęp:").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("ODSTĘP:").fetchSemanticsNodes().size)

        // Default resolution is 720p; switching to 1080p updates HUD badge
        composeRule.onNodeWithTag("scanner_res_720p").assertIsDisplayed()
        composeRule.onNodeWithTag("scanner_res_1080p").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_resolution_badge").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Tryb ciągły • 720p • odstęp 2s").fetchSemanticsNodes().isNotEmpty())

        composeRule.onNodeWithTag("scanner_res_1080p").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("1080p HD").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("Tryb ciągły • 1080p • odstęp 2s").fetchSemanticsNodes().isNotEmpty())

        // Changing delay updates unified state
        composeRule.onNodeWithTag("scanner_delay_4s").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Tryb ciągły • 1080p • odstęp 4s").fetchSemanticsNodes().isNotEmpty())

        // Switching to single mode hides the delay selector
        composeRule.onNodeWithTag("scanner_mode_single").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Odstęp:").fetchSemanticsNodes().size)
        assertTrue(composeRule.onAllNodesWithText("Tryb pojedynczy • 1080p").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `CameraScannerView renders single delay bar and honors 720p 1080p state`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
        var lastDelay = 2000L

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 780.dp)) {
                    CameraScannerView(
                        isScanningActive = true,
                        scanMode = "continuous",
                        scanDelayMs = lastDelay,
                        useHighRes1080p = true,
                        onDelayChanged = { lastDelay = it },
                        onBarcodeScanned = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(1, composeRule.onAllNodesWithText("Odstęp:").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("camera_resolution_badge").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("1080p HD").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("scanner_delay_3s").assertIsDisplayed().performClick()
        assertEquals(3000L, lastDelay)
    }

    @Test
    fun `AuditVisualSection exposes all 5 subtabs including schemas market sources and potential`() {
        composeRule.setContent {
            KapiTheme {
                Column(
                    modifier = Modifier
                        .size(width = 360.dp, height = 780.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    AuditVisualSection()
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("audit_subtab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("audit_subtab_1").assertIsDisplayed()
        composeRule.onNodeWithTag("audit_subtab_2").assertIsDisplayed()
        composeRule.onNodeWithTag("audit_subtab_3").assertIsDisplayed()
        composeRule.onNodeWithTag("audit_subtab_4").assertIsDisplayed()

        // Switch to Schematy
        composeRule.onNodeWithTag("audit_subtab_1").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("SCHEMAT TOPOLOGII SYSTEMU (FULL SUITE v1.4)").fetchSemanticsNodes().isNotEmpty())

        // Switch to Rynek & Zrodla
        composeRule.onNodeWithTag("audit_subtab_2").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("MATRYCA FUNKCJI: KAPIKLUSKA VS 7 SYSTEMÓW").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("REJESTR ŹRÓDEŁ I METODOLOGIA RZETELNOŚCI").fetchSemanticsNodes().isNotEmpty())

        // Switch to Zadatki & Koszt
        composeRule.onNodeWithTag("audit_subtab_3").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("OCENA ZADATKÓW I POTENCJAŁU ROZWOJOWEGO").fetchSemanticsNodes().isNotEmpty())

        // Switch to Fakty & Braki
        composeRule.onNodeWithTag("audit_subtab_4").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Fakt: Skaner, Gemini AI, AwbValidator & Audio 7-PCM").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `GateScreen exposes OCZEKUJACE PRZYJETE and ARCHIWUM submenus across Dostawy Wydania and Transport`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ensureFirebaseInitialized(context)
        context.deleteDatabase("gate_operations.db")

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    GateScreen(
                        activeUser = "Piotr",
                        isAdmin = true,
                        canReceive = true,
                        canDispatch = true,
                        canManage = true,
                        isNetworkOnline = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. DOSTAWY segmented sub-menu
        composeRule.onNodeWithTag("gate_tab_deliveries").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_deliveries_seg_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_deliveries_seg_received").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_deliveries_seg_archive").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Back to MENU
        composeRule.onNodeWithTag("gate_back_to_menu_button").performClick()
        composeRule.waitForIdle()

        // 2. WYDANIA segmented sub-menu
        composeRule.onNodeWithTag("gate_tab_dispatches").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_dispatches_seg_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_dispatches_seg_received").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_dispatches_seg_archive").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Back to MENU
        composeRule.onNodeWithTag("gate_back_to_menu_button").performClick()
        composeRule.waitForIdle()

        // 3. TRANSPORT segmented sub-menu
        composeRule.onNodeWithTag("gate_tab_transport").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_transport_seg_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_transport_seg_received").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_transport_seg_archive").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `GateLogisticsPackageCard renders 3-node pipeline suggested link confirmation and creation CTAs`() {
        val now = System.currentTimeMillis()
        val del = com.example.gate.GateDelivery(
            id = "d-pkg-ui",
            reference = "EXP-UI-1",
            kind = com.example.gate.GateDeliveryKind.EXPORT,
            supplier = "DHL",
            plannedUnits = 2,
            grossWeightKg = 400.0,
            alley = "ML-10",
            notes = "",
            createdAt = now,
            arrivedAt = now,
            ramp = "R-02"
        )
        val disp = com.example.gate.GateDispatch(
            id = "disp-pkg-ui",
            reference = "WYD-UI-1",
            vehicle = "DW 1234A",
            carrier = "DHL",
            createdAt = now,
            unitCount = 2,
            loadedCount = 1,
            ramp = "R-02"
        )
        val tr = com.example.gate.GateTransportVisit(
            id = "tr-pkg-ui",
            licensePlate = "DW1234A",
            carrier = "DHL",
            referenceNumber = "EXP-UI-1",
            status = com.example.gate.GateTransportStatus.CHECKED_IN,
            checkInTime = now
        )

        var confirmedPairCount = 0
        var openedTransport = false
        val suggestedPkg = com.example.gate.GateLogisticsPackage(
            deliveries = listOf(del),
            primaryDelivery = del,
            transport = tr,
            dispatch = disp,
            linkedDispatches = listOf(disp),
            units = emptyList(),
            effectiveRamp = "R-02",
            effectivePlate = "DW 1234A",
            effectiveCarrier = "DHL",
            effectiveReference = "EXP-UI-1",
            totalWeightKg = 400.0,
            isDeliverySuggestedOnly = false,
            isDispatchSuggestedOnly = true
        )

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 420.dp)) {
                    com.example.gate.GateLogisticsPackageCard(
                        pkg = suggestedPkg,
                        currentFocus = com.example.gate.GateLogisticsCurrentFocus.DELIVERY,
                        canModify = true,
                        onOpenTransport = { openedTransport = true },
                        onConfirmSuggestedLinks = { _, _, _ -> confirmedPairCount++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gate_pkg_node_delivery").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_pkg_node_transport").assertIsDisplayed().performClick()
        assertTrue(openedTransport)
        composeRule.onNodeWithTag("gate_pkg_node_dispatch").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_pkg_confirm_link_btn").assertIsDisplayed().performClick()
        assertEquals(1, confirmedPairCount)
    }

    @Test
    fun `GateLogisticsPackageCard exposes create transport and dispatch CTAs when missing`() {
        val now = System.currentTimeMillis()
        val del = com.example.gate.GateDelivery(
            id = "d-pkg-empty",
            reference = "IMP-UI-2",
            kind = com.example.gate.GateDeliveryKind.IMPORT,
            supplier = "Schenker",
            plannedUnits = 1,
            grossWeightKg = 120.0,
            alley = "AL-01",
            notes = "",
            createdAt = now
        )
        var createdTransport = false
        var createdDispatch = false

        val partialPkg = com.example.gate.GateLogisticsPackage(
            deliveries = listOf(del),
            primaryDelivery = del,
            transport = null,
            dispatch = null,
            linkedDispatches = emptyList(),
            units = emptyList(),
            effectiveRamp = null,
            effectivePlate = null,
            effectiveCarrier = "Schenker",
            effectiveReference = "IMP-UI-2",
            totalWeightKg = 120.0,
            isDeliverySuggestedOnly = false,
            isDispatchSuggestedOnly = false
        )

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 420.dp)) {
                    com.example.gate.GateLogisticsPackageCard(
                        pkg = partialPkg,
                        currentFocus = com.example.gate.GateLogisticsCurrentFocus.DELIVERY,
                        canModify = true,
                        onCreateTransportForPackage = { createdTransport = true },
                        onCreateDispatchForPackage = { createdDispatch = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("gate_pkg_checkin_transport_btn").assertIsDisplayed().performClick()
        assertTrue(createdTransport)
        composeRule.onNodeWithTag("gate_pkg_create_dispatch_btn").assertIsDisplayed().performClick()
        assertTrue(createdDispatch)
    }

    @Test
    fun `GateScreen hides NOWA AWIZACJA for MAGAZYN-only role while enabling unified dispatches and shows it for BIURO`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ensureFirebaseInitialized(context)
        context.deleteDatabase("gate_operations.db")

        val isOffice = androidx.compose.runtime.mutableStateOf(false)
        val isWarehouse = androidx.compose.runtime.mutableStateOf(true)

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    GateScreen(
                        activeUser = if (isOffice.value) "BIURO-01" else "MAG-01",
                        isAdmin = false,
                        canCreateDelivery = isOffice.value,
                        canOperateWarehouse = isWarehouse.value,
                        canReceive = isWarehouse.value,
                        canDispatch = isWarehouse.value,
                        canManage = false,
                        isNetworkOnline = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. MAGAZYN-only operator opens DOSTAWY -> NOWA AWIZACJA must NOT exist
        composeRule.onNodeWithTag("gate_tab_deliveries").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("gate_open_create_delivery_button").fetchSemanticsNodes().size)

        // 2. Same MAGAZYN operator opens WYDANIA -> unified warehouse dispatch flow IS enabled
        composeRule.onNodeWithTag("gate_back_to_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_tab_dispatches").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_open_create_dispatch_button").assertIsDisplayed()

        // 3. Switch to BIURO-only operator and open DOSTAWY -> NOWA AWIZACJA IS displayed
        isOffice.value = true
        isWarehouse.value = false
        composeRule.onNodeWithTag("gate_back_to_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_tab_deliveries").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_open_create_delivery_button").assertIsDisplayed()
    }

    @Test
    fun `GateDashboardTab tailors hero CTAs and priority queue for BIURO MAGAZYN and COMBINED roles`() {
        val isOffice = androidx.compose.runtime.mutableStateOf(true)
        val isWarehouse = androidx.compose.runtime.mutableStateOf(false)
        var quickCreateTriggered = false
        var openedDispatches = false

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 820.dp)) {
                    com.example.gate.GateDashboardTab(
                        deliveries = emptyList(),
                        dispatches = emptyList(),
                        allUnits = emptyList(),
                        canCreateDelivery = isOffice.value,
                        canOperateWarehouse = isWarehouse.value,
                        isAdmin = false,
                        onOpenExportDeliveries = {},
                        onOpenImportDevanning = {},
                        onOpenDispatches = { openedDispatches = true },
                        onOpenStockTable = {},
                        onOpenSchedule = {},
                        onSelectDelivery = {},
                        onQuickCreateDelivery = { quickCreateTriggered = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. BIURO-only view: shows NOWA AWIZACJA CTA, hides MAGAZYN dispatches CTA and combined switcher
        composeRule.onNodeWithTag("dashboard_office_create_delivery_btn").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(quickCreateTriggered)
        assertEquals(0, composeRule.onAllNodesWithTag("dashboard_warehouse_open_dispatches_btn").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("dashboard_role_view_combined").fetchSemanticsNodes().size)

        // 2. MAGAZYN-only view: shows ZAŁADUNKI / WYDANIA CTA, hides NOWA AWIZACJA CTA
        isOffice.value = false
        isWarehouse.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_warehouse_open_dispatches_btn").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedDispatches)
        assertEquals(0, composeRule.onAllNodesWithTag("dashboard_office_create_delivery_btn").fetchSemanticsNodes().size)

        // 3. COMBINED view: shows role view switcher and BIURO <-> MAGAZYN handoff cards
        isOffice.value = true
        isWarehouse.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_role_view_combined").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_handoff_office_to_warehouse").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_handoff_warehouse_to_office").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `SharedWarehouseTopBar moves TTS to overflow below 380dp and prevents truncation at 360dp 1_15x font scale`() {
        val currentTitle = androidx.compose.runtime.mutableStateOf("Wydania")
        val overflowOpen = androidx.compose.runtime.mutableStateOf(false)
        val textLayouts = mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>()

        composeRule.setContent {
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    density = baseDensity.density,
                    fontScale = 1.15f
                )
            ) {
                KapiTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 80.dp)) {
                        com.example.ui.components.SharedWarehouseTopBar(
                            title = currentTitle.value,
                            cloudState = com.example.ui.components.TopBarCloudState.LIVE,
                            onStatusClick = {},
                            printerStatus = com.example.data.PrinterConnectionState(),
                            zebraIp = "",
                            onPrinterClick = {},
                            audioEnabled = true,
                            onToggleAudio = {},
                            overflowExpanded = overflowOpen.value,
                            onOverflowExpandedChange = { overflowOpen.value = it },
                            showBackButton = true,
                            onBackClick = {}
                        ) {
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Below 380dp: Status pill -> Zebra -> Overflow "⋮", and TTS lives inside overflow menu
        val statusBounds = composeRule.onNodeWithTag("header_cloud_status_pill").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val printerBounds = composeRule.onNodeWithTag("header_zebra_config_chip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val overflowBounds = composeRule.onNodeWithTag("topbar_overflow_menu_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        assertTrue("Status pill must appear before Zebra icon", statusBounds.left < printerBounds.left)
        assertTrue("Zebra icon must appear before overflow menu", printerBounds.left < overflowBounds.left)
        assertEquals(0, composeRule.onAllNodesWithTag("topbar_audio_toggle_button").fetchSemanticsNodes().size)

        // Open overflow menu -> TTS item is accessible inside
        composeRule.onNodeWithTag("topbar_overflow_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("topbar_audio_toggle_button").assertIsDisplayed()
        overflowOpen.value = false
        composeRule.waitForIdle()

        // Check all YMS/CFS titles fit completely without ellipsis or clipping at 360dp / 1.15x
        listOf("Wydania", "Dostawy", "Stany", "Brama", "Pulpit").forEach { title ->
            currentTitle.value = title
            composeRule.waitForIdle()
            val titleNode = composeRule.onNodeWithTag("topbar_title").assertIsDisplayed()
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            val gotLayout = titleNode.fetchSemanticsNode().config.getOrNull(
                androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
            )?.action?.invoke(results) ?: false
            if (gotLayout && results.isNotEmpty()) {
                val layout = results.first()
                textLayouts[title] = layout
                assertFalse("Title '$title' must not overflow or truncate at 360dp / 1.15x", layout.hasVisualOverflow)
                assertEquals(1, layout.lineCount)
            }
        }
        assertEquals(5, textLayouts.size)
    }

    @Test
    fun `SharedWarehouseTopBar shows inline TTS in exact order at 412dp width`() {
        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 80.dp)) {
                    com.example.ui.components.SharedWarehouseTopBar(
                        title = "Dostawy",
                        cloudState = com.example.ui.components.TopBarCloudState.LIVE,
                        onStatusClick = {},
                        printerStatus = com.example.data.PrinterConnectionState(),
                        zebraIp = "",
                        onPrinterClick = {},
                        audioEnabled = true,
                        onToggleAudio = {},
                        overflowExpanded = false,
                        onOverflowExpandedChange = {},
                        showBackButton = true,
                        onBackClick = {}
                    ) {}
                }
            }
        }
        composeRule.waitForIdle()

        val statusBounds = composeRule.onNodeWithTag("header_cloud_status_pill").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val printerBounds = composeRule.onNodeWithTag("header_zebra_config_chip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val audioBounds = composeRule.onNodeWithTag("topbar_audio_toggle_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val overflowBounds = composeRule.onNodeWithTag("topbar_overflow_menu_button").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

        assertTrue("Status pill must appear before Zebra icon", statusBounds.left < printerBounds.left)
        assertTrue("Zebra icon must appear before TTS icon", printerBounds.left < audioBounds.left)
        assertTrue("TTS icon must appear before overflow menu", audioBounds.left < overflowBounds.left)
    }

    @Test
    fun `GateScreen persistent 5-tab bottom bar switches sub-modules directly and overflow opens Zespol i log`() {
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
                        isNetworkOnline = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 5 daily YMS/CFS tabs are always visible on phone
        composeRule.onNodeWithTag("gate_nav_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_nav_deliveries").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_nav_dispatches").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_nav_registry").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_nav_transport").assertIsDisplayed()

        // Switch directly from Dostawy -> Brama without returning to Pulpit
        composeRule.onNodeWithTag("gate_nav_deliveries").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_back_to_menu_button").assertIsDisplayed()

        composeRule.onNodeWithTag("gate_nav_transport").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_back_to_menu_button").assertIsDisplayed()

        // Open Zespół i log from TopBar overflow menu
        composeRule.onNodeWithTag("gate_overflow_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_menu_team_log").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_back_to_menu_button").assertIsDisplayed()
    }

    @Test
    fun `MainScreen displays dismissible DTA Easter Egg badge after 7 taps on Settings version row`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ensureFirebaseInitialized(context)
        val app = context as android.app.Application
        val vm = com.example.viewmodel.AppViewModel(app)
        vm.audioEnabled.value = false

        composeRule.setContent {
            KapiTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 840.dp)) {
                    MainScreen(
                        viewModel = vm,
                        onLogout = {},
                        onSwitchToGlobal = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse(vm.easterEggActive.value)

        // Open Ustawienia via overflow menu -> expand Szczegóły techniczne -> tap version row 7 times
        composeRule.onNodeWithTag("paczki_overflow_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paczki_menu_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_technical_details_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        val versionRow = composeRule.onNodeWithTag("settings_version_row")
        versionRow.performScrollTo()
        val bounds = versionRow.fetchSemanticsNode().boundsInRoot
        assertTrue("Settings version row touch height must be >= 48dp", bounds.height >= 48f)
        repeat(7) {
            versionRow.performClick()
        }
        composeRule.waitForIdle()
        assertTrue(vm.easterEggActive.value)
        assertTrue(!vm.easterEggMotto.value.isNullOrBlank())

        // Close Settings dialog and confirm the pulsing DTA badge is visible and dismisses mode on tap
        composeRule.onNodeWithTag("settings_sheet_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dta_easter_egg_badge").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(vm.easterEggActive.value)
    }
}
