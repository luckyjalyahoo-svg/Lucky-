package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ImageStorageHelper
import com.example.model.AppLanguage
import com.example.model.LiveDetection
import com.example.model.ScanAnalysisState
import com.example.ui.components.CategoryBadge
import com.example.ui.components.LanguagePillToggle
import com.example.ui.theme.BioEmerald
import com.example.ui.theme.CoralRose
import com.example.ui.theme.CoralRoseContainer
import com.example.ui.theme.InkDark
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalCyanContainer
import com.example.ui.theme.bodyFontForLanguage
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private const val TAG = "ScannerScreen"

@Composable
fun ScannerScreen(
    language: AppLanguage,
    autoScanEnabled: Boolean,
    liveDetection: LiveDetection?,
    isLiveDetecting: Boolean,
    analysisState: ScanAnalysisState,
    onToggleLanguage: () -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onLiveFrame: (Bitmap) -> Unit,
    onAnalyzeBitmap: (Bitmap, String?) -> Unit,
    onDismissAnalysisError: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraAvailable by remember { mutableStateOf(true) }
    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val latestAutoScan by rememberUpdatedState(autoScanEnabled)
    val latestOnLiveFrame by rememberUpdatedState(onLiveFrame)
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bitmap = ImageStorageHelper.loadBitmapFromUri(context, uri)
                if (bitmap != null) {
                    onAnalyzeBitmap(bitmap, null)
                }
            }
        }
    }

    val triggerManualCapture: (String?) -> Unit = { hintName ->
        val capture = imageCapture
        if (capture != null && analysisState !is ScanAnalysisState.Analyzing) {
            capture.takePicture(
                analysisExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val bitmap = ImageStorageHelper.imageProxyToBitmap(image, 1024)
                        image.close()
                        if (bitmap != null) {
                            ContextCompat.getMainExecutor(context).execute {
                                onAnalyzeBitmap(bitmap, hintName)
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "Manual image capture failed", exception)
                    }
                }
            )
        } else {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        if (hasCameraPermission && cameraAvailable) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        try {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                .build()
                            val analyzer = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { analysis ->
                                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                                        if (latestAutoScan) {
                                            val bmp = ImageStorageHelper.imageProxyToBitmap(proxy, 640)
                                            if (bmp != null) {
                                                latestOnLiveFrame(bmp)
                                            }
                                        }
                                        proxy.close()
                                    }
                                }
                            cameraProvider.unbindAll()
                            val camera = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                capture,
                                analyzer
                            )
                            boundCamera = camera
                            imageCapture = capture
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to bind CameraX use cases", e)
                            cameraAvailable = false
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle dark edge scrims for readable floating HUD controls
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianVoid.copy(alpha = 0.72f),
                            0.22f to Color.Transparent,
                            0.66f to Color.Transparent,
                            1.0f to ObsidianVoid.copy(alpha = 0.88f)
                        )
                    )
            )

            // Animated optical reticle & laser scan line
            OpticalReticleOverlay(
                isActive = autoScanEnabled || isLiveDetecting || analysisState is ScanAnalysisState.Analyzing,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 140.dp, top = 80.dp)
            )
        } else {
            // Friendly Camera Permission / Unavailable Fallback Screen
            CameraFallbackCard(
                cameraUnavailable = hasCameraPermission && !cameraAvailable,
                language = language,
                onRequestCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onPickGallery = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 120.dp)
            )
        }

        // Top Floating HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (language == AppLanguage.HINDI) {
                        "वस्तु • पौधे • जानवर • उत्पाद • तकनीक"
                    } else {
                        "Objects • Plants • Animals • Tech"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = bodyFontForLanguage(language.code),
                    color = OpticalCyan
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanguagePillToggle(
                    language = language,
                    onToggle = onToggleLanguage
                )
                if (hasCameraPermission && cameraAvailable && boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                    Surface(
                        color = ObsidianCard.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, if (torchEnabled) OpticalCyan else ObsidianBorder)
                    ) {
                        IconButton(
                            onClick = {
                                val next = !torchEnabled
                                torchEnabled = next
                                boundCamera?.cameraControl?.enableTorch(next)
                            },
                            modifier = Modifier.testTag("flash_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = stringResource(R.string.cd_flash_toggle),
                                tint = if (torchEnabled) OpticalCyan else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Surface(
                    color = ObsidianCard.copy(alpha = 0.85f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("scanner_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Bottom Controls + Live Detection Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentPadding.calculateBottomPadding() + 16.dp)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Auto-Recognition Detection Pill
            AnimatedVisibility(
                visible = autoScanEnabled && liveDetection != null && analysisState is ScanAnalysisState.Idle,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut()
            ) {
                liveDetection?.let { detected ->
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CategoryBadge(category = detected.category, language = language)
                                    Text(
                                        text = detected.confidence,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BioEmerald
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = detected.objectName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = bodyFontForLanguage(language.code),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (detected.oneLiner.isNotBlank()) {
                                    Text(
                                        text = detected.oneLiner,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = bodyFontForLanguage(language.code),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                onClick = { triggerManualCapture(detected.objectName) },
                                shape = RoundedCornerShape(14.dp),
                                color = OpticalCyan,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("live_full_report_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = InkDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (language == AppLanguage.HINDI) "विस्तार" else "Report",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkDark
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Analysis Error Card
            if (analysisState is ScanAnalysisState.Error) {
                Surface(
                    color = CoralRoseContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CoralRose.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = analysisState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CoralRose,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissAnalysisError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = CoralRose,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Auto-Scan Toggle Pill
            if (hasCameraPermission && cameraAvailable) {
                Surface(
                    onClick = { onToggleAutoScan(!autoScanEnabled) },
                    shape = RoundedCornerShape(50),
                    color = if (autoScanEnabled) OpticalCyanContainer else ObsidianCard.copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.dp,
                        if (autoScanEnabled) OpticalCyan else ObsidianBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auto_scan_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isLiveDetecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = OpticalCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = if (autoScanEnabled) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = when {
                                autoScanEnabled && language == AppLanguage.HINDI -> "ऑटो स्कैन चालू"
                                !autoScanEnabled && language == AppLanguage.HINDI -> "ऑटो स्कैन बंद"
                                autoScanEnabled -> stringResource(R.string.action_auto_scan_on)
                                else -> stringResource(R.string.action_auto_scan_off)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (autoScanEnabled) OpticalCyan else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Main Shutter Control Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Gallery Upload Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = CircleShape,
                        color = ObsidianCard.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("gallery_picker_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.cd_gallery_picker),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (language == AppLanguage.HINDI) "गैलरी" else stringResource(R.string.action_gallery),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Glowing Manual Shutter Capture Button
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .border(
                            width = 3.dp,
                            brush = Brush.linearGradient(
                                listOf(OpticalCyan, Color(0xFF818CF8))
                            ),
                            shape = CircleShape
                        )
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (analysisState is ScanAnalysisState.Analyzing) OpticalCyanContainer else OpticalCyan
                        )
                        .clickable(enabled = analysisState !is ScanAnalysisState.Analyzing) {
                            triggerManualCapture(liveDetection?.objectName)
                        }
                        .testTag("manual_scan_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (analysisState is ScanAnalysisState.Analyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            color = OpticalCyan,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = stringResource(R.string.cd_capture_button),
                            tint = InkDark,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Spacer / Balance Quick Tip Pill
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = onToggleLanguage,
                        shape = CircleShape,
                        color = ObsidianCard.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("quick_lang_circle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (language == AppLanguage.HINDI) "हिं" else "EN",
                                style = MaterialTheme.typography.titleMedium,
                                color = OpticalCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (language == AppLanguage.HINDI) "भाषा" else "Lang",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Full-Screen Analyzing Overlay
        AnimatedVisibility(
            visible = analysisState is ScanAnalysisState.Analyzing,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val stageLabel = (analysisState as? ScanAnalysisState.Analyzing)?.stageLabel ?: "Analyzing…"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = OpticalCyan,
                            trackColor = ObsidianBorder,
                            strokeWidth = 3.5.dp,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (language == AppLanguage.HINDI) "Smart Vision AI विश्लेषण" else "Smart Vision AI",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stageLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = bodyFontForLanguage(language.code),
                            color = OpticalCyan,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpticalReticleOverlay(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "scan_line")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )

    Canvas(modifier = modifier) {
        val frameW = size.width * 0.72f
        val frameH = (size.height * 0.56f).coerceAtMost(frameW * 1.15f)
        val left = (size.width - frameW) / 2f
        val top = (size.height - frameH) / 2f
        val right = left + frameW
        val bottom = top + frameH
        val cornerLen = 34.dp.toPx()
        val strokePx = 3.dp.toPx()
        val accent = if (isActive) OpticalCyan else Color.White.copy(alpha = 0.65f)

        // Subtle outer border guide
        drawRoundRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        // 4 glowing corner brackets
        // Top-Left
        drawLine(accent, Offset(left, top + cornerLen), Offset(left, top), strokePx, StrokeCap.Round)
        drawLine(accent, Offset(left, top), Offset(left + cornerLen, top), strokePx, StrokeCap.Round)
        // Top-Right
        drawLine(accent, Offset(right - cornerLen, top), Offset(right, top), strokePx, StrokeCap.Round)
        drawLine(accent, Offset(right, top), Offset(right, top + cornerLen), strokePx, StrokeCap.Round)
        // Bottom-Left
        drawLine(accent, Offset(left, bottom - cornerLen), Offset(left, bottom), strokePx, StrokeCap.Round)
        drawLine(accent, Offset(left, bottom), Offset(left + cornerLen, bottom), strokePx, StrokeCap.Round)
        // Bottom-Right
        drawLine(accent, Offset(right - cornerLen, bottom), Offset(right, bottom), strokePx, StrokeCap.Round)
        drawLine(accent, Offset(right, bottom - cornerLen), Offset(right, bottom), strokePx, StrokeCap.Round)

        // Animated laser sweep when active
        if (isActive) {
            val sweepY = top + (frameH - 12.dp.toPx()) * progress + 6.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, OpticalCyan, Color(0xFF818CF8), Color.Transparent),
                    startX = left,
                    endX = right
                ),
                start = Offset(left + 8.dp.toPx(), sweepY),
                end = Offset(right - 8.dp.toPx(), sweepY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun CameraFallbackCard(
    cameraUnavailable: Boolean,
    language: AppLanguage,
    onRequestCamera: () -> Unit,
    onPickGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(OpticalCyanContainer)
                    .border(1.dp, OpticalCyan.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = OpticalCyan,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = if (cameraUnavailable) {
                    "Upload a Photo to Scan"
                } else {
                    stringResource(R.string.camera_permission_title)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (cameraUnavailable) {
                    "No live camera is active on this device right now. Pick any image from your gallery for instant AI identification."
                } else {
                    stringResource(R.string.camera_permission_desc)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (!cameraUnavailable) {
                Button(
                    onClick = onRequestCamera,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OpticalCyan,
                        contentColor = InkDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("enable_camera_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.camera_permission_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Surface(
                onClick = onPickGallery,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("fallback_gallery_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = OpticalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (language == AppLanguage.HINDI) "गैलरी से फोटो चुनें" else "Choose Photo from Gallery",
                        style = MaterialTheme.typography.labelLarge,
                        color = OpticalCyan
                    )
                }
            }
        }
    }
}
