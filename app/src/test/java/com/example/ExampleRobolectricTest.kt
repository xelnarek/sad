package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.kapikluska.kf5f.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("KapiKluska", appName)
  }

  @Test
  fun `verify AppViewModel instantiation`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    val viewModel = com.example.viewmodel.AppViewModel(application)
    org.junit.Assert.assertNotNull(viewModel)
    org.junit.Assert.assertEquals(8080, viewModel.localWebServerPort)
  }

  @Test
  fun `verify AuditReportPdfGenerator produces valid file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pdfFile = com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(context)
    org.junit.Assert.assertTrue(pdfFile.exists())
    org.junit.Assert.assertTrue("PDF file size should be > 1024 bytes", pdfFile.length() > 1024)
    val signature = pdfFile.inputStream().use { input ->
      ByteArray(4).also { input.read(it) }.decodeToString()
    }
    org.junit.Assert.assertEquals("%PDF", signature)
    val pdfText = String(pdfFile.readBytes(), Charsets.US_ASCII)
    org.junit.Assert.assertTrue(pdfText.contains("\nxref\n0 "))
    org.junit.Assert.assertTrue(pdfText.contains("/Count 1"))
    org.junit.Assert.assertTrue(pdfText.endsWith("%%EOF\n"))
  }

  @Test
  fun `verify admin panel HTML and offline vendor assets are valid`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
    org.junit.Assert.assertTrue(html.contains("<div class=\"flex items-center gap-2 shrink-0\">"))
    org.junit.Assert.assertTrue(html.contains("status === 'ONLINE'"))
    org.junit.Assert.assertTrue(html.contains("/api/bulk_update"))
    org.junit.Assert.assertTrue(html.contains("escapeHtml("))
    org.junit.Assert.assertTrue(html.contains("18 stron"))
    org.junit.Assert.assertFalse(html.contains("15 stron"))

    listOf(
      "vendor/tailwindcss.js",
      "vendor/lucide.min.js",
      "vendor/chart.umd.min.js",
      "vendor/JsBarcode.all.min.js",
      "vendor/fonts/plus_jakarta_sans.ttf",
      "vendor/fonts/jetbrains_mono.ttf"
    ).forEach { assetPath ->
      context.assets.open(assetPath).use { stream ->
        org.junit.Assert.assertTrue("Asset $assetPath should not be empty", stream.available() > 0)
      }
    }
  }

  @Test
  fun `verify LocalWebServer handles UTF8 bulk POST and vendor routes without stalling`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val updates = mutableListOf<Triple<String, String, String>>()
    val added = mutableListOf<String>()
    val testPort = java.net.ServerSocket(0).use { it.localPort }

    val server = com.example.service.LocalWebServer(
      context = context,
      port = testPort,
      packagesJsonProvider = { "[]" },
      logsJsonProvider = { "[]" },
      onUpdateStatus = { id, status, dest -> updates.add(Triple(id, status, dest)) },
      onDeletePackage = {},
      onAddPackage = { awb, _, _, _, _ -> added.add(awb) }
    )
    server.start()
    try {
      // Wait briefly for server socket bind
      var attempts = 0
      while (!server.isRunning && attempts < 20) {
        Thread.sleep(50)
        attempts++
      }
      org.junit.Assert.assertTrue("LocalWebServer should be running", server.isRunning)
      org.junit.Assert.assertTrue("Session token must be generated", server.sessionToken.length >= 32)

      // 1. Unauthenticated protected requests must return 401 Unauthorized
      val unauthBulk = java.net.URL("http://127.0.0.1:$testPort/api/bulk_update").openConnection() as java.net.HttpURLConnection
      unauthBulk.requestMethod = "POST"
      unauthBulk.connectTimeout = 2000
      unauthBulk.readTimeout = 2000
      unauthBulk.doOutput = true
      unauthBulk.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      unauthBulk.outputStream.use { it.write("""{"ids":["1"],"status":"ZOSTAJE"}""".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(401, unauthBulk.responseCode)
      unauthBulk.disconnect()

      // 2. Foreign Origin header must be rejected with 403 Forbidden (no CORS wildcard)
      java.net.Socket("127.0.0.1", testPort).use { sock ->
        sock.soTimeout = 2000
        val req = "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:$testPort\r\nOrigin: https://evil.example.com\r\nConnection: close\r\n\r\n"
        sock.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
        sock.getOutputStream().flush()
        val statusLine = sock.getInputStream().bufferedReader().readLine().orEmpty()
        org.junit.Assert.assertTrue("Expected 403 Forbidden, got: $statusLine", statusLine.contains("403"))
      }

      // 3. Test UTF-8 POST /api/bulk_update with Bearer token (Polish diacritics ensure byte-length != char-length)
      val updateConn = java.net.URL("http://127.0.0.1:$testPort/api/bulk_update").openConnection() as java.net.HttpURLConnection
      updateConn.requestMethod = "POST"
      updateConn.connectTimeout = 2000
      updateConn.readTimeout = 2000
      updateConn.doOutput = true
      updateConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      updateConn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      val payload = """{"ids":["1234567890"],"status":"ZOSTAJE","dest":"ŻÓŁĆ-PATON"}""".toByteArray(Charsets.UTF_8)
      updateConn.outputStream.use { it.write(payload) }
      org.junit.Assert.assertEquals(200, updateConn.responseCode)
      updateConn.disconnect()

      org.junit.Assert.assertEquals(1, updates.size)
      org.junit.Assert.assertEquals("ŻÓŁĆ-PATON", updates.first().third)

      // 4. Non-admin DELETE via /api/delete must return 403 Forbidden
      val nonAdminDelete = java.net.URL("http://127.0.0.1:$testPort/api/delete").openConnection() as java.net.HttpURLConnection
      nonAdminDelete.requestMethod = "POST"
      nonAdminDelete.connectTimeout = 2000
      nonAdminDelete.readTimeout = 2000
      nonAdminDelete.doOutput = true
      nonAdminDelete.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      nonAdminDelete.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      nonAdminDelete.outputStream.use { it.write("""{"id":"1234567890"}""".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(403, nonAdminDelete.responseCode)
      nonAdminDelete.disconnect()

      // 5. Test /vendor asset serving
      val vendorConn = java.net.URL("http://127.0.0.1:$testPort/vendor/lucide.min.js").openConnection() as java.net.HttpURLConnection
      vendorConn.connectTimeout = 2000
      vendorConn.readTimeout = 2000
      org.junit.Assert.assertEquals(200, vendorConn.responseCode)
      org.junit.Assert.assertTrue(vendorConn.contentType.contains("application/javascript"))
      vendorConn.disconnect()

      // 6. Test /audyt.pdf endpoint downloads a valid PDF audit
      val auditConn = java.net.URL("http://127.0.0.1:$testPort/audyt.pdf").openConnection() as java.net.HttpURLConnection
      auditConn.connectTimeout = 4000
      auditConn.readTimeout = 4000
      auditConn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      org.junit.Assert.assertEquals(200, auditConn.responseCode)
      org.junit.Assert.assertTrue(auditConn.contentType.startsWith("application/pdf"))
      org.junit.Assert.assertTrue(auditConn.getHeaderField("Content-Disposition").contains("attachment"))
      val auditBytes = auditConn.inputStream.use { it.readBytes() }
      org.junit.Assert.assertTrue("Audit response must be non-empty", auditBytes.size > 500)
      org.junit.Assert.assertEquals("%PDF", auditBytes.copyOfRange(0, 4).decodeToString())
      auditConn.disconnect()
    } finally {
      server.stop()
    }
  }

  @Test
  fun `verify AwbValidator detects DHL and FedEx across supported AWB lengths`() {
    val dhl10 = "1234567890"
    val fedex12 = "123456789012"
    val fedex15 = "123456789012345"
    val fedex20 = "12345678901234567890"
    val fedex22 = "1234567890123456789012"

    org.junit.Assert.assertTrue(com.example.data.AwbValidator.isDhl(dhl10))
    org.junit.Assert.assertFalse(com.example.data.AwbValidator.isFedEx(dhl10))

    listOf(fedex12, fedex15, fedex20, fedex22).forEach { awb ->
      org.junit.Assert.assertTrue("Expected FedEx match for $awb", com.example.data.AwbValidator.isFedEx(awb))
      org.junit.Assert.assertFalse("Expected non-DHL match for $awb", com.example.data.AwbValidator.isDhl(awb))
    }
  }

  @Test
  fun `verify AppViewModel processing and diagnostic flags`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    val viewModel = com.example.viewmodel.AppViewModel(application)

    org.junit.Assert.assertFalse(viewModel.isScanProcessing.value)
    org.junit.Assert.assertFalse(viewModel.isReportProcessing.value)
    org.junit.Assert.assertFalse(viewModel.isGeneratingAuditPdf.value)
    org.junit.Assert.assertFalse(viewModel.isSendingReportEmail.value)

    viewModel.runSystemTests()
    val runningResults = viewModel.testResults.value
    org.junit.Assert.assertEquals(6, runningResults.size)
    org.junit.Assert.assertTrue(runningResults.all { it.status == "RUNNING" })
  }

  @Test
  fun `verify LocalWebServer recovers onto fallback port when primary port is occupied`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    java.net.ServerSocket(0).use { blocker ->
      val occupiedPort = blocker.localPort
      var reportedRunning = false
      var reportedPort = -1
      val server = com.example.service.LocalWebServer(
        context = context,
        port = occupiedPort,
        packagesJsonProvider = { "[]" },
        logsJsonProvider = { "[]" },
        onStateChanged = { running, boundPort ->
          reportedRunning = running
          reportedPort = boundPort
        }
      )
      server.start()
      try {
        var attempts = 0
        while (!server.isRunning && attempts < 30) {
          Thread.sleep(50)
          attempts++
        }
        org.junit.Assert.assertTrue("LocalWebServer should bind to a fallback port", server.isRunning)
        org.junit.Assert.assertTrue(reportedRunning)
        org.junit.Assert.assertTrue("Fallback port should differ from occupied port", server.activePort != occupiedPort)
        org.junit.Assert.assertEquals(server.activePort, reportedPort)

        val statusConn = java.net.URL("http://127.0.0.1:${server.activePort}/api/status").openConnection() as java.net.HttpURLConnection
        statusConn.connectTimeout = 2000
        statusConn.readTimeout = 2000
        org.junit.Assert.assertEquals(200, statusConn.responseCode)
        statusConn.disconnect()
      } finally {
        server.stop()
      }
    }
  }

  @Test
  fun `verify LocalWebServer Gate CFS and T1 Customs routes`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val testPort = java.net.ServerSocket(0).use { it.localPort }
    var receivedGateAction = ""
    var receivedT1Action = ""

    val server = com.example.service.LocalWebServer(
      context = context,
      port = testPort,
      packagesJsonProvider = { "[]" },
      logsJsonProvider = { "[]" },
      gateStateJsonProvider = { "{\"stats\":{\"openDeliveries\":3,\"stagingUnits\":12}}" },
      gatePhotoBytesProvider = { photoId -> if (photoId == "sample") byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) else null },
      gateCsvProvider = { "TYP,REFERENCJA,PRZEWOZNIK\nDELIVERY,DEL-1,TransPol" },
      onGateAction = { action, payload ->
        receivedGateAction = action
        200 to "{\"ok\":true,\"action\":\"" + action + "\"}"
      },
      t1StateJsonProvider = { "{\"syncState\":\"OK\",\"records\":[]}" },
      onT1Action = { action, payload ->
        receivedT1Action = action
        200 to "{\"ok\":true,\"action\":\"" + action + "\"}"
      }
    )
    server.start()
    try {
      var attempts = 0
      while (!server.isRunning && attempts < 20) {
        Thread.sleep(50)
        attempts++
      }
      org.junit.Assert.assertTrue("LocalWebServer should be running", server.isRunning)

      val statusConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/status").openConnection() as java.net.HttpURLConnection
      statusConn.connectTimeout = 2000
      statusConn.readTimeout = 2000
      val statusBody = statusConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(statusBody.contains("gateSupported"))
      org.junit.Assert.assertTrue(statusBody.contains("t1Supported"))
      org.junit.Assert.assertTrue(statusBody.contains("authRequired"))
      statusConn.disconnect()

      // Unauthenticated GET /api/gate/state must fail with 401
      val unauthGateConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/state").openConnection() as java.net.HttpURLConnection
      org.junit.Assert.assertEquals(401, unauthGateConn.responseCode)
      unauthGateConn.disconnect()

      val gateConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/state").openConnection() as java.net.HttpURLConnection
      gateConn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      val gateBody = gateConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(gateBody.contains("openDeliveries"))
      gateConn.disconnect()

      val csvConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/export.csv?token=${server.sessionToken}").openConnection() as java.net.HttpURLConnection
      val csvBody = csvConn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(csvBody.contains("TYP,REFERENCJA"))
      csvConn.disconnect()

      val photoConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/photo?id=sample&token=${server.sessionToken}").openConnection() as java.net.HttpURLConnection
      org.junit.Assert.assertEquals(200, photoConn.responseCode)
      org.junit.Assert.assertEquals("image/jpeg", photoConn.contentType)
      photoConn.disconnect()

      val gateActionConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/gate/action").openConnection() as java.net.HttpURLConnection
      gateActionConn.requestMethod = "POST"
      gateActionConn.doOutput = true
      gateActionConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      gateActionConn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      gateActionConn.outputStream.use { it.write("{\"action\":\"update_delivery_dossier\",\"deliveryId\":\"del-1\"}".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(200, gateActionConn.responseCode)
      gateActionConn.disconnect()
      org.junit.Assert.assertEquals("update_delivery_dossier", receivedGateAction)

      val t1Conn = java.net.URL("http://127.0.0.1:" + testPort + "/api/t1").openConnection() as java.net.HttpURLConnection
      t1Conn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      val t1Body = t1Conn.inputStream.bufferedReader().use { it.readText() }
      org.junit.Assert.assertTrue(t1Body.contains("syncState"))
      t1Conn.disconnect()

      val t1ActionConn = java.net.URL("http://127.0.0.1:" + testPort + "/api/t1/action").openConnection() as java.net.HttpURLConnection
      t1ActionConn.requestMethod = "POST"
      t1ActionConn.doOutput = true
      t1ActionConn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
      t1ActionConn.setRequestProperty("Authorization", "Bearer ${server.sessionToken}")
      t1ActionConn.outputStream.use { it.write("{\"action\":\"t1_add\",\"documentNumber\":\"26PL301010\"}".toByteArray(Charsets.UTF_8)) }
      org.junit.Assert.assertEquals(200, t1ActionConn.responseCode)
      t1ActionConn.disconnect()
      org.junit.Assert.assertEquals("t1_add", receivedT1Action)
    } finally {
      server.stop()
    }
  }

  @Test
  fun `verify GateWebFacade enforces admin authorization for T1 package deletion`() {
    val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    val t1Vm = com.example.viewmodel.AtypicalViewModel(application)
    val denied = com.example.gate.GateWebFacade.executeT1Action(
      t1ViewModel = t1Vm,
      action = "t1_delete_package",
      payload = org.json.JSONObject().put("recordId", "non-existent"),
      defaultOperator = "Operator",
      isAdmin = false,
      onAfterMutation = { _, _ -> }
    )
    org.junit.Assert.assertFalse(denied.ok)
    org.junit.Assert.assertEquals(403, denied.httpStatus)
  }

  @Test
  fun `verify Gate CFS and T1 elements in Web Admin panels`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val adminHtml = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
    org.junit.Assert.assertTrue("admin_panel.html must have Gate tab", adminHtml.contains("data-tab=\"view-gate\""))
    org.junit.Assert.assertTrue("admin_panel.html must have T1 tab", adminHtml.contains("data-tab=\"view-t1\""))
    org.junit.Assert.assertTrue("admin_panel.html must have tab-view-gate", adminHtml.contains("id=\"tab-view-gate\""))
    org.junit.Assert.assertTrue("admin_panel.html must have tab-view-t1", adminHtml.contains("id=\"tab-view-t1\""))
    org.junit.Assert.assertTrue("admin_panel.html must have delivery modal", adminHtml.contains("gate-delivery-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must have dispatch create modal", adminHtml.contains("gate-dispatch-create-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must have unit modal", adminHtml.contains("gate-unit-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must have transport modal", adminHtml.contains("gate-transport-modal"))
    org.junit.Assert.assertTrue("admin_panel.html must submit checkin_transport", adminHtml.contains("checkin_transport"))
    org.junit.Assert.assertFalse("admin_panel.html must not contain gate-driver-modal", adminHtml.contains("gate-driver-modal"))
    org.junit.Assert.assertFalse("admin_panel.html must not contain Kierowca labels", adminHtml.contains("Kierowca"))
    org.junit.Assert.assertTrue("admin_panel.html must forward LAN Bearer auth headers", adminHtml.contains("getLanAuthHeaders"))

    val standalonePath = java.io.File("KapiKluska_Web_Admin_Standalone.html").let {
      if (it.exists()) it else java.io.File("app/KapiKluska_Web_Admin_Standalone.html")
    }
    if (standalonePath.exists()) {
      val standaloneHtml = standalonePath.readText()
      org.junit.Assert.assertTrue("Standalone must have Gate tab", standaloneHtml.contains("data-tab=\"view-gate\""))
      org.junit.Assert.assertTrue("Standalone must have T1 tab", standaloneHtml.contains("data-tab=\"view-t1\""))
      org.junit.Assert.assertTrue("Standalone must have LAN button", standaloneHtml.contains("lan-config-btn"))
      org.junit.Assert.assertTrue("Standalone must have Serwer LAN", standaloneHtml.contains("Serwer LAN (Live)"))
      org.junit.Assert.assertTrue("Standalone must have transport modal", standaloneHtml.contains("gate-transport-modal"))
      org.junit.Assert.assertTrue("Standalone must submit checkin_transport", standaloneHtml.contains("checkin_transport"))
      org.junit.Assert.assertFalse("Standalone must not contain gate-driver-modal", standaloneHtml.contains("gate-driver-modal"))
      org.junit.Assert.assertFalse("Standalone must not contain Kierowca labels", standaloneHtml.contains("Kierowca"))
      org.junit.Assert.assertTrue(
        "Standalone must target canonical Android Firestore DB",
        standaloneHtml.contains("ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8")
      )
      org.junit.Assert.assertTrue("Standalone must use GoogleAuthProvider", standaloneHtml.contains("GoogleAuthProvider"))
      org.junit.Assert.assertTrue("Standalone must render active-devices-badge", standaloneHtml.contains("active-devices-badge"))
      org.junit.Assert.assertFalse("Standalone must not target legacy default DB", standaloneHtml.contains("kapi-kluska/(default)"))
      org.junit.Assert.assertFalse("Standalone must not invent demo AWB records", standaloneHtml.contains("id: \"JJD0000302910192801\""))
    }
  }

  @Test
  fun `verify GateWebFacade checkin_transport and transport ramp flow expose transports JSON`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.deleteDatabase("gate_operations.db")
    if (!com.example.FirebaseAppBootstrap.initialize(context) && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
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
    val store = com.example.gate.GateStore(context)
    val syncRepo = com.example.gate.GateCloudSyncRepository(context)
    val mutations = mutableListOf<String>()
    val facade = com.example.gate.GateWebFacade(
      context = context,
      store = store,
      syncRepository = syncRepo,
      operatorNameProvider = { "Piotr" },
      isAdminProvider = { true },
      onAfterGateMutation = { action, _ -> mutations += action }
    )
    try {
      val checkin = facade.executeGateAction(
        action = "checkin_transport",
        payload = org.json.JSONObject()
          .put("licensePlate", "WE 7712A")
          .put("carrier", "DHL Freight")
          .put("referenceNumber", "AWZ-889")
      )
      org.junit.Assert.assertTrue(checkin.ok)
      val trId = checkin.dataJson!!.getString("id")
      val rampRes = facade.executeGateAction(
        action = "assign_transport_ramp",
        payload = org.json.JSONObject().put("transportId", trId).put("ramp", "R-04")
      )
      org.junit.Assert.assertTrue(rampRes.ok)

      val state = org.json.JSONObject(facade.buildGateStateJson())
      org.junit.Assert.assertEquals(1, state.getJSONObject("stats").getInt("activeTransports"))
      val transports = state.getJSONArray("transports")
      org.junit.Assert.assertEquals(1, transports.length())
      val item = transports.getJSONObject(0)
      org.junit.Assert.assertEquals("WE 7712A", item.getString("licensePlate"))
      org.junit.Assert.assertEquals("DHL Freight", item.getString("carrier"))
      org.junit.Assert.assertEquals("AWZ-889", item.getString("referenceNumber"))
      org.junit.Assert.assertEquals("AT_RAMP", item.getString("status"))
      org.junit.Assert.assertTrue(mutations.contains("GATE_TRANSPORT_CHECKIN"))
    } finally {
      store.close()
      context.deleteDatabase("gate_operations.db")
    }
  }
}
