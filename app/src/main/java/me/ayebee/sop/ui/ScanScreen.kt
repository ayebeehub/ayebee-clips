package me.ayebee.sop.ui

import android.content.Context
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.ayebee.sop.R
import me.ayebee.sop.model.NormalizedQuad
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.StagedPage
import me.ayebee.sop.pipeline.ScanPipeline
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.math.roundToInt

// Exact 5 target dot positions from photo-scanner-mockup.html Screen 2.
private data class GuideDot(val xFrac: Float, val yFrac: Float, val hint: String)

private val GUIDE_DOTS = listOf(
    GuideDot(0.50f, 0.50f, "centre frame"),
    GuideDot(0.14f, 0.12f, "tilt top-left"),
    GuideDot(0.86f, 0.12f, "tilt top-right"),
    GuideDot(0.14f, 0.88f, "tilt bottom-left"),
    GuideDot(0.86f, 0.88f, "tilt bottom-right"),
)

private enum class FlashOption(val label: String, val captureMode: Int) {
    OFF("Off", ImageCapture.FLASH_MODE_OFF),
    AUTO("Auto", ImageCapture.FLASH_MODE_AUTO),
    ON("On", ImageCapture.FLASH_MODE_ON),
}

private val TIMER_PRESETS = listOf(0, 3, 5, 10)

@Composable
fun ScanScreen(
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    showOpenSettingsButton: Boolean = false,
    onOpenAppSettings: () -> Unit = {},
    mode: ScanMode,
    onModeChange: (ScanMode) -> Unit,
    glareRemoval: Boolean,
    onGlareRemovalChange: (Boolean) -> Unit,
    jpegQuality: Int = 95,
    stagedPages: List<StagedPage>,
    pendingJobs: Int,
    statusError: String?,
    onClearError: () -> Unit,
    onEnqueuePage: (List<File>, ScanMode, Boolean) -> Unit,
    onOpenMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuCallbacks: TopMenuCallbacks,
    onOpenReview: () -> Unit,
) {
    if (!hasCameraPermission) {
        PermissionScreen(
            onRequestPermission = onRequestPermission,
            showOpenSettingsButton = showOpenSettingsButton,
            onOpenAppSettings = onOpenAppSettings,
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalysisMs = remember { AtomicLong(0L) }
    val isDisposed = remember { AtomicBoolean(false) }

    val burstFiles = remember { mutableStateListOf<File>() }
    var isCapturing by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var flashOption by remember { mutableStateOf(FlashOption.OFF) }
    var timerSeconds by remember { mutableIntStateOf(0) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }

    var currentZoom by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var maxZoom by remember { mutableFloatStateOf(6f) }
    var liveQuads by remember { mutableStateOf<List<NormalizedQuad>>(emptyList()) }
    var liveFrameAspect by remember { mutableFloatStateOf(0f) }

    val latestMode by rememberUpdatedState(mode)

    DisposableEffect(Unit) {
        isDisposed.set(false)
        onDispose {
            isDisposed.set(true)
            countdownJob?.cancel()
            countdownJob = null
            runCatching { cameraProviderRef?.unbindAll() }
            captureExecutor.shutdown()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(flashOption, imageCapture) {
        imageCapture?.flashMode = flashOption.captureMode
    }

    // Observe CameraX zoomState reliably across slower OEM camera HALs (Android 13–16)
    DisposableEffect(boundCamera, lifecycleOwner) {
        val cam = boundCamera
        if (cam == null) {
            onDispose { }
        } else {
            val observer = androidx.lifecycle.Observer<androidx.camera.core.ZoomState> { zs ->
                minZoom = zs.minZoomRatio
                maxZoom = zs.maxZoomRatio.coerceAtMost(8f)
                currentZoom = zs.zoomRatio
            }
            cam.cameraInfo.zoomState.observe(lifecycleOwner, observer)
            onDispose { cam.cameraInfo.zoomState.removeObserver(observer) }
        }
    }

    val shotIndex = burstFiles.size
    val totalPhotosStaged = stagedPages.sumOf { it.photos.size }
    val lastPhoto = stagedPages.lastOrNull()?.photos?.firstOrNull()
    val lastThumb by rememberDecodedBitmap(
        path = lastPhoto?.displayPath().orEmpty(),
        maxDim = 180,
        rotationDeg = lastPhoto?.rotationDeg ?: 0,
        refreshKey = lastPhoto?.version ?: 0,
    )

    fun flushBurst() {
        if (burstFiles.isEmpty()) return
        val files = burstFiles.toList()
        burstFiles.clear()
        onEnqueuePage(files, mode, glareRemoval && files.size > 1)
    }

    fun cancelBurst() {
        countdownJob?.cancel()
        countdownJob = null
        countdownRemaining = 0
        burstFiles.forEach { runCatching { it.delete() } }
        burstFiles.clear()
        localError = null
        onClearError()
    }

    fun takeShotImmediate() {
        val cap = imageCapture ?: return
        if (isCapturing) return
        localError = null
        onClearError()
        isCapturing = true
        cap.flashMode = flashOption.captureMode

        val outFile = createTempShotFile(context, shotIndex + 1)
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
        cap.takePicture(
            outputOptions,
            captureExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    ContextCompat.getMainExecutor(context).execute {
                        isCapturing = false
                        if (!glareRemoval) {
                            onEnqueuePage(listOf(outFile), mode, false)
                        } else {
                            burstFiles += outFile
                            if (burstFiles.size >= 5) {
                                flushBurst()
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("ScanScreen", "Capture failed", exception)
                    runCatching { outFile.delete() }
                    ContextCompat.getMainExecutor(context).execute {
                        isCapturing = false
                        localError = "Capture failed: ${exception.message ?: "try again"}"
                    }
                }
            },
        )
    }

    fun onShutterTap() {
        if (countdownRemaining > 0) {
            countdownJob?.cancel()
            countdownJob = null
            countdownRemaining = 0
            return
        }
        if (isCapturing) return
        if (timerSeconds <= 0) {
            takeShotImmediate()
        } else {
            countdownJob?.cancel()
            countdownJob = scope.launch {
                for (sec in timerSeconds downTo 1) {
                    countdownRemaining = sec
                    delay(1000L)
                }
                countdownRemaining = 0
                takeShotImmediate()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SopColors.CameraBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // Top menu bar with AyeBee CLIPS branding
            TopMenuBar(
                onOpenMenu = onOpenMenu,
                menuExpanded = menuExpanded,
                onDismissMenu = onDismissMenu,
                menuCallbacks = menuCallbacks,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Flash toggle icon chip (OFF -> AUTO -> ON)
                        CameraToolIconChip(
                            active = flashOption != FlashOption.OFF,
                            enabled = hasFlash,
                            label = flashOption.label,
                            onClick = {
                                val next = (flashOption.ordinal + 1) % FlashOption.entries.size
                                flashOption = FlashOption.entries[next]
                            },
                        ) { color ->
                            FlashIcon(color = color, slashed = flashOption == FlashOption.OFF)
                        }
                        // Countdown timer icon chip (OFF -> 3s -> 5s -> 10s)
                        CameraToolIconChip(
                            active = timerSeconds > 0,
                            enabled = countdownRemaining == 0,
                            label = if (timerSeconds > 0) "${timerSeconds}s" else "Off",
                            onClick = {
                                val idx = TIMER_PRESETS.indexOf(timerSeconds)
                                timerSeconds = TIMER_PRESETS[(idx + 1) % TIMER_PRESETS.size]
                            },
                        ) { color ->
                            TimerIcon(color = color)
                        }
                    }
                },
            )

            // Mode row matching mockup Screen 2: Album page | Single (+ Glare burst toggle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScanMode.entries.forEach { entry ->
                    ModePill(
                        label = entry.label,
                        selected = mode == entry,
                        enabled = shotIndex == 0 && countdownRemaining == 0,
                        onClick = { onModeChange(entry) },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                ModePill(
                    label = if (glareRemoval) "Glare: ON" else "Glare: OFF",
                    selected = glareRemoval,
                    enabled = shotIndex == 0 && countdownRemaining == 0,
                    onClick = { onGlareRemovalChange(!glareRemoval) },
                )
            }

            // Album-mode-only 5-shot glare instruction (hidden in Single / 1-shot mode)
            if (mode == ScanMode.ALBUM_PAGE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1F2235))
                        .border(1.dp, Color(0x3381B69D), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (glareRemoval) {
                            "5-shot guide: (1) Aim flat at centre dot, then (2–5) tilt slightly toward each corner dot to cancel glare."
                        } else {
                            "Album mode: Turn Glare ON for 5 shots (centre + 4 corner tilts) to remove glare — or snap 1 shot now."
                        },
                        color = Color(0xFFDCE4E1),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            // Camera preview container (.page) with pinch-to-zoom, live outlines (C6), and optional 5-dot glare overlay
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SopColors.FrameBg)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            val cam = boundCamera ?: return@detectTransformGestures
                            if (zoom != 1f) {
                                val next = (currentZoom * zoom).coerceIn(minZoom, maxZoom)
                                currentZoom = next
                                cam.cameraControl.setZoomRatio(next)
                            }
                        }
                    },
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FIT_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            if (isDisposed.get()) return@addListener
                            val provider = runCatching { providerFuture.get() }.getOrElse { e ->
                                Log.e("ScanScreen", "Failed to get CameraProvider", e)
                                localError = "Camera unavailable: ${e.message}"
                                return@addListener
                            }
                            cameraProviderRef = provider
                            val selector = when {
                                runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                else -> {
                                    localError = "No camera found on this device."
                                    return@addListener
                                }
                            }
                            val targetRot = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                            val preview = Preview.Builder()
                                .setTargetRotation(targetRot)
                                .build()
                                .also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                            val highResSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                                .build()
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .setResolutionSelector(highResSelector)
                                .setTargetRotation(targetRot)
                                .setFlashMode(flashOption.captureMode)
                                .setJpegQuality(jpegQuality.coerceIn(70, 100))
                                .build()
                            val analysis = ImageAnalysis.Builder()
                                .setTargetRotation(targetRot)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { ia ->
                                    ia.setAnalyzer(analysisExecutor) { proxy ->
                                        try {
                                            if (isDisposed.get()) return@setAnalyzer
                                            val now = System.currentTimeMillis()
                                            if (now - lastAnalysisMs.get() >= 650L) {
                                                lastAnalysisMs.set(now)
                                                val rot = proxy.imageInfo.rotationDegrees
                                                val uprightW = if (rot % 180 == 0) proxy.width else proxy.height
                                                val uprightH = if (rot % 180 == 0) proxy.height else proxy.width
                                                val aspect = if (uprightH > 0) uprightW.toFloat() / uprightH.toFloat() else 0f
                                                val quads = ScanPipeline.liveDetectFromImageProxy(proxy, latestMode)
                                                if (!isDisposed.get()) {
                                                    ContextCompat.getMainExecutor(ctx).execute {
                                                        if (!isDisposed.get()) {
                                                            if (aspect > 0f) liveFrameAspect = aspect
                                                            liveQuads = quads
                                                        }
                                                    }
                                                }
                                            }
                                        } finally {
                                            proxy.close()
                                        }
                                    }
                                }
                            try {
                                provider.unbindAll()
                                val camera = try {
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        capture,
                                        analysis,
                                    )
                                } catch (_: IllegalArgumentException) {
                                    // Fallback for budget OEM HALs that can't bind ImageAnalysis + max-res capture concurrently
                                    provider.unbindAll()
                                    liveQuads = emptyList()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        selector,
                                        preview,
                                        capture,
                                    )
                                }
                                if (isDisposed.get()) {
                                    provider.unbindAll()
                                    return@addListener
                                }
                                imageCapture = capture
                                boundCamera = camera
                                hasFlash = camera.cameraInfo.hasFlashUnit()
                                if (!hasFlash && flashOption != FlashOption.OFF) {
                                    flashOption = FlashOption.OFF
                                }
                            } catch (e: Exception) {
                                Log.e("ScanScreen", "Failed to bind CameraX", e)
                                localError = "Camera unavailable: ${e.message}"
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                )

                // Live detected photo outlines overlay mapped to exact FIT_CENTER preview rect (PRD C6)
                if (liveQuads.isNotEmpty() && countdownRemaining == 0) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val boxW = size.width
                        val boxH = size.height
                        val aspect = liveFrameAspect
                        val (dispW, dispH, offX, offY) = if (aspect > 0f && boxW > 0f && boxH > 0f) {
                            val boxAspect = boxW / boxH
                            if (aspect > boxAspect) {
                                val dw = boxW
                                val dh = boxW / aspect
                                listOf(dw, dh, 0f, (boxH - dh) * 0.5f)
                            } else {
                                val dh = boxH
                                val dw = boxH * aspect
                                listOf(dw, dh, (boxW - dw) * 0.5f, 0f)
                            }
                        } else {
                            listOf(boxW, boxH, 0f, 0f)
                        }
                        liveQuads.forEach { q ->
                            val pts = q.toList().map { Offset(offX + it.x * dispW, offY + it.y * dispH) }
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            drawPath(path, Color(0x1881B69D))
                            drawPath(path, SopColors.SageMint, style = Stroke(width = 3.5f))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC0D0C14))
                            .border(1.dp, SopColors.SageMint.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${liveQuads.size} photo${if (liveQuads.size == 1) "" else "s"} detected",
                            color = SopColors.SageMint,
                            fontSize = 13.sp,
                        )
                    }
                }

                // Zoom indicator pill (tap to reset to 1.0×)
                if (currentZoom > minZoom + 0.05f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xCC0D0C14))
                            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(14.dp))
                            .clickable {
                                currentZoom = 1f.coerceIn(minZoom, maxZoom)
                                boundCamera?.cameraControl?.setZoomRatio(currentZoom)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "%.1f×  ↺".format(currentZoom),
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                    }
                }

                if (glareRemoval) {
                    val wPx = constraints.maxWidth.toFloat()
                    val hPx = constraints.maxHeight.toFloat()
                    val dotSize = 24.dp
                    GUIDE_DOTS.forEachIndexed { idx, dot ->
                        val dotColor = when {
                            idx < shotIndex -> SopColors.DotDone
                            idx == shotIndex -> SopColors.AccentOrange
                            else -> Color(0x66000000)
                        }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (wPx * dot.xFrac).roundToInt(),
                                        y = (hPx * dot.yFrac).roundToInt(),
                                    )
                                }
                                .offset(x = -dotSize / 2, y = -dotSize / 2)
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(2.dp, Color.White, CircleShape),
                        )
                    }
                }

                // Big centered countdown overlay
                if (countdownRemaining > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x44000000))
                            .clickable {
                                countdownJob?.cancel()
                                countdownJob = null
                                countdownRemaining = 0
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = countdownRemaining.toString(),
                                color = Color.White,
                                fontSize = 96.sp,
                            )
                            Text(
                                text = "Tap to cancel",
                                color = Color(0xDDFFFFFF),
                                fontSize = 16.sp,
                            )
                        }
                    }
                }

                // Non-blocking background processing badge (PRD §11)
                if (pendingJobs > 0) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xCC0D0C14))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = SopColors.AccentOrange,
                        )
                        Text(
                            text = "Processing $pendingJobs page${if (pendingJobs == 1) "" else "s"}…",
                            color = SopColors.TextPrimary,
                            fontSize = 14.sp,
                        )
                    }
                }
            }

            // Nudge banner directing user from captured scan straight to Review screen
            if (stagedPages.isNotEmpty() && shotIndex == 0 && pendingJobs == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF213C35))
                        .border(1.dp, SopColors.SageMint, RoundedCornerShape(14.dp))
                        .clickable { onOpenReview() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "✓ $totalPhotosStaged photo${if (totalPhotosStaged == 1) "" else "s"} ready — tap to crop, filter & save",
                        color = Color(0xFFEAF7F1),
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Review →",
                        color = SopColors.SageMint,
                        fontSize = 15.sp,
                    )
                }
            }

            // Hint / error status line (#hint)
            val activeError = localError ?: statusError
            val hintText = when {
                activeError != null -> activeError
                countdownRemaining > 0 -> "Capturing in ${countdownRemaining}s — tap shutter or screen to cancel"
                glareRemoval && shotIndex > 0 -> {
                    val nextHint = GUIDE_DOTS.getOrNull(shotIndex)?.hint
                    if (nextHint != null) {
                        "$shotIndex of 5 taken — tap Use $shotIndex or $nextHint"
                    } else {
                        "5 of 5 taken"
                    }
                }
                glareRemoval -> "Glare burst: tap up to 5 shots (or Use after 1+)"
                stagedPages.isNotEmpty() -> "${stagedPages.size} page${if (stagedPages.size == 1) "" else "s"} captured — keep scanning or open Review"
                else -> "${mode.label} — 1 tap per shot (pinch to zoom)"
            }
            Text(
                text = hintText,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                color = if (activeError != null) SopColors.AccentOrangeLight else SopColors.TextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )

            // Shutter control bar matching mockup Screen 2: tray | shutter | Done / Use N
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF1B1A22))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clickable(enabled = stagedPages.isNotEmpty()) {
                            onOpenReview()
                        },
                ) {
                    val bmp = lastThumb
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Last scanned page",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SopColors.SurfacePill),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("0", color = SopColors.TextMuted, fontSize = 14.sp)
                        }
                    }
                    if (stagedPages.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-6).dp)
                                .background(SopColors.AccentOrange, RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = stagedPages.size.toString(),
                                color = Color.White,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                countdownRemaining > 0 -> SopColors.AccentOrange
                                isCapturing -> Color(0xFF888888)
                                else -> Color.White
                            }
                        )
                        .border(5.dp, Color(0xFF777777), CircleShape)
                        .clickable(enabled = !isCapturing) { onShutterTap() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (countdownRemaining > 0) {
                        Text("×", color = Color.White, fontSize = 26.sp)
                    }
                }

                if (shotIndex > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { cancelBurst() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SopColors.SurfacePill,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text("×", fontSize = 16.sp)
                        }
                        Button(
                            onClick = { flushBurst() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SopColors.AccentOrange,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Use $shotIndex", fontSize = 15.sp)
                        }
                    }
                } else {
                    Button(
                        onClick = onOpenReview,
                        enabled = stagedPages.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SopColors.AccentOrange,
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF232229),
                            disabledContentColor = Color(0xFF6B6970),
                        ),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text("Done", fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraToolIconChip(
    active: Boolean,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val fg = when {
        !enabled -> Color(0x66FFFFFF)
        active -> Color(0xFFFFC107)
        else -> Color.White
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color(0x33FFC107) else Color(0x22FFFFFF))
            .border(1.dp, if (active) Color(0x88FFC107) else Color(0x24FFFFFF), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        icon(fg)
        Text(text = label, color = fg, fontSize = 12.sp)
    }
}

@Composable
private fun FlashIcon(color: Color, slashed: Boolean) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val bolt = Path().apply {
            moveTo(w * 0.60f, h * 0.04f)
            lineTo(w * 0.22f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.40f, h * 0.96f)
            lineTo(w * 0.78f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.44f)
            close()
        }
        drawPath(bolt, color = color)
        if (slashed) {
            drawLine(color = Color(0xFFFF8080), start = Offset(w * 0.12f, h * 0.12f), end = Offset(w * 0.88f, h * 0.88f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun TimerIcon(color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6f.dp.toPx()
        drawCircle(color, radius = w * 0.36f, center = Offset(w * 0.5f, h * 0.56f), style = Stroke(width = sw))
        drawLine(color, Offset(w * 0.36f, h * 0.08f), Offset(w * 0.64f, h * 0.08f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.5f, h * 0.34f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.66f, h * 0.56f), sw, StrokeCap.Round)
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) SopColors.AccentOrange else SopColors.SurfacePill,
            contentColor = Color.White,
            disabledContainerColor = if (selected) SopColors.AccentOrange.copy(alpha = 0.6f) else SopColors.SurfacePill.copy(alpha = 0.5f),
            disabledContentColor = Color.White.copy(alpha = 0.6f),
        ),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PermissionScreen(
    onRequestPermission: () -> Unit,
    showOpenSettingsButton: Boolean = false,
    onOpenAppSettings: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SopColors.Twilight)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ayebee_clips_logo),
            contentDescription = "AyeBee CLIPS logo",
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Fit,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "AyeBee CLIPS",
            color = SopColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Camera access is the only permission requested. Every scan stays offline on your device.",
            color = SopColors.TextMuted,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrimaryButton(text = "Allow camera", onClick = onRequestPermission)
        if (showOpenSettingsButton) {
            Spacer(modifier = Modifier.height(10.dp))
            SecondaryButton(
                text = "Open app settings",
                forceDark = true,
                onClick = onOpenAppSettings,
            )
        }
    }
}

private fun createTempShotFile(context: Context, shotNum: Int): File {
    val dir = File(context.filesDir, "staged_shots").apply { mkdirs() }
    return File(dir, "shot_${System.currentTimeMillis()}_${shotNum}.jpg")
}
