package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ChromeBarSecondary
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.ScannerViewfinderBg
import com.example.ui.theme.ScannerViewfinderBorder
import com.example.ui.theme.ScannerViewfinderHudBg
import com.example.ui.theme.ScannerViewfinderLaser
import com.example.ui.theme.ScannerViewfinderText
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelOnAccent
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScannerView(
    isScanningActive: Boolean,
    scanMode: String = "continuous",
    scanDelayMs: Long = 2000L,
    useHighRes1080p: Boolean = false,
    feedbackColor: Color? = ChromePlatinum,
    feedbackTriggerKey: Any? = null,
    feedbackLabel: String? = null,
    onDelayChanged: (Long) -> Unit = {},
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var lastScanTime by remember { mutableLongStateOf(0L) }
    var lastScannedValue by remember { mutableStateOf("") }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var hasTorchUnit by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val currentScanMode by rememberUpdatedState(scanMode)
    val currentScanDelayMs by rememberUpdatedState(scanDelayMs)
    val currentOnBarcodeScanned by rememberUpdatedState(onBarcodeScanned)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    if (!hasCameraPermission) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderLight, RoundedCornerShape(14.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "WYMAGANY DOSTĘP DO KAMERY",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Nadaj uprawnienie aparatu, aby skanować kody 1D/2D na żywo.",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = com.example.ui.theme.ButtonPrimaryBg,
                    contentColor = com.example.ui.theme.ButtonPrimaryText
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("grant_camera_permission_button")
            ) {
                Text("ZEZWÓL NA KAMERĘ", color = com.example.ui.theme.ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
        return
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        runCatching { BarcodeScanning.getClient() }.getOrNull()
    }
    val isDisposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    LaunchedEffect(isScanningActive, torchEnabled, boundCamera) {
        if (!isScanningActive && torchEnabled) {
            torchEnabled = false
        }
        val cam = boundCamera
        if (cam != null && cam.cameraInfo.hasFlashUnit()) {
            runCatching { cam.cameraControl.enableTorch(isScanningActive && torchEnabled) }
        }
    }

    LaunchedEffect(isScanningActive, hasCameraPermission, useHighRes1080p, lifecycleOwner, previewViewRef) {
        if (!isScanningActive) {
            if (boundCamera != null) {
                runCatching {
                    val future = ProcessCameraProvider.getInstance(context)
                    future.addListener({
                        runCatching { future.get().unbindAll() }
                    }, ContextCompat.getMainExecutor(context))
                }
                boundCamera = null
            }
            return@LaunchedEffect
        }
        val previewView = previewViewRef ?: return@LaunchedEffect
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            if (isDisposed.get()) return@addListener
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef = cameraProvider
                val targetSize = if (useHighRes1080p) Size(1920, 1080) else Size(1280, 720)
                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            targetSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            val scanner = barcodeScanner
                            if (isDisposed.get() || mediaImage == null || scanner == null) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val inputImage = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees
                            )
                            scanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue?.trim()
                                    if (!raw.isNullOrBlank()) {
                                        val now = System.currentTimeMillis()
                                        val cooldown = if (currentScanMode == "single") 2500L else currentScanDelayMs.coerceAtLeast(500L)
                                        if (raw != lastScannedValue || now - lastScanTime >= cooldown) {
                                            lastScannedValue = raw
                                            lastScanTime = now
                                            currentOnBarcodeScanned(raw)
                                        }
                                    }
                                }
                                .addOnFailureListener { e ->
                                    Log.w("CameraScannerView", "Barcode process failure", e)
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        }
                    }
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                boundCamera = camera
                hasTorchUnit = camera.cameraInfo.hasFlashUnit()
                if (torchEnabled && camera.cameraInfo.hasFlashUnit()) {
                    camera.cameraControl.enableTorch(true)
                }
            }.onFailure { err ->
                Log.e("CameraScannerView", "Camera bind error", err)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { cameraProviderRef?.unbindAll() }
            cameraProviderRef = null
            boundCamera = null
            previewViewRef = null
            runCatching { barcodeScanner?.close() }
            analyzerExecutor.shutdown()
        }
    }

    val activeFeedbackColor by animateColorAsState(
        targetValue = if (feedbackColor == null || feedbackColor == ChromePlatinum) ScannerViewfinderLaser else feedbackColor,
        animationSpec = tween(180),
        label = "cameraFeedbackColor"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ScannerViewfinderBg)
                .border(1.5.dp, activeFeedbackColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
        ) {
            if (isScanningActive) {
                DisposableEffect(Unit) {
                    onDispose {
                        runCatching { cameraProviderRef?.unbindAll() }
                        previewViewRef = null
                        boundCamera = null
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).also { pv ->
                            previewViewRef = pv
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val laserTransition = rememberInfiniteTransition(label = "scannerLaserSweep")
                val sweepFraction by laserTransition.animateFloat(
                    initialValue = 0.16f,
                    targetValue = 0.84f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "scannerLaserFraction"
                )
                val laserGlowBrush = remember(activeFeedbackColor) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            activeFeedbackColor.copy(alpha = 0.36f),
                            activeFeedbackColor.copy(alpha = 0.36f),
                            Color.Transparent
                        )
                    )
                }
                val laserCoreBrush = remember(activeFeedbackColor) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            activeFeedbackColor.copy(alpha = 0.92f),
                            activeFeedbackColor.copy(alpha = 0.92f),
                            Color.Transparent
                        )
                    )
                }
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    val y = size.height * sweepFraction
                    drawLine(
                        brush = laserGlowBrush,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        brush = laserCoreBrush,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "SKANER KAMERY WSTRZYMANY",
                        color = ChromeBarSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HudReticleCornerOverlay(
                accentColor = activeFeedbackColor,
                cornerLength = 16.dp,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .matchParentSize()
                    .padding(10.dp)
            )

            // Active resolution HUD pill (top-left)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ScannerViewfinderHudBg)
                    .border(1.dp, ScannerViewfinderBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("camera_resolution_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(if (useHighRes1080p) MicroStatusLive else ScannerViewfinderLaser, CircleShape)
                )
                Text(
                    text = if (useHighRes1080p) "1080p HD" else "720p",
                    color = ScannerViewfinderText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isScanningActive && hasTorchUnit) {
                IconButton(
                    onClick = { torchEnabled = !torchEnabled },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (torchEnabled) ScannerViewfinderLaser else ScannerViewfinderHudBg
                        )
                        .border(
                            1.dp,
                            if (torchEnabled) ScannerViewfinderLaser else ScannerViewfinderBorder,
                            CircleShape
                        )
                        .testTag("camera_torch_toggle_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                        contentDescription = if (torchEnabled) "Wyłącz latarkę" else "Włącz latarkę",
                        tint = if (torchEnabled) ScannerViewfinderBg else ScannerViewfinderText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            val hasTrigger = when (feedbackTriggerKey) {
                null -> false
                is String -> feedbackTriggerKey.isNotBlank()
                else -> true
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !feedbackLabel.isNullOrBlank() && hasTrigger,
                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.94f, animationSpec = tween(160)),
                exit = fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ScannerViewfinderHudBg)
                        .border(1.dp, activeFeedbackColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = feedbackLabel.orEmpty(),
                        color = activeFeedbackColor,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = scanMode != "single",
            enter = expandVertically(tween(180)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(140))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Odstęp:",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .background(SurfaceInput, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(1000L, 2000L, 3000L, 4000L, 5000L).forEach { delayVal ->
                        val selected = scanDelayMs == delayVal
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) SteelAccent else Color.Transparent,
                            animationSpec = tween(180),
                            label = "cameraDelayBg"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (selected) SteelAccent else Color.Transparent,
                            animationSpec = tween(180),
                            label = "cameraDelayBorder"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(8.dp))
                                .clickable { onDelayChanged(delayVal) }
                                .testTag("scanner_delay_${delayVal / 1000}s"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${delayVal / 1000}s",
                                color = if (selected) SteelOnAccent else TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

