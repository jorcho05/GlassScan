package com.glassscan.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassscan.app.data.Pt
import com.glassscan.app.data.Quad
import com.glassscan.app.scan.DocumentDetector
import com.glassscan.app.ui.AppViewModel
import com.glassscan.app.ui.CropMode
import com.glassscan.app.ui.Screen
import com.glassscan.app.ui.glass.AccentButton
import com.glassscan.app.ui.glass.GlassIconButton
import com.glassscan.app.ui.glass.GlassPill
import com.glassscan.app.ui.glass.LiquidBackground
import com.glassscan.app.ui.glass.LocalHaze
import com.glassscan.app.ui.glass.glass
import com.glassscan.app.ui.rememberFileImage
import com.glassscan.app.ui.theme.CameraPalette
import com.glassscan.app.ui.theme.LocalGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun CropScreen(vm: AppViewModel, screen: Screen.Crop) {
    CompositionLocalProvider(LocalGlass provides CameraPalette) { CropContent(vm, screen) }
}

@Composable
private fun CropContent(vm: AppViewModel, screen: Screen.Crop) {
    val p = LocalGlass.current
    val haze = remember { HazeState() }
    val scope = rememberCoroutineScope()
    val docs by vm.docs.collectAsStateWithLifecycle()
    val doc = docs[screen.docId]
    val pages = screen.pageIds.mapNotNull { id -> doc?.pages?.firstOrNull { it.id == id } }
    val quads = remember(screen) { mutableStateMapOf<String, Quad>().apply { pages.forEach { put(it.id, it.quad) } } }
    var index by remember { mutableIntStateOf(0) }
    var detecting by remember { mutableStateOf(false) }

    if (pages.isEmpty()) return
    val page = pages[index.coerceIn(0, pages.lastIndex)]
    val quad = quads[page.id] ?: page.quad
    val image = rememberFileImage(vm.pageFile(screen.docId, page.original), 2048)
    val valid = quad.isConvex()
    val isLast = index >= pages.lastIndex

    CompositionLocalProvider(LocalHaze provides haze) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                LiquidBackground()
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 70.dp, bottom = 150.dp).navigationBarsPadding()) {
                    AnimatedContent(page.id to image, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "img",
                        contentKey = { it.first }, modifier = Modifier.weight(1f).fillMaxWidth()) { (pid, img) ->
                        if (img == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
                        } else {
                            QuadEditor(
                                img, quads[pid] ?: Quad.FULL,
                                onChange = { quads[pid] = it },
                            )
                        }
                    }
                }
            }

            // ---------- Barra superior
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.Rounded.Close, "Cancelar", onClick = { vm.cancelCrop(screen) })
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.glass(RoundedCornerShape(22.dp), elevation = 8.dp).padding(horizontal = 18.dp, vertical = 7.dp)) {
                    Text("Ajustar bordes", style = MaterialTheme.typography.titleSmall, color = p.text)
                    if (pages.size > 1) Text("Página ${index + 1} de ${pages.size}", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(46.dp))
            }

            // ---------- Controles inferiores
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                    .glass(RoundedCornerShape(32.dp), elevation = 20.dp).padding(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPill(if (detecting) "Detectando…" else "Auto", icon = Icons.Rounded.AutoFixHigh, onClick = {
                        val img = image ?: return@GlassPill
                        if (detecting) return@GlassPill
                        detecting = true
                        scope.launch {
                            val q = withContext(Dispatchers.Default) { runCatching { DocumentDetector.detect(img.asAndroidBitmap()) }.getOrNull() }
                            detecting = false
                            if (q != null) quads[page.id] = q else vm.toast("No se encontraron bordes: ajústalos a mano")
                        }
                    })
                    GlassPill("Todo", icon = Icons.Rounded.Fullscreen, onClick = { quads[page.id] = Quad.FULL })
                    Spacer(Modifier.weight(1f))
                    if (pages.size > 1) {
                        GlassIconButton(Icons.Rounded.ChevronLeft, "Anterior", { index = (index - 1).coerceAtLeast(0) }, size = 40.dp, enabled = index > 0)
                        GlassIconButton(Icons.Rounded.ChevronRight, "Siguiente", { index = (index + 1).coerceAtMost(pages.lastIndex) }, size = 40.dp, enabled = !isLast)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (!valid) {
                    Text("Las esquinas se cruzan: corrige la forma", color = p.danger, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
                }
                AccentButton(
                    text = when {
                        !isLast -> "Siguiente página"
                        screen.mode == CropMode.RECROP -> "Aplicar recorte"
                        else -> if (pages.size > 1) "Escanear ${pages.size} páginas" else "Escanear"
                    },
                    icon = if (isLast) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!valid) return@AccentButton
                        if (!isLast) index++ else {
                            val bad = pages.firstOrNull { !(quads[it.id] ?: it.quad).isConvex() }
                            if (bad != null) { index = pages.indexOf(bad); vm.toast("Revisa los bordes de esta página") }
                            else vm.finishCrop(screen, quads.toMap())
                        }
                    },
                )
            }
        }
    }
}

/** Editor del cuadrilátero: 4 esquinas + 4 bordes arrastrables y lupa de precisión. */
@Composable
private fun QuadEditor(image: ImageBitmap, quad: Quad, onChange: (Quad) -> Unit) {
    val density = LocalDensity.current
    val p = LocalGlass.current
    var active by remember { mutableIntStateOf(-1) }
    val current by androidx.compose.runtime.rememberUpdatedState(quad)
    val onChangeState by androidx.compose.runtime.rememberUpdatedState(onChange)

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val scale = min(maxW / image.width, maxH / image.height)
        val w = image.width * scale
        val h = image.height * scale
        val wDp = with(density) { w.toDp() }
        val hDp = with(density) { h.toDp() }
        val touchR = with(density) { 44.dp.toPx() }

        fun handles(q: Quad): List<Offset> {
            val c = q.points.map { Offset(it.x * w, it.y * h) }
            val mids = (0..3).map { (c[it] + c[(it + 1) % 4]) / 2f }
            return c + mids
        }

        Box(Modifier.size(wDp, hDp)) {
            Image(image, null, Modifier.fillMaxSize())
            Canvas(
                Modifier.fillMaxSize().pointerInput(w, h) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            val hs = handles(current)
                            var best = -1; var bestD = Float.MAX_VALUE
                            hs.forEachIndexed { i, o ->
                                // Prioridad a las esquinas frente a los bordes.
                                val d = (o - pos).getDistance() * (if (i < 4) 0.8f else 1f)
                                if (d < bestD) { bestD = d; best = i }
                            }
                            active = if (bestD <= touchR) best else -1
                        },
                        onDragEnd = { active = -1 },
                        onDragCancel = { active = -1 },
                        onDrag = { change, drag ->
                            val a = active
                            if (a < 0) return@detectDragGestures
                            change.consume()
                            val dx = drag.x / w; val dy = drag.y / h
                            fun mv(pt: Pt) = Pt((pt.x + dx).coerceIn(0f, 1f), (pt.y + dy).coerceIn(0f, 1f))
                            val q = current
                            val nq = if (a < 4) q.with(a, mv(q.points[a])) else {
                                val i = a - 4; val j = (i + 1) % 4
                                q.with(i, mv(q.points[i])).let { it.with(j, mv(it.points[j])) }
                            }
                            onChangeState(nq)
                        },
                    )
                }
            ) {
                val valid = current.isConvex()
                val color = if (valid) p.accent else p.danger
                val hs = handles(current)
                val path = Path().apply {
                    moveTo(hs[0].x, hs[0].y); lineTo(hs[1].x, hs[1].y); lineTo(hs[2].x, hs[2].y); lineTo(hs[3].x, hs[3].y); close()
                }
                // Oscurece lo que queda fuera de la hoja
                val outside = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addPath(path)
                }
                drawPath(outside, Color.Black.copy(alpha = 0.5f))
                drawPath(path, color.copy(alpha = 0.12f))
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
                hs.forEachIndexed { i, o ->
                    val isActive = i == active
                    if (i < 4) {
                        val r = (if (isActive) 15 else 12).dp.toPx()
                        drawCircle(Color.Black.copy(alpha = 0.25f), r + 2.dp.toPx(), o)
                        drawCircle(Color.White, r, o)
                        drawCircle(color, r, o, style = Stroke(3.dp.toPx()))
                    } else {
                        // Asa de borde en forma de píldora orientada según el lado
                        val a = hs[i - 4]; val b = hs[(i - 3) % 4]
                        val len = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1f)
                        val ux = (b.x - a.x) / len; val uy = (b.y - a.y) / len
                        val half = 13.dp.toPx()
                        drawLine(Color.Black.copy(alpha = 0.25f), o - Offset(ux, uy) * half, o + Offset(ux, uy) * half, 9.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Color.White, o - Offset(ux, uy) * half, o + Offset(ux, uy) * half, 6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                if (active in 0..3) drawLoupe(image, hs[active], path, color)
            }
        }
    }
}

/** Lupa circular que amplía la zona bajo el dedo para colocar la esquina con precisión. */
private fun DrawScope.drawLoupe(image: ImageBitmap, center: Offset, quadPath: Path, color: Color) {
    val r = 58.dp.toPx()
    val zoom = 2.6f
    val margin = 6.dp.toPx()
    val lc = Offset(
        if (center.x < size.width / 2) size.width - r - margin else r + margin,
        if (center.y < r * 2.6f) size.height - r - margin else r + margin,
    )
    val circle = Path().apply { addOval(Rect(lc, r)) }
    drawCircle(Color.Black.copy(alpha = 0.35f), r + 4.dp.toPx(), lc + Offset(0f, 2.dp.toPx()))
    clipPath(circle, ClipOp.Intersect) {
        drawRect(Color.Black, topLeft = lc - Offset(r, r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
        withTransform({
            translate(lc.x - center.x * zoom, lc.y - center.y * zoom)
            scale(zoom, zoom, pivot = Offset.Zero)
        }) {
            drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            drawPath(quadPath, color, style = Stroke(2.dp.toPx() / zoom))
        }
        val c = 9.dp.toPx()
        drawLine(Color.White, lc - Offset(c, 0f), lc + Offset(c, 0f), 1.5.dp.toPx())
        drawLine(Color.White, lc - Offset(0f, c), lc + Offset(0f, c), 1.5.dp.toPx())
    }
    drawCircle(Color.White, r, lc, style = Stroke(3.dp.toPx()))
}
