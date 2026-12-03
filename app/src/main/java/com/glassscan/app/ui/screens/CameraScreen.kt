package com.glassscan.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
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
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassscan.app.data.Pt
import com.glassscan.app.data.Quad
import com.glassscan.app.scan.DocumentDetector
import com.glassscan.app.ui.AppViewModel
import com.glassscan.app.ui.Screen
import com.glassscan.app.ui.glass.AccentButton
import com.glassscan.app.ui.glass.GlassIconButton
import com.glassscan.app.ui.glass.GlassPanel
import com.glassscan.app.ui.glass.GlassPill
import com.glassscan.app.ui.glass.LocalHaze
import com.glassscan.app.ui.glass.glass
import com.glassscan.app.ui.glass.pressable
import com.glassscan.app.ui.rememberFileImage
import com.glassscan.app.ui.theme.CameraPalette
import com.glassscan.app.ui.theme.LocalGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

private const val STABLE_MS = 1300L
private const val COOLDOWN_MS = 2800L
private val Success = Color(0xFF34C759)

/** Estado de la detección en vivo y lógica de captura automática. */
private class LiveDetection {
    var quad by mutableStateOf<Quad?>(null)
    var lastQuad by mutableStateOf<Quad?>(null)
    var stableSince by mutableLongStateOf(0L)
    var progress by mutableFloatStateOf(0f)
    var lastCapture = 0L

    fun update(q: Quad?) {
        val now = SystemClock.elapsedRealtime()
        val prev = quad
        if (q != null && prev != null && maxDelta(q, prev) < 0.022f) {
            if (stableSince == 0L) stableSince = now
        } else {
            stableSince = if (q != null) now else 0L
        }
        quad = q
        if (q != null) lastQuad = q
    }

    private fun maxDelta(a: Quad, b: Quad): Float =
        a.points.zip(b.points).maxOf { (p, r) -> max(abs(p.x - r.x), abs(p.y - r.y)) }
}

/** Analiza los fotogramas de la cámara (canal Y en gris) para encontrar la hoja. */
private class DocAnalyzer(private val onResult: (Quad?) -> Unit) : ImageAnalysis.Analyzer {
    private var last = 0L
    private val main = Handler(Looper.getMainLooper())

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - last < 110) return
            last = now
            val plane = image.planes[0]
            val buf = plane.buffer
            val w = image.width
            val h = image.height
            val rowStride = plane.rowStride
            val bytes = ByteArray(w * h)
            if (rowStride == w) {
                buf.rewind(); buf.get(bytes, 0, w * h)
            } else {
                for (row in 0 until h) {
                    buf.position(row * rowStride)
                    buf.get(bytes, row * w, w)
                }
            }
            val mat = Mat(h, w, CvType.CV_8UC1)
            mat.put(0, 0, bytes)
            val rotated = Mat()
            when (image.imageInfo.rotationDegrees) {
                90 -> Core.rotate(mat, rotated, Core.ROTATE_90_CLOCKWISE)
                180 -> Core.rotate(mat, rotated, Core.ROTATE_180)
                270 -> Core.rotate(mat, rotated, Core.ROTATE_90_COUNTERCLOCKWISE)
                else -> mat.copyTo(rotated)
            }
            mat.release()
            val q = DocumentDetector.detectGray(rotated)
            rotated.release()
            main.post { onResult(q) }
        } catch (_: Throwable) {
            main.post { onResult(null) }
        } finally {
            image.close()
        }
    }
}

@Composable
fun CameraScreen(vm: AppViewModel, screen: Screen.Camera) {
    CompositionLocalProvider(LocalGlass provides CameraPalette) { CameraContent(vm, screen) }
}

@Composable
private fun CameraContent(vm: AppViewModel, screen: Screen.Camera) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val p = LocalGlass.current

    var hasPermission by remember { mutableStateOf(hasCameraPermission(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it; asked = true
    }
    LaunchedEffect(Unit) { if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA) }

    val haze = remember { HazeState() }
    val live = remember { LiveDetection() }
    var torch by remember { mutableStateOf(false) }
    var autoCapture by rememberSaveable { mutableStateOf(true) }
    var batch by rememberSaveable { mutableStateOf(screen.targetDocId != null) }
    val captured = remember { mutableStateListOf<File>() }
    var capturing by remember { mutableStateOf(false) }
    var handedOff by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
            )
            .build()
    }
    val analysisExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            // TextureView: permite que el cristal desenfoque la imagen de la cámara.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) {
            handedOff = true
            vm.importUris(uris, screen.targetDocId)
        }
    }

    fun finishBatch() {
        if (captured.isEmpty()) return
        handedOff = true
        vm.importCaptured(captured.toList(), screen.targetDocId)
    }

    fun takePhoto() {
        if (capturing || handedOff) return
        capturing = true
        live.lastCapture = SystemClock.elapsedRealtime()
        live.stableSince = 0L
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { flash.snapTo(0.85f); flash.animateTo(0f, tween(420)) }
        val dir = File(context.cacheDir, "capture").apply { mkdirs() }
        val file = File(dir, "cap_${System.currentTimeMillis()}.jpg")
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    capturing = false
                    if (batch) captured.add(file) else {
                        handedOff = true
                        vm.importCaptured(listOf(file), screen.targetDocId)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    vm.toast("No se pudo hacer la foto")
                }
            },
        )
    }

    // Vincula la cámara
    DisposableEffect(hasPermission) {
        var provider: ProcessCameraProvider? = null
        if (hasPermission) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val prov = future.get()
                    provider = prov
                    val rs43 = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
                    val preview = Preview.Builder().setResolutionSelector(rs43).build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                                .setResolutionStrategy(
                                    ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                                ).build()
                        )
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor, DocAnalyzer { q -> live.update(q) })
                    prov.unbindAll()
                    camera = prov.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, analysis)
                }.onFailure { vm.toast("No se pudo abrir la cámara") }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            runCatching { provider?.unbindAll() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
            if (!handedOff) captured.forEach { it.delete() }
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    // Captura automática cuando la hoja está quieta
    LaunchedEffect(autoCapture, hasPermission) {
        while (autoCapture && hasPermission) {
            val now = SystemClock.elapsedRealtime()
            val since = live.stableSince
            val q = live.quad
            val ready = q != null && q.area() >= 0.2f && q.isRoughlyRectangular() && since > 0 && now - live.lastCapture > COOLDOWN_MS && !capturing && !handedOff
            live.progress = if (ready) ((now - since).toFloat() / STABLE_MS).coerceIn(0f, 1f) else 0f
            if (ready && now - since >= STABLE_MS) takePhoto()
            delay(50)
        }
        live.progress = 0f
    }

    CompositionLocalProvider(LocalHaze provides haze) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                Box(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp)
                        .fillMaxWidth().aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(28.dp))
                ) {
                    if (hasPermission) {
                        AndroidView({ previewView }, Modifier.fillMaxSize())
                        QuadOverlay(live)
                    }
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
                }
            }

            if (!hasPermission) {
                PermissionCard(
                    Modifier.align(Alignment.Center).padding(28.dp),
                    permanentlyDenied = asked,
                    onRequest = {
                        if (asked) {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } else permLauncher.launch(Manifest.permission.CAMERA)
                    },
                )
                LaunchedEffect(Unit) {
                    // Al volver de Ajustes comprobamos de nuevo.
                    while (!hasPermission) { delay(800); hasPermission = hasCameraPermission(context) }
                }
            }

            // ---------- Barra superior
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.Rounded.Close, "Cerrar", onClick = { vm.back() })
                Spacer(Modifier.weight(1f))
                GlassPill(
                    if (autoCapture) "Auto" else "Manual",
                    onClick = { autoCapture = !autoCapture },
                    icon = Icons.Rounded.AutoMode,
                    selected = autoCapture,
                    height = 42.dp,
                )
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Flash",
                    onClick = { torch = !torch },
                    iconTint = if (torch) Color(0xFFFFD60A) else p.text,
                )
            }

            // ---------- Controles inferiores
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Indicación
                val hint = when {
                    !hasPermission -> null
                    capturing -> "Capturando…"
                    live.quad == null -> "Buscando documento…"
                    autoCapture && live.progress > 0f -> "No te muevas…"
                    else -> "Documento detectado"
                }
                AnimatedContent(hint, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "hint") { h ->
                    if (h != null) {
                        Text(
                            h, color = Color.White, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.glass(RoundedCornerShape(16.dp), elevation = 0.dp).padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    } else Spacer(Modifier.height(30.dp))
                }
                Spacer(Modifier.height(14.dp))
                // Selector de modo
                Row(
                    Modifier.glass(RoundedCornerShape(20.dp), elevation = 0.dp).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ModeChip("Una página", !batch) { batch = false }
                    ModeChip("Varias páginas", batch) { batch = true }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Izquierda: galería o miniatura del lote
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        if (captured.isEmpty()) {
                            GlassIconButton(Icons.Rounded.PhotoLibrary, "Galería", size = 56.dp, onClick = {
                                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                        } else {
                            val thumb = rememberFileImage(captured.last(), 200)
                            Box(
                                Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color.DarkGray)
                                    .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                            ) {
                                if (thumb != null) Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape).background(p.accent),
                                contentAlignment = Alignment.Center,
                            ) { Text("${captured.size}", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Shutter(progress = live.progress, enabled = hasPermission && !capturing) { takePhoto() }
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        if (captured.isNotEmpty()) {
                            GlassIconButton(
                                Icons.Rounded.Check, "Listo", size = 56.dp, onClick = { finishBatch() },
                                tint = p.accent.copy(alpha = 0.55f), iconTint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun ModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color(0xFFFFD60A) else Color.White.copy(alpha = 0.8f),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .pressable(onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun Shutter(progress: Float, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalGlass.current
    val anim by animateFloatAsState(progress, spring(), label = "progress")
    Box(Modifier.size(84.dp).pressable(onClick, enabled, 0.88f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White, radius = size.minDimension / 2 - 3.dp.toPx(), style = Stroke(4.dp.toPx()))
            if (anim > 0.01f) {
                drawArc(
                    Success, -90f, 360f * anim, false,
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
                )
            }
        }
        Box(Modifier.size(66.dp).clip(CircleShape).background(if (enabled) Color.White else Color.White.copy(alpha = 0.5f)))
        Box(Modifier.size(66.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.08f)))
    }
}

/** Dibuja el contorno detectado con una animación suave. */
@Composable
private fun QuadOverlay(live: LiveDetection) {
    val q = live.lastQuad
    val visible by animateFloatAsState(if (live.quad != null) 1f else 0f, tween(250), label = "vis")
    val pts = (q ?: Quad.FULL).points
    val xs = pts.map { animateFloatAsState(it.x, spring(stiffness = 500f), label = "x").value }
    val ys = pts.map { animateFloatAsState(it.y, spring(stiffness = 500f), label = "y").value }
    val ready = live.progress > 0f
    val color = if (ready) Success else Color(0xFF4C8DFF)
    if (q == null) return
    Canvas(Modifier.fillMaxSize()) {
        val path = Path().apply {
            moveTo(xs[0] * size.width, ys[0] * size.height)
            for (i in 1..3) lineTo(xs[i] * size.width, ys[i] * size.height)
            close()
        }
        drawPath(path, color.copy(alpha = 0.22f * visible))
        drawPath(path, color.copy(alpha = visible), style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        for (i in 0..3) {
            val c = Offset(xs[i] * size.width, ys[i] * size.height)
            drawCircle(Color.White.copy(alpha = visible), 7.dp.toPx(), c)
            drawCircle(color.copy(alpha = visible), 7.dp.toPx(), c, style = Stroke(2.5.dp.toPx()))
        }
    }
}

@Composable
private fun PermissionCard(modifier: Modifier, permanentlyDenied: Boolean, onRequest: () -> Unit) {
    val p = LocalGlass.current
    GlassPanel(modifier, RoundedCornerShape(30.dp)) {
        Column(Modifier.padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.NoPhotography, null, tint = p.text, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(14.dp))
            Text("Necesito acceso a la cámara", style = MaterialTheme.typography.headlineSmall, color = p.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Para escanear documentos con la cámara. Las fotos se procesan en tu móvil y no salen de él.",
                style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            AccentButton(if (permanentlyDenied) "Abrir ajustes" else "Permitir cámara", onRequest)
        }
    }
}

@Suppress("unused")
private fun Pt.toOffset(w: Float, h: Float) = Offset(x * w, y * h)
