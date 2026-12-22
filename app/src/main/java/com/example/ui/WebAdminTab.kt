package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.ShimmerSkeletonCard
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wifi

class WebAppBridge(
    private val viewModel: AppViewModel,
    context: Context,
    private val webViewProvider: () -> WebView?
) {
    private val contextRef = WeakReference(context)
    private val context: Context?
        get() = contextRef.get()
    @JavascriptInterface
    fun getPackagesJson(): String = viewModel.getPackagesJson()

    @JavascriptInterface
    fun getAuditLogsJson(): String = viewModel.getAuditLogsJson()

    @JavascriptInterface
    fun getOperatorName(): String {
        return viewModel.activeUser.value
    }

    @JavascriptInterface
    fun updatePackageStatus(id: String, newStatus: String, newDest: String) {
        viewModel.updatePackageStatusAndDest(id, newStatus, newDest)
    }

    @JavascriptInterface
    fun deletePackage(id: String) {
        viewModel.deletePackage(id)
    }

    @JavascriptInterface
    fun addManualPackage(awb: String, colli: Int, weight: Double, dest: String, status: String) {
        viewModel.addManualPackage(awb, colli, weight, dest, status)
    }

    @JavascriptInterface
    fun bulkUpdatePackages(idsJson: String, newStatus: String, newDest: String) {
        try {
            val array = JSONArray(idsJson)
            for (i in 0 until array.length()) {
                val id = array.getString(i)
                viewModel.updatePackageStatusAndDest(id, newStatus, newDest)
            }
            viewModel.speak("Zaktualizowano ${array.length()} przesyłek")
        } catch (e: Exception) {
            // ignore
        }
    }

    @JavascriptInterface
    fun bulkDeletePackages(idsJson: String) {
        try {
            val array = JSONArray(idsJson)
            for (i in 0 until array.length()) {
                val id = array.getString(i)
                viewModel.deletePackage(id)
            }
            viewModel.speak("Usunięto ${array.length()} przesyłek")
        } catch (e: Exception) {
            // ignore
        }
    }

    @JavascriptInterface
    fun logAuditAction(action: String, operator: String, details: String) {
        viewModel.addAuditLog(action, details, "Wykonane z Control Tower Web przez $operator")
    }

    @JavascriptInterface
    fun speakTTS(text: String) {
        viewModel.speak(text)
    }

    @JavascriptInterface
    fun showToast(msg: String) {
        Handler(Looper.getMainLooper()).post {
            val ctx = context ?: return@post
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }

    @JavascriptInterface
    fun openAuditPdf() {
        Handler(Looper.getMainLooper()).post {
            val ctx = context ?: return@post
            viewModel.generateAndOpenAuditPdf(ctx)
        }
    }

    @JavascriptInterface
    fun triggerNativePrint(docTitle: String) {
        Handler(Looper.getMainLooper()).post {
            val ctx = context ?: return@post
            try {
                val printManager = ctx.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                val webView = webViewProvider()
                if (printManager != null && webView != null) {
                    val printAdapter = webView.createPrintDocumentAdapter(docTitle.ifBlank { "KapiKluska_WMS_Dokument" })
                    val printAttributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setResolution(PrintAttributes.Resolution("res1", "default", 300, 300))
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                    printManager.print(docTitle.ifBlank { "KapiKluska_WMS_Dokument" }, printAdapter, printAttributes)
                } else {
                    Toast.makeText(ctx, "Drukarka systemowa nie jest dostępna", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(ctx, "Błąd wydruku: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun exportCsv(csvContent: String, filename: String) {
        Handler(Looper.getMainLooper()).post {
            val ctx = context ?: return@post
            try {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, filename)
                    putExtra(Intent.EXTRA_TEXT, csvContent)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(sendIntent, "Eksportuj plik CSV").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(chooser)
            } catch (e: Exception) {
                Toast.makeText(ctx, "Błąd udostępniania CSV: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun exportJson(jsonContent: String, filename: String) {
        Handler(Looper.getMainLooper()).post {
            val ctx = context ?: return@post
            try {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_SUBJECT, filename)
                    putExtra(Intent.EXTRA_TEXT, jsonContent)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(sendIntent, "Eksportuj kopię JSON").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(chooser)
            } catch (e: Exception) {
                Toast.makeText(ctx, "Błąd udostępniania JSON: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun isNativeBridge(): Boolean = true

    @JavascriptInterface
    fun getGateStateJson(): String = viewModel.getGateStateJson()

    @JavascriptInterface
    fun getGatePhotoDataUrl(photoId: String): String = viewModel.getGatePhotoDataUrl(photoId)

    @JavascriptInterface
    fun getGateCsv(): String = viewModel.getGateCsv()

    @JavascriptInterface
    fun performGateAction(action: String, payloadJson: String): String {
        val (_, json) = viewModel.executeGateActionJson(action, payloadJson)
        return json
    }

    @JavascriptInterface
    fun getT1StateJson(): String = viewModel.getT1StateJson()

    @JavascriptInterface
    fun performT1Action(action: String, payloadJson: String): String {
        val (_, json) = viewModel.executeT1ActionJson(action, payloadJson)
        return json
    }

    @JavascriptInterface
    fun exportGateCsv() {
        val csv = viewModel.getGateCsv()
        exportCsv(csv, "Gate_CFS_${System.currentTimeMillis()}.csv")
    }

    @JavascriptInterface
    fun getLocalServerToken(): String = viewModel.getLocalServerToken().orEmpty()
}

fun getDeviceLocalIp(): String {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val networkInterface = interfaces.nextElement()
            val addresses = networkInterface.inetAddresses
            while (addresses.hasMoreElements()) {
                val address = addresses.nextElement()
                if (!address.isLoopbackAddress && address is Inet4Address) {
                    val ip = address.hostAddress ?: ""
                    if (ip.isNotBlank() && !ip.startsWith("127.")) {
                        return ip
                    }
                }
            }
        }
    } catch (e: Exception) {
        // ignore
    }
    return "Brak połączenia Wi-Fi"
}

fun shareAdminPanelHtmlFile(context: Context) {
    try {
        val assetContent = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
        val exportFile = File(context.cacheDir, "KapiKluska_ControlTower_Web.html")
        exportFile.writeText(assetContent)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            exportFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "KapiKluska Web Admin Panel Standalone")
            putExtra(Intent.EXTRA_TEXT, "Samodzielny plik panelu dyspozytorskiego WMS KapiKluska. Otwórz w przeglądarce Chrome/Edge na komputerze.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Udostępnij plik panelu dyspozytora"))
    } catch (e: Exception) {
        Toast.makeText(context, "Błąd udostępniania pliku HTML: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAdminTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showLanDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }
    val activeWebPort by viewModel.activeWebServerPort.collectAsStateWithLifecycle()
    val currentUrl = "file:///android_asset/admin_panel.html"

    val webView = remember(context) {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                // Local bundled admin assets remain available; provider access and
                // file-origin cross-origin access are disabled for the privileged JS bridge.
                allowFileAccess = true
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = true
                displayZoomControls = false
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            setBackgroundColor(android.graphics.Color.parseColor("#1B2028"))
            addJavascriptInterface(WebAppBridge(viewModel, context) { webViewInstance }, "AndroidBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    isLoading = newProgress < 100
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    android.util.Log.d("WebAdminJS", "${consoleMessage?.message()} [line: ${consoleMessage?.lineNumber()}]")
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean {
                    val targetUrl = request?.url?.toString() ?: return false
                    if (targetUrl.endsWith("/audyt.pdf") || targetUrl.endsWith("/audit.pdf")) {
                        viewModel.generateAndOpenAuditPdf(context)
                        return true
                    }
                    // The WebView bridge is trusted only for bundled app assets.
                    return !targetUrl.startsWith("file:///android_asset/")
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    view?.evaluateJavascript(
                        "if (window.onNativeDataUpdate) { window.onNativeDataUpdate(); }",
                        null
                    )
                }
            }
            loadUrl(currentUrl)
        }
    }

    DisposableEffect(webView) {
        webViewInstance = webView
        onDispose {
            webViewInstance = null
            runCatching {
                webView.stopLoading()
                webView.removeJavascriptInterface("AndroidBridge")
                webView.webChromeClient = null
                webView.loadUrl("about:blank")
                webView.clearHistory()
                webView.removeAllViews()
                webView.destroy()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        AnimatedVisibility(visible = !isFullscreen) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(SurfaceDarkElevated, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(MicroStatusLive, CircleShape)
                                )
                                Text(
                                    text = "CONTROL TOWER",
                                    color = TextPrimary,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }

                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = ChromePlatinum,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showExportDialog = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Download, "Eksport danych", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }

                        IconButton(
                            onClick = { showLanDialog = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Wifi, "Sieć LAN", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }

                        IconButton(
                            onClick = { viewModel.generateAndOpenAuditPdf(context) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Info, "Audyt PDF", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }

                        IconButton(
                            onClick = { isFullscreen = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Fullscreen, "Pełny ekran", tint = TextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Surface(
                    onClick = { isFullscreen = false },
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceGlass,
                    border = BorderStroke(1.dp, BorderLight)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.FullscreenExit,
                            contentDescription = "Wyjdź z pełnego ekranu",
                            tint = ChromePlatinum,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "ZAMKNIJ PEŁNY EKRAN",
                            fontSize = 10.sp,
                            color = ChromePlatinum,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                    webView
                },
                update = { view ->
                    webViewInstance = view
                }
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = isLoading,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CanvasBackdropBrush)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProcessingHUDIndicator(
                        text = "ŁADOWANIE PANELU CONTROL TOWER...",
                        detail = "Inicjalizacja wykresów operacyjnych, WebBridge i cache offline",
                        accentColor = ChromePlatinum
                    )
                    ShimmerSkeletonCard(height = 96.dp)
                    ShimmerSkeletonCard(height = 140.dp)
                    ShimmerSkeletonCard(height = 110.dp)
                }
            }
        }
    }

    if (showLanDialog) {
        val deviceIp = remember { getDeviceLocalIp() }
        Dialog(onDismissRequest = { showLanDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        accentColor = ChromeSilver,
                        highlighted = true
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Wifi, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                            Text(
                                "CENTRUM ŁĄCZNOŚCI WMS",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showLanDialog = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Zamknij", tint = TextSecondary)
                        }
                    }

                    HorizontalDivider(color = BorderDark)

                    Text(
                        "Dostęp do Control Tower z komputerów w sieci magazynowej:",
                        fontSize = 11.5.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("LOKALNY ADRES IP SKANERA", fontSize = 9.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    deviceIp,
                                    fontSize = 14.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(deviceIp))
                                        Toast.makeText(context, "Skopiowano adres IP: $deviceIp", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("KOPIUJ IP", fontSize = 10.sp, color = ChromePlatinum, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    val lanBaseUrl = if (deviceIp != "Brak połączenia Wi-Fi") "http://$deviceIp:$activeWebPort/" else "http://localhost:$activeWebPort/"
                    val serverToken = viewModel.getLocalServerToken().orEmpty()
                    val lanHttpUrl = if (serverToken.isNotBlank()) "${lanBaseUrl}?token=$serverToken" else lanBaseUrl
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderSpecular, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("SERWER HTTP (LAN)", fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .background(SurfaceVariantDark, RoundedCornerShape(5.dp))
                                        .border(1.dp, BorderLight, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("PORT $activeWebPort • TOKEN", color = ChromePlatinum, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                lanBaseUrl,
                                fontSize = 12.5.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            if (serverToken.isNotBlank()) {
                                Text(
                                    "Token parowania LAN: ${serverToken.take(12)}… (dołączony automatycznie w kopiowanym linku)",
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = ChromeSilver
                                )
                            }
                            Text(
                                "Otwórz skopiowany link z tokenem w przeglądarce Chrome/Edge na komputerze w tej samej sieci Wi-Fi.",
                                fontSize = 10.5.sp,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(lanHttpUrl))
                                        Toast.makeText(context, "Skopiowano autoryzowany adres LAN z tokenem", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                    border = BorderStroke(1.dp, BorderLight),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("KOPIUJ LINK", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }

                                Button(
                                    onClick = {
                                        try {
                                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(lanHttpUrl)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(browserIntent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Błąd otwierania przeglądarki", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.OpenInBrowser, null, tint = ButtonPrimaryText, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("OTWÓRZ", color = ButtonPrimaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("SAMODZIELNY PLIK HTML PANELU", fontSize = 10.sp, color = ChromePlatinum, fontWeight = FontWeight.Bold)
                            Text(
                                "Wyślij gotowy plik HTML na swój e-mail lub komputer. Otworzysz go natychmiast w Chrome/Edge bez potrzeby połączenia z serwerem!",
                                fontSize = 10.5.sp,
                                color = TextSecondary,
                                lineHeight = 14.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.sendAdminPanelHtmlViaEmail(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.Email, null, tint = ButtonPrimaryText, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WYŚLIJ NA E-MAIL", color = ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                                }

                                Button(
                                    onClick = {
                                        shareAdminPanelHtmlFile(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                    border = BorderStroke(1.dp, BorderLight),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, null, tint = ChromePlatinum, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("UDOSTĘPNIJ", color = ChromePlatinum, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderLight, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("AUDYT: BASELINE vs OBECNA WERSJA (18 STRON PDF)", fontSize = 10.sp, color = ChromePlatinum, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .background(SurfaceVariantDark, RoundedCornerShape(4.dp))
                                        .border(1.dp, BorderLight, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("v1.4 • 12.2026", color = ChromeSilver, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                "Audyt porównuje baseline ed32174 z SHA 9cdea5a (17 commitów, 39 plików). CI run 50435194671 przeszedł testy JVM, Android Lint, build debug APK, reguły Firestore/Storage i publikację Pages. GATE oraz identyfikatory aplikacji przeszły walidację. Publiczny APK wstrzymany do czasu oryginalnego certyfikatu; OpenAI key nie trafia do BuildConfig. GitHub zgłasza otwarty alert google_api_key; ograniczenia klucza nie zostały potwierdzone. Nadal brak testów sprzętowych i niezależnego pentestu.",
                                fontSize = 10.5.sp,
                                color = TextSecondary,
                                lineHeight = 14.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.generateAndOpenAuditPdf(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                    modifier = Modifier.weight(1.1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, null, tint = ButtonPrimaryText, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("POBIERZ PDF", color = ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1)
                                }

                                val pdfLanUrl = if (serverToken.isNotBlank()) "${lanBaseUrl}audyt.pdf?token=$serverToken" else "${lanBaseUrl}audyt.pdf"
                                Button(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(pdfLanUrl))
                                        Toast.makeText(context, "Skopiowano autoryzowany link do PDF", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                    border = BorderStroke(1.dp, BorderSpecular),
                                    modifier = Modifier.weight(1.1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("LINK LAN", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1)
                                }

                                Button(
                                    onClick = { viewModel.sendAuditPdfViaEmail(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, BorderSpecular),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Outlined.Email, null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("E-MAIL", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showLanDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderDark)
                    ) {
                        Text("ZAMKNIJ", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        Dialog(onDismissRequest = { showExportDialog = false }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        accentColor = BorderLight,
                        highlighted = true
                    )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                            Text(
                                "EKSPORT DANYCH WMS",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showExportDialog = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = "Zamknij", tint = TextSecondary)
                        }
                    }

                    HorizontalDivider(color = BorderDark)

                    Text(
                        "Wybierz format eksportu bieżącego stanu magazynu:",
                        fontSize = 11.5.sp,
                        color = TextSecondary
                    )

                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.exportCsvFromNative) { window.exportCsvFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("EKSPORTUJ ARKUSZ CSV (EXCEL)", color = ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.exportJsonFromNative) { window.exportJsonFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                        border = BorderStroke(1.dp, BorderSpecular),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("EKSPORTUJ KOPIĘ JSON (BACKUP)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            showExportDialog = false
                            webViewInstance?.evaluateJavascript(
                                "if (window.openProtocolModalFromNative) { window.openProtocolModalFromNative(); }",
                                null
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("OTWÓRZ PROTOKÓŁ ZDAWCZY A4", color = ChromePlatinum, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
