package com.example.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.ShimmerSkeletonCard
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.shimmerLoading
import com.example.data.StagedItem
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.util.FileImportHelper
import com.example.viewmodel.AppViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import java.io.File
import androidx.core.content.FileProvider

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    val openAiKey by viewModel.openAiKey.collectAsStateWithLifecycle()
    val allowOpenAiVision by viewModel.allowOpenAiVisionFallback.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    var isAnalyzing by remember { mutableStateOf(false) }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var lastAnalyzedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    data class RecentScanPreview(val thumbnail: Bitmap, val sourceUri: Uri?)
    fun buildPreviewThumbnail(source: Bitmap, maxEdge: Int = 560): Bitmap {
        val w = source.width
        val h = source.height
        val longest = maxOf(w, h)
        if (w <= 0 || h <= 0 || longest <= maxEdge) return source
        val scale = maxEdge.toFloat() / longest.toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(source, targetW, targetH, true) }.getOrDefault(source)
    }
    val recentBitmaps = remember { mutableStateListOf<RecentScanPreview>() }
    var selectedBitmapForModal by remember { mutableStateOf<RecentScanPreview?>(null) }

    val ocrDebugReport by viewModel.lastOcrDebugReport.collectAsStateWithLifecycle()
    val ocrStatusNote by viewModel.lastOcrStatusNote.collectAsStateWithLifecycle()
    val ocrUsedFallback by viewModel.lastOcrUsedFallback.collectAsStateWithLifecycle()
    val ocrUsedHighThinking by viewModel.lastOcrUsedHighThinking.collectAsStateWithLifecycle()
    val ocrIsOffline by viewModel.lastOcrIsOffline.collectAsStateWithLifecycle()
    var showOcrDebugModal by remember { mutableStateOf(false) }

    // Status states for all import methods (OCZEKIWANIE vs ZOSTAJE)
    var globalDefaultStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var isGlobalHelperVisible by remember { mutableStateOf(true) }

    var imapImportStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var bulkPackageStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var fileImportStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var ocrPackageStatus by remember { mutableStateOf("OCZEKIWANIE") }

    var packagePasteText by remember { mutableStateOf("") }
    var sectorPasteText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var stagingFilter by remember { mutableStateOf("ALL") }
    var ocrTargetMode by remember { mutableStateOf("PACZKI") }

    fun setGlobalStatus(newStatus: String) {
        globalDefaultStatus = newStatus
        imapImportStatus = newStatus
        bulkPackageStatus = newStatus
        fileImportStatus = newStatus
        ocrPackageStatus = newStatus
    }

    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val cameraPermissionState = rememberPermissionState(android.Manifest.permission.CAMERA)
    val stagingList by viewModel.stagingList.collectAsStateWithLifecycle()
    val showImapDialog by viewModel.showImapConfigDialog.collectAsStateWithLifecycle()
    var editingStagingItem by remember { mutableStateOf<StagedItem?>(null) }

    var activeImportTarget by remember { mutableStateOf("inbound") }

    fun analyzeCapturedBitmap(bitmap: Bitmap) {
        if (isAnalyzing) return
        isAnalyzing = true
        val previewThumb = buildPreviewThumbnail(bitmap)
        lastAnalyzedBitmap = previewThumb
        if (recentBitmaps.none { it.thumbnail === previewThumb }) {
            if (recentBitmaps.size >= 3) {
                recentBitmaps.removeLastOrNull()
            }
            recentBitmaps.add(0, RecentScanPreview(thumbnail = previewThumb, sourceUri = null))
        }
        coroutineScope.launch {
            try {
                val analysisResult = com.example.service.analyzePackageImageWithDebug(
                    bitmap = bitmap,
                    openAiKey = openAiKey,
                    allowOpenAiVisionFallback = allowOpenAiVision,
                    skipCloud = !isNetworkOnline
                )
                val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                viewModel.addParsedImagePackages(
                    list = analysisResult.items,
                    defaultStatus = targetStatus,
                    debugReport = analysisResult.debugReport
                )
                viewModel.recordOcrAnalysisMeta(
                    usedModel = analysisResult.usedModel,
                    usedFallbackModel = analysisResult.usedFallbackModel,
                    usedHighThinkingRetry = analysisResult.usedHighThinkingRetry,
                    usedManifestStrips = analysisResult.usedManifestStrips,
                    isOffline = analysisResult.isOffline,
                    aiDiagnostic = analysisResult.aiDiagnostic
                )
                if (analysisResult.items.isEmpty()) {
                    val aiHint = analysisResult.aiDiagnostic?.let { " (${it.take(110)})" }.orEmpty()
                    Toast.makeText(
                        context,
                        "Nie rozpoznano numeru AWB na zdjęciu$aiHint — sprawdź raport diagnostyki OCR poniżej.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Błąd analizy zdjęcia: ${e.localizedMessage ?: "spróbuj ponownie"}",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isAnalyzing = false
            }
        }
    }

    fun analyzeImageFromUri(uri: Uri, loadErrorMessage: String) {
        if (isAnalyzing) return
        isAnalyzing = true
        coroutineScope.launch {
            var decodedBitmap: Bitmap? = null
            try {
                decodedBitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmapFromUri(context, uri, 1600)
                }
                if (decodedBitmap == null) {
                    Toast.makeText(context, loadErrorMessage, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val previewThumb = withContext(Dispatchers.IO) {
                    buildPreviewThumbnail(decodedBitmap)
                }
                lastAnalyzedBitmap = previewThumb
                if (recentBitmaps.none { it.sourceUri == uri }) {
                    if (recentBitmaps.size >= 3) {
                        recentBitmaps.removeLastOrNull()
                    }
                    recentBitmaps.add(0, RecentScanPreview(thumbnail = previewThumb, sourceUri = uri))
                }

                val analysisResult = com.example.service.analyzePackageImageWithDebug(
                    bitmap = decodedBitmap,
                    openAiKey = openAiKey,
                    allowOpenAiVisionFallback = allowOpenAiVision,
                    skipCloud = !isNetworkOnline
                )
                val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                viewModel.addParsedImagePackages(
                    list = analysisResult.items,
                    defaultStatus = targetStatus,
                    debugReport = analysisResult.debugReport
                )
                viewModel.recordOcrAnalysisMeta(
                    usedModel = analysisResult.usedModel,
                    usedFallbackModel = analysisResult.usedFallbackModel,
                    usedHighThinkingRetry = analysisResult.usedHighThinkingRetry,
                    usedManifestStrips = analysisResult.usedManifestStrips,
                    isOffline = analysisResult.isOffline,
                    aiDiagnostic = analysisResult.aiDiagnostic
                )
                if (analysisResult.items.isEmpty()) {
                    val aiHint = analysisResult.aiDiagnostic?.let { " (${it.take(110)})" }.orEmpty()
                    Toast.makeText(
                        context,
                        "Nie rozpoznano numeru AWB na zdjęciu$aiHint — sprawdź raport diagnostyki OCR poniżej.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Błąd analizy zdjęcia: ${e.localizedMessage ?: "spróbuj ponownie"}",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isAnalyzing = false
            }
        }
    }

    // File picker launcher for Excel / CSV / TXT files
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { inputStream ->
                            FileImportHelper.readStreamToText(inputStream)
                        }
                    }
                    if (content == null) {
                        Toast.makeText(context, "Nie udało się otworzyć wybranego pliku.", Toast.LENGTH_SHORT).show()
                    } else if (content.isBlank()) {
                        Toast.makeText(context, "Wybrany plik jest pusty lub nie zawiera danych tekstowych.", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.parseSmartPaste(content, activeImportTarget, defaultStatus = fileImportStatus)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Błąd wczytywania pliku: ${e.localizedMessage ?: "nieobsługiwany format"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // Photo Picker launcher (zero-permission Google Play compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            analyzeImageFromUri(uri, "Nie udało się wczytać wybranego zdjęcia.")
        }
    }

    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = photoUri
        if (success && capturedUri != null) {
            analyzeImageFromUri(capturedUri, "Nie udało się wczytać zdjęcia z aparatu.")
        } else {
            isAnalyzing = false
        }
    }

    val filteredStaging = remember(stagingList, searchQuery, stagingFilter) {
        val byQuery = if (searchQuery.isBlank()) stagingList
        else stagingList.filter {
            it.awb.contains(searchQuery, ignoreCase = true) ||
                it.dest.contains(searchQuery, ignoreCase = true) ||
                it.issues.any { issue -> issue.contains(searchQuery, ignoreCase = true) }
        }
        when (stagingFilter) {
            "REVIEW" -> byQuery.filter { it.flowStatus == "WYMAGA POTWIERDZENIA" || it.status == "review" }
            "OCZEKIWANIE" -> byQuery.filter { it.type != "sector" && it.status != "review" && it.flowStatus == "OCZEKIWANIE" }
            "ZOSTAJE" -> byQuery.filter { it.type != "sector" && it.status != "review" && it.flowStatus == "ZOSTAJE" }
            "SECTOR" -> byQuery.filter { it.type == "sector" }
            else -> byQuery
        }
    }
    val reviewStagingItems = remember(filteredStaging) {
        filteredStaging.filter { it.flowStatus == "WYMAGA POTWIERDZENIA" || it.status == "review" }
    }
    val pendingStagingItems = remember(filteredStaging) {
        filteredStaging.filter { it.type != "sector" && it.status != "review" && it.flowStatus == "OCZEKIWANIE" }
    }
    val stockStagingItems = remember(filteredStaging) {
        filteredStaging.filter { it.type != "sector" && it.status != "review" && it.flowStatus == "ZOSTAJE" }
    }
    val sectorStagingItems = remember(filteredStaging) {
        filteredStaging.filter { it.type == "sector" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "import_intro") {
            // Header Section: Wprowadzanie do Podglądu
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(SurfaceDark, RoundedCornerShape(8.dp))
                            .border(1.dp, SegmentCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = SegmentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        "WPROWADZANIE & IMPORT AUTOMATYCZNY",
                        color = CanvasTextPrimary,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Obsługiwane separatory: spacja, przecinek, średnik, tabulator oraz ułamki. Wpisuj od razu do bazy lub prześlij do bufora.",
                    color = CanvasTextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        item(key = "import_default_status") {
            // Collapsible Master Default Status Panel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = SegmentCyan
                    )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val globalBadgeAccent = if (globalDefaultStatus == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = SegmentCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "DOMYŚLNY STATUS:",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                            Surface(
                                color = globalBadgeAccent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, globalBadgeAccent.copy(alpha = 0.58f))
                            ) {
                                Text(
                                    globalDefaultStatus,
                                    color = globalBadgeAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { isGlobalHelperVisible = !isGlobalHelperVisible },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (isGlobalHelperVisible) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (isGlobalHelperVisible) "Zwiń" else "Rozwiń",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isGlobalHelperVisible) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Wybierz bazowy status dla wszystkich metod (Poczta, Pliki, Wklejanie, Skaner zdjęć/OCR). Możesz też zmienić status pojedynczo poniżej.",
                            fontSize = 10.sp,
                            color = TextMuted,
                            lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = globalDefaultStatus == st
                                val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) SurfaceDarkElevated else SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (isSel) stAccent.copy(alpha = 0.78f) else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { setGlobalStatus(st) }
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                            contentDescription = null,
                                            tint = if (isSel) stAccent else TextMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            if (st == "OCZEKIWANIE") "OCZEKIWANIE (Awiz.)" else "ZOSTAJE (Mag.)",
                                            color = if (isSel) stAccent else TextSecondary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "import_imap") {
            // Box: IMAP Automated Inbox Sync & Verification
            val isImapSyncing by viewModel.isImapSyncing.collectAsStateWithLifecycle()
            val imapUser by viewModel.imapUser.collectAsStateWithLifecycle()
            val imapHost by viewModel.imapHost.collectAsStateWithLifecycle()
            val imapPort by viewModel.imapPort.collectAsStateWithLifecycle()
            val lastSyncSummary by viewModel.lastSyncSummary.collectAsStateWithLifecycle()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = BorderDark,
                        highlighted = isImapSyncing
                    )
                    .then(
                        if (isImapSyncing) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = ChromePlatinum,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .shimmerLoading(isLoading = isImapSyncing)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = isImapSyncing) {
                        ProcessingHUDIndicator(
                            text = "SYNCHRONIZACJA POCZTY IMAP...",
                            detail = "Pobieranie wiadomości i załączników CSV/PDF/Excel",
                            accentColor = ChromePlatinum
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(SegmentCyan.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, SegmentCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = SegmentCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                "AUTOMATYCZNY IMPORT Z POCZTY (IMAP)",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SegmentCyan,
                                letterSpacing = 0.4.sp,
                                maxLines = 2
                            )
                        }
                        if (isImapSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = ChromePlatinum,
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(
                                onClick = { viewModel.showImapConfigDialog.value = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = "Ustawienia IMAP",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$imapUser ($imapHost:$imapPort)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ChromeSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                        TextButton(
                            onClick = { viewModel.showImapConfigDialog.value = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SERWER / HASŁO", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    Text(
                        "Pobiera wiadomości i załączniki z awizacją bezpośrednio ze skrzynki pocztowej.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        lineHeight = 14.sp
                    )

                    // IMAP Status Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = imapImportStatus == st
                            val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) SurfaceDarkElevated else SurfaceInput)
                                    .border(1.dp, if (isSel) stAccent.copy(alpha = 0.78f) else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { imapImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) stAccent else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) stAccent else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    val syncSummaryText = lastSyncSummary
                    if (!syncSummaryText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceInput, RoundedCornerShape(8.dp))
                                .border(1.dp, SegmentCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                syncSummaryText,
                                fontSize = 10.sp,
                                color = ChromePlatinum,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = true, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = SegmentCyan),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.42f)
                                .height(48.dp)
                                .testTag("imap_fetch_button"),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !isImapSyncing
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = OnNeonInk, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "ODBIERZ ($imapImportStatus)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.5.sp,
                                color = OnNeonInk,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = false, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderDark),
                            enabled = !isImapSyncing
                        ) {
                            Icon(Icons.Outlined.MoveToInbox, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "DO BUFORA",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "import_paste") {
            // Box 1: Paczki / E-maile / Linie (Wklejanie elastyczne)
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "1. WKLEJANIE PACZEK Z MAILA",
                            color = SegmentCyan,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.weight(1f)
                        )

                        TextButton(
                            onClick = {
                                val clipText = clipboard.getText()?.text
                                if (!clipText.isNullOrBlank()) {
                                    packagePasteText = clipText
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = SegmentCyan, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WKLEJ SCHOWEK", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ChromePlatinum, maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Separatory (spacja, przecinek, średnik, pipe):\n• 111111111111 1 20  |  111111111111,1,30  |  111111111111;1;10  |  111111111111|1|10\n• 111111111111;2  |  111111111111 (min. 1 sztuka, waga opcjonalna)",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Status selector for pasted packages
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = bulkPackageStatus == st
                            val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) SurfaceDarkElevated else SurfaceInput)
                                    .border(1.dp, if (isSel) stAccent.copy(alpha = 0.78f) else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { bulkPackageStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) stAccent else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) stAccent else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = packagePasteText,
                        onValueChange = { packagePasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        textStyle = AwbMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        placeholder = {
                            Text(
                                "Wklej treść maila lub listę:\n111111111111 1 20\n111111111111,1,30\n111111111111;2",
                                color = TextMuted.copy(alpha = 0.65f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = SegmentCyan,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = true, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                            border = BorderStroke(1.dp, SegmentCyan.copy(alpha = 0.72f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.42f)
                                .height(48.dp)
                                .testTag("paste_to_db_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = SegmentCyan, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "BAZA ($bulkPackageStatus)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.5.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = false, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            Icon(Icons.Outlined.MoveToInbox, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "DO BUFORA",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item(key = "import_sectors_files") {
            // Box 2: Sektory & Pliki
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "2. SEKTORY I PLIKI (EXCEL / CSV / TXT)",
                        color = SegmentCyan,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Separatory sektorów: 111111111111 WC | 111111111111,WC | 111111111111;WC | 111111111111|WC (PATON, B25, B10)",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = sectorPasteText,
                        onValueChange = { sectorPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        textStyle = AwbMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        placeholder = {
                            Text(
                                "Wklej sektory:\n111111111111 WC\n111111111111;PATON",
                                color = TextMuted.copy(alpha = 0.65f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = SegmentCyan,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            if (sectorPasteText.isNotBlank()) {
                                viewModel.parseSmartPaste(sectorPasteText, "sector")
                                sectorPasteText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                        border = BorderStroke(1.dp, SegmentCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Explore, contentDescription = null, tint = SegmentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("DODAJ SEKTORY", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = TextPrimary)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // File Status Selector
                    Text("Status dla paczek z wczytywanych plików:", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = fileImportStatus == st
                            val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) SurfaceDarkElevated else SurfaceInput)
                                    .border(1.dp, if (isSel) stAccent.copy(alpha = 0.78f) else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { fileImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) stAccent else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) stAccent else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode & File Buttons Box
                    var autoDetectMode by remember { mutableStateOf("AUTO-DETEKCJA") }
                    var modeExpanded by remember { mutableStateOf(false) }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceInput)
                                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                .clickable { modeExpanded = true }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(autoDetectMode, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        DropdownMenu(
                            expanded = modeExpanded,
                            onDismissRequest = { modeExpanded = false },
                            containerColor = SurfaceDark,
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            listOf("AUTO-DETEKCJA", "WYMUSZAJ BAZĘ (PACZKI)", "WYMUSZAJ SEKTORY").forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        autoDetectMode = m
                                        activeImportTarget = when (m) {
                                            "WYMUSZAJ BAZĘ (PACZKI)" -> "inbound"
                                            "WYMUSZAJ SEKTORY" -> "sector"
                                            else -> "auto"
                                        }
                                        modeExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                activeImportTarget = "inbound"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PLIK DO BAZY ($fileImportStatus)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = ButtonPrimaryText)
                        }

                        Button(
                            onClick = {
                                activeImportTarget = "sector"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.Explore, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PLIK DO SEKTORÓW", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = TextPrimary)
                        }

                        OutlinedButton(
                            onClick = {
                                activeImportTarget = when (autoDetectMode) {
                                    "WYMUSZAJ BAZĘ (PACZKI)" -> "inbound"
                                    "WYMUSZAJ SEKTORY" -> "sector"
                                    else -> "auto"
                                }
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WCZYTAJ CSV / EXCEL ($fileImportStatus)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Tryb auto rozpoznaje układ kolumn. Wybrany status trafia do bazy dla wszystkich importowanych wierszy.",
                        color = TextMuted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )
                }
            }
        }

        item(key = "import_ocr") {
            // SKANER ZDJĘĆ / OCR Card
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = if (isAnalyzing) null else BorderStroke(1.dp, BorderDark),
                modifier = Modifier
                    .fillMaxWidth()
                    .pulseGlowBorder(
                        isPulsing = isAnalyzing,
                        glowColor = ChromePlatinum,
                        minWidth = 1.dp,
                        maxWidth = 2.4.dp,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .shimmerLoading(isLoading = isAnalyzing)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(SegmentCyan.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, SegmentCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.DocumentScanner,
                                    contentDescription = null,
                                    tint = SegmentCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                "SKANER ZDJĘĆ / OCR",
                                color = SegmentCyan,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val ocrDotColor = if (isNetworkOnline) MicroStatusLive else MicroStatusWarning
                        val ocrBadgeText = if (isNetworkOnline) "AI Vision + MLKit" else "Offline MLKit OCR"
                        Surface(
                            color = SurfaceVariantDark,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.testTag("ocr_engine_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(ocrDotColor, CircleShape)
                                )
                                Text(
                                    text = ocrBadgeText,
                                    color = TextPrimary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Target Mode Toggle: PACZKI / SEKTORY
                        listOf("PACZKI", "SEKTORY").forEach { mode ->
                            val selected = ocrTargetMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) SurfaceDarkElevated else SurfaceInput)
                                    .border(1.dp, if (selected) SegmentCyan.copy(alpha = 0.78f) else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { ocrTargetMode = mode },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (mode == "PACZKI") Icons.Outlined.Inventory2 else Icons.Outlined.Explore,
                                        contentDescription = null,
                                        tint = if (selected) SegmentCyan else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        mode,
                                        color = if (selected) TextPrimary else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (ocrTargetMode == "PACZKI") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Status rozpoznanych paczek ze zdjęcia:", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = ocrPackageStatus == st
                                val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) SurfaceDarkElevated else SurfaceInput)
                                        .border(1.dp, if (isSel) stAccent.copy(alpha = 0.78f) else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { ocrPackageStatus = st },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                            contentDescription = null,
                                            tint = if (isSel) stAccent else TextMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            st,
                                            color = if (isSel) stAccent else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (cameraPermissionState.status.isGranted) {
                                    val uri = createTempImageUri(context)
                                    photoUri = uri
                                    cameraLauncher.launch(uri)
                                } else {
                                    cameraPermissionState.launchPermissionRequest()
                                }
                            },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.buttonColors(containerColor = SegmentCyan),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ocr_camera_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = OnNeonInk, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("APARAT", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = OnNeonInk)
                        }

                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ocr_gallery_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GALERIA", color = ChromePlatinum, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    if (recentBitmaps.isNotEmpty() || lastAnalyzedBitmap != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "SKANOWANE ZDJĘCIA (${recentBitmaps.size})",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                "Dotknij, aby powiększyć",
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        val displayList = if (recentBitmaps.isNotEmpty()) {
                            recentBitmaps.toList()
                        } else {
                            listOfNotNull(lastAnalyzedBitmap?.let { RecentScanPreview(it, null) })
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(
                                items = displayList,
                                key = { index, item -> "${index}_${item.thumbnail.generationId}" }
                            ) { index, item ->
                                val bmp = item.thumbnail
                                Box(
                                    modifier = Modifier
                                        .size(width = 140.dp, height = 100.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (bmp === lastAnalyzedBitmap) ChromePlatinum else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            selectedBitmapForModal = item
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Skanowana etykieta $index",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (bmp === lastAnalyzedBitmap) {
                                        Surface(
                                            color = ChromePlatinum,
                                            shape = RoundedCornerShape(bottomStart = 6.dp),
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Text(
                                                "OSTATNIE",
                                                color = OnNeonInk,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Modal Dialog for Enlarged Image Inspection
                    selectedBitmapForModal?.let { modalPreview ->
                        Dialog(onDismissRequest = { selectedBitmapForModal = null }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .padding(8.dp)
                                    .uhdGlassSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        accentColor = ChromeSilver,
                                        highlighted = true
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(16.dp)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "PODGLĄD ETYKIETY",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            fontSize = 14.sp
                                        )
                                        IconButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Outlined.Clear, contentDescription = "Zamknij", tint = TextPrimary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 200.dp, max = 380.dp)
                                            .background(SurfaceInput, RoundedCornerShape(12.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.foundation.Image(
                                            bitmap = modalPreview.thumbnail.asImageBitmap(),
                                            contentDescription = "Powiększone zdjęcie etykiety",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val uri = modalPreview.sourceUri
                                                if (uri != null) {
                                                    analyzeImageFromUri(uri, "Nie udało się ponownie wczytać zdjęcia.")
                                                } else {
                                                    analyzeCapturedBitmap(modalPreview.thumbnail)
                                                }
                                                selectedBitmapForModal = null
                                            },
                                            enabled = !isAnalyzing,
                                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ANALIZUJ AI", color = ButtonPrimaryText, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier
                                                .weight(0.75f)
                                                .height(48.dp),
                                            border = BorderStroke(1.dp, BorderDark),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("ZAMKNIJ", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isAnalyzing) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProcessingHUDIndicator(
                                text = "ANALIZA AI VISION / OCR...",
                                detail = "Rozpoznawanie numerów AWB, colli i wagi z etykiety",
                                accentColor = ChromePlatinum
                            )
                            ShimmerSkeletonCard(height = 58.dp)
                        }
                    }

                    // OCR Parsing Debug Report Card
                    ocrDebugReport?.let { report ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val diagColor = if (report.chosenTrackingNumber.isNotBlank()) ChromePlatinum else MicroStatusWarning
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .uhdGlassSurface(
                                    shape = RoundedCornerShape(12.dp),
                                    accentColor = if (report.chosenTrackingNumber.isNotBlank()) BorderLight else MicroStatusWarning
                                )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Outlined.Science, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(15.dp))
                                        Text("DIAGNOSTYKA OCR & PARSERA", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        report.statusSummary,
                                        color = diagColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Przewoźnik: ${report.detectedCarrier} (${(report.carrierConfidence * 100).toInt()}%)",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        "Kandydatów: ${report.allCandidates.size}",
                                        color = TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    )
                                }

                                if (report.chosenTrackingNumber.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Wybrany AWB: ${report.chosenTrackingNumber}",
                                        style = AwbMonoStyle.copy(color = ChromePlatinum, fontSize = 12.sp)
                                    )
                                }

                                if (report.parsedEntries.isNotEmpty()) {
                                    val parsedColli = report.parsedEntries.sumOf { it.colli }
                                    val parsedWeight = report.parsedEntries.sumOf { it.weight }
                                    val parsedWeightStr = String.format(java.util.Locale.US, "%.2f", parsedWeight)
                                        .trimEnd('0').trimEnd('.')
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Pozycje: ${report.parsedEntries.size} • Paczki: $parsedColli szt. • Masa: $parsedWeightStr kg",
                                        color = ChromePlatinum,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showOcrDebugModal = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, BorderDark),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text("Szczegóły kandydatów i reguł (${report.allCandidates.size})", color = ChromePlatinum, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            val debugReportSnapshot = ocrDebugReport
            if (showOcrDebugModal && debugReportSnapshot != null) {
                val report = debugReportSnapshot
                Dialog(
                    onDismissRequest = { showOcrDebugModal = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .fillMaxHeight(0.85f)
                            .padding(12.dp)
                            .uhdGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                accentColor = ChromeSilver,
                                highlighted = true
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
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
                                    Icon(Icons.Outlined.Science, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(18.dp))
                                    Text("RAPORT PARSERA DOKUMENTU", fontFamily = SpaceGroteskFontFamily, color = ChromePlatinum, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { showOcrDebugModal = false }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Zamknij", tint = TextPrimary)
                                }
                            }

                            Text(
                                "Rozpoznany przewoźnik: ${report.detectedCarrier} (Pewność: ${(report.carrierConfidence * 100).toInt()}%)",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Wybrany numer AWB: ${report.chosenTrackingNumber.ifBlank { "Brak (wymaga potwierdzenia)" }}",
                                color = if (report.chosenTrackingNumber.isNotBlank()) ChromePlatinum else MicroStatusError,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )

                            if (report.rawTextSnippet.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SurfaceInput, RoundedCornerShape(8.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "Surowy odczyt OCR: ${report.rawTextSnippet.replace('\n', ' ').trim()}",
                                        color = TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        maxLines = 3
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text("KANDYDACI LICZB & WYNIKI WALIDACJI:", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(
                                    items = report.allCandidates,
                                    key = { index, candidate -> "${index}_${candidate.trackingNumber}_${candidate.source}" }
                                ) { _, candidate ->
                                    val isChosen = candidate.trackingNumber == report.chosenTrackingNumber
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .uhdGlassSurface(
                                                shape = RoundedCornerShape(10.dp),
                                                accentColor = if (isChosen) ChromePlatinum else if (candidate.isValid) ChromeSilver else BorderDark,
                                                highlighted = isChosen
                                            )
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    candidate.trackingNumber,
                                                    style = AwbMonoStyle.copy(
                                                        color = if (isChosen) ChromePlatinum else TextPrimary,
                                                        fontSize = 13.sp
                                                    )
                                                )
                                                Text(
                                                    "Wynik: ${candidate.score}/100",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    color = if (candidate.score >= 50) ChromePlatinum else MicroStatusError,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text("Przewoźnik: ${candidate.carrier}", color = TextSecondary, fontSize = 10.sp)
                                                Text("Źródło: ${candidate.source}", color = TextSecondary, fontSize = 10.sp)
                                                Text("Pewność: ${(candidate.confidence * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                                            }

                                            if (candidate.contextExcerpt.isNotBlank()) {
                                                Text(
                                                    "Kontekst: ${candidate.contextExcerpt}",
                                                    color = TextMuted,
                                                    fontSize = 9.sp,
                                                    maxLines = 2
                                                )
                                            }

                                            if (candidate.rejectionReason.isNotBlank()) {
                                                Text(
                                                    "Powód odrzucenia: ${candidate.rejectionReason}",
                                                    color = MicroStatusError,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else if (isChosen) {
                                                Text(
                                                    "ZAAKCEPTOWANO JAKO GŁÓWNY AWB",
                                                    color = ChromePlatinum,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { showOcrDebugModal = false },
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("ZAMKNIJ RAPORT", color = ButtonPrimaryText, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        item(key = "import_staging_header") {
            // Staging Preview Header, OCR Status Badge, Filters & Separators (memoized for smooth scroll)
            val reviewCount = remember(stagingList) { stagingList.count { it.flowStatus == "WYMAGA POTWIERDZENIA" || it.status == "review" } }
            val zostajeCount = remember(stagingList) { stagingList.count { it.type != "sector" && it.status != "review" && it.flowStatus == "ZOSTAJE" } }
            val oczekiwanieCount = remember(stagingList) { stagingList.count { it.type != "sector" && it.status != "review" && it.flowStatus == "OCZEKIWANIE" } }
            val sectorCount = remember(stagingList) { stagingList.count { it.type == "sector" } }
            val verifiedCount = remember(stagingList) { stagingList.count { it.flowStatus != "WYMAGA POTWIERDZENIA" && it.status != "review" } }
            val totalStagingColli = remember(stagingList) { stagingList.filter { it.type != "sector" }.sumOf { it.colli?.let { c -> maxOf(1, c) } ?: 1 } }
            val totalStagingWeight = remember(stagingList) { stagingList.filter { it.type != "sector" }.sumOf { it.weight ?: 0.0 } }
            val totalWeightFormatted = remember(totalStagingWeight) {
                String.format(java.util.Locale.US, "%.2f", totalStagingWeight).trimEnd('0').trimEnd('.')
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = if (reviewCount > 0) MicroStatusWarning else ChromeSilver
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(if (reviewCount > 0) MicroStatusWarning else ChromePlatinum, CircleShape)
                        )
                        Text(
                            text = "BUFOR PRZESYŁEK (${stagingList.size} / $totalStagingColli szt. • $totalWeightFormatted kg)",
                            fontFamily = SpaceGroteskFontFamily,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!ocrStatusNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val badgeColor = when {
                            ocrIsOffline -> SegmentAmber
                            ocrUsedFallback -> SegmentAmber
                            ocrUsedHighThinking -> SegmentCyan
                            else -> SegmentEmerald
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ocr_status_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (ocrIsOffline) Icons.Outlined.Warning else Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = ocrStatusNote.orEmpty(),
                                    color = badgeColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }

                    if (stagingList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.acceptAllStaging() },
                                enabled = verifiedCount > 0,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ButtonPrimaryBg,
                                    contentColor = ButtonPrimaryText,
                                    disabledContainerColor = SurfaceVariantDark
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.45f)
                                    .height(48.dp)
                                    .testTag("bufor_accept_verified_btn")
                            ) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = if (verifiedCount > 0) ButtonPrimaryText else TextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (reviewCount > 0) "ZATWIERDŹ GOTOWE ($verifiedCount)" else "ZATWIERDŹ ($verifiedCount)",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (verifiedCount > 0) ButtonPrimaryText else TextMuted,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearStaging() },
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceVariantDark),
                                border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.65f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("bufor_clear_btn")
                            ) {
                                Text(
                                    "WYCZYŚĆ",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MicroStatusError,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (reviewCount > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Pozycje DO POTWIERDZENIA ($reviewCount) są chronione przed masowym zatwierdzeniem — sprawdź je ręcznie poniżej.",
                                color = MicroStatusWarning,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        // Filter chips for BUFOR segments (smooth horizontal scroll on narrow screens)
                        val filterItems = listOf(
                            Triple("ALL", "WSZYSTKIE (${stagingList.size})", ChromePlatinum),
                            Triple("REVIEW", "DO POTW. ($reviewCount)", MicroStatusWarning),
                            Triple("OCZEKIWANIE", "OCZEKUJE ($oczekiwanieCount)", SegmentAmber),
                            Triple("ZOSTAJE", "ZOSTAJE ($zostajeCount)", SegmentEmerald),
                            Triple("SECTOR", "SEKTOR ($sectorCount)", SegmentCyan)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            filterItems.forEach { (key, label, accent) ->
                                val selected = stagingFilter == key
                                Surface(
                                    color = if (selected) accent.copy(alpha = 0.22f) else SurfaceVariantDark,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) accent else BorderDark),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { stagingFilter = key }
                                        .testTag("bufor_filter_${key.lowercase()}")
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) accent else TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SurfaceDarkElevated)
                                    .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                                    .clickable { viewModel.setAllStagingStatus("OCZEKIWANIE") }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("ALL OCZEKUJE", fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SurfaceDarkElevated)
                                    .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                                    .clickable { viewModel.setAllStagingStatus("ZOSTAJE") }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("ALL ZOSTAJE", fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filtruj AWB, sektor lub uwagę...", color = TextMuted, fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = ChromePlatinum, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Outlined.Clear, "Wyczyść", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = SteelAccent,
                                unfocusedBorderColor = BorderDark,
                                focusedContainerColor = SurfaceInput,
                                unfocusedContainerColor = SurfaceInput
                            ),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        if (filteredStaging.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = BorderDark
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.MoveToInbox, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
                        Text(
                            if (stagingList.isEmpty()) "Bufor przesyłek jest pusty" else "Brak przesyłek dla wybranego filtra",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Wczytaj plik, zrób zdjęcie etykiety/manifestu lub wklej dane powyżej.",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        } else {
            val sections = listOf(
                Triple("sep_review", "DO POTWIERDZENIA" to MicroStatusWarning, reviewStagingItems),
                Triple("sep_pending", "OCZEKIWANIE" to SegmentAmber, pendingStagingItems),
                Triple("sep_stock", "ZOSTAJE" to SegmentEmerald, stockStagingItems),
                Triple("sep_sector", "SEKTORY" to SegmentCyan, sectorStagingItems)
            )
            sections.forEach { (sepKey, headerMeta, groupItems) ->
                if (groupItems.isNotEmpty()) {
                    val (title, accent) = headerMeta
                    item(key = sepKey) {
                        StagingSectionSeparator(
                            title = title,
                            count = groupItems.size,
                            accent = accent
                        )
                    }
                    items(
                        items = groupItems,
                        key = { item -> "${item.id}_${item.type}" },
                        contentType = { item -> item.type }
                    ) { item ->
                        StagingItemCard(
                            item = item,
                            onCopyAwb = { clipboard.setText(AnnotatedString(item.awb)) },
                            onEdit = { editingStagingItem = item },
                            onToggleStatus = { viewModel.toggleStagingItemStatus(item.id) },
                            onAccept = { viewModel.acceptStagingItem(item.id) },
                            onReject = { viewModel.rejectStagingItem(item.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    if (showImapDialog) {
        ImapConfigDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.showImapConfigDialog.value = false }
        )
    }

    editingStagingItem?.let { target ->
        StagingItemEditDialog(
            item = target,
            onDismiss = { editingStagingItem = null },
            onSave = { awb, colli, weight, dest, status, acceptAfter ->
                val updatedId = viewModel.updateStagingItem(
                    id = target.id,
                    newAwb = awb,
                    newColli = colli,
                    newWeight = weight,
                    newDest = dest,
                    newFlowStatus = status
                )
                if (updatedId != null) {
                    editingStagingItem = null
                    if (acceptAfter) {
                        viewModel.acceptStagingItem(updatedId)
                    } else {
                        Toast.makeText(context, "Zapisano zmiany w BUFORZE", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(
                        context,
                        "Sprawdź numer AWB (min. 8 znaków lub brak duplikatu w BUFORZE)",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }
}

