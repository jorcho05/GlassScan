package com.glassscan.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassscan.app.data.Page
import com.glassscan.app.data.PdfMargin
import com.glassscan.app.data.PdfPageSize
import com.glassscan.app.data.PdfQuality
import com.glassscan.app.data.ScanDoc
import com.glassscan.app.data.ScanFilter
import com.glassscan.app.ui.AppViewModel
import com.glassscan.app.ui.AppViewModel.ExportAction
import com.glassscan.app.ui.Screen
import com.glassscan.app.ui.glass.AccentButton
import com.glassscan.app.ui.glass.GlassIconButton
import com.glassscan.app.ui.glass.GlassPill
import com.glassscan.app.ui.glass.GlassSegmented
import com.glassscan.app.ui.glass.GlassSheet
import com.glassscan.app.ui.glass.LiquidBackground
import com.glassscan.app.ui.glass.LocalHaze
import com.glassscan.app.ui.glass.SheetAction
import com.glassscan.app.ui.glass.glass
import com.glassscan.app.ui.glass.pressable
import com.glassscan.app.ui.rememberFileImage
import com.glassscan.app.ui.theme.LocalGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun EditorScreen(vm: AppViewModel, screen: Screen.Editor) {
    val p = LocalGlass.current
    val haze = remember { HazeState() }
    val docs by vm.docs.collectAsStateWithLifecycle()
    val doc = docs[screen.docId]

    if (doc == null || doc.pages.isEmpty()) {
        LaunchedEffect(Unit) { vm.back() }
        return
    }

    val pager = rememberPagerState(initialPage = screen.initialPage.coerceIn(0, doc.pages.lastIndex)) { doc.pages.size }
    LaunchedEffect(screen.initialPage) {
        if (screen.initialPage in doc.pages.indices) pager.animateScrollToPage(screen.initialPage)
    }
    val idx = pager.currentPage.coerceIn(0, doc.pages.lastIndex)
    val page = doc.pages[idx]

    val scope = rememberCoroutineScope()
    var showExport by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris, doc.id)
    }

    LaunchedEffect(page.id, page.warped) { vm.loadFilterPreviews(doc.id, page) }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(LocalHaze provides haze) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                LiquidBackground()
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = 34.dp),
                    pageSpacing = 18.dp,
                    key = { doc.pages.getOrNull(it)?.id ?: it },
                    modifier = Modifier.fillMaxSize().padding(top = top + 74.dp, bottom = bottom + 236.dp),
                ) { i ->
                    val pg = doc.pages.getOrNull(i) ?: return@HorizontalPager
                    val offset = ((pager.currentPage - i) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    PageView(
                        vm, doc.id, pg,
                        Modifier.graphicsLayer {
                            val s = 1f - 0.08f * offset
                            scaleX = s; scaleY = s; alpha = 1f - 0.35f * offset
                        },
                    )
                }
            }

            // ---------- Barra superior
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás", onClick = { vm.back() })
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier.weight(1f).pressable({ renaming = true }, pressedScale = 0.97f)
                        .glass(RoundedCornerShape(23.dp), elevation = 10.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(doc.name, style = MaterialTheme.typography.titleSmall, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (doc.pages.size == 1) "1 página" else "Página ${idx + 1} de ${doc.pages.size}",
                        style = MaterialTheme.typography.labelSmall, color = p.textSecondary,
                    )
                }
                Spacer(Modifier.width(10.dp))
                AccentButton("PDF", { showExport = true }, icon = Icons.Rounded.PictureAsPdf, height = 46.dp)
            }

            // ---------- Panel inferior: filtros + herramientas
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                    .glass(RoundedCornerShape(32.dp), elevation = 20.dp)
                    .padding(vertical = 12.dp),
            ) {
                val previews = vm.previewKey(page)?.let { vm.filterPreviews[it] }.orEmpty()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(ScanFilter.entries) { f ->
                        FilterThumb(f, previews[f], selected = page.filter == f) { vm.setFilter(doc.id, page.id, f) }
                    }
                    if (doc.pages.size > 1) item {
                        Box(Modifier.height(84.dp), contentAlignment = Alignment.Center) {
                            GlassPill("Aplicar a todas", { vm.applyFilterToAll(doc.id, page.filter) })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(1.dp).background(p.text.copy(alpha = 0.08f)))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ToolButton(Icons.Rounded.Crop, "Recortar") { vm.recrop(doc.id, page.id) }
                    ToolButton(Icons.Rounded.RotateRight, "Girar") { vm.rotatePage(doc.id, page.id, 90) }
                    ToolButton(Icons.Rounded.AddAPhoto, "Añadir") { showAdd = true }
                    ToolButton(Icons.Rounded.DeleteOutline, "Eliminar") { confirmDelete = true }
                    ToolButton(Icons.Rounded.MoreHoriz, "Más") { showMore = true }
                }
            }

            // ---------- Hojas
            ExportSheet(vm, doc, showExport) { showExport = false }

            GlassSheet(showAdd, { showAdd = false }) {
                Text("Añadir páginas", style = MaterialTheme.typography.headlineSmall, color = p.text, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(8.dp))
                SheetAction(Icons.Rounded.CameraAlt, "Escanear con la cámara", {
                    showAdd = false; vm.push(Screen.Camera(doc.id))
                })
                SheetAction(Icons.Rounded.PhotoLibrary, "Elegir de la galería", {
                    showAdd = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
            }

            GlassSheet(showMore, { showMore = false }) {
                Text("Más opciones", style = MaterialTheme.typography.headlineSmall, color = p.text, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(8.dp))
                if (doc.pages.size > 1) {
                    if (idx > 0) SheetAction(Icons.AutoMirrored.Rounded.ArrowBack, "Mover página a la izquierda", {
                        vm.movePage(doc.id, page.id, -1); showMore = false
                        scope.launch { delay(180); pager.animateScrollToPage(idx - 1) }
                    })
                    if (idx < doc.pages.lastIndex) SheetAction(Icons.AutoMirrored.Rounded.ArrowForward, "Mover página a la derecha", {
                        vm.movePage(doc.id, page.id, 1); showMore = false
                        scope.launch { delay(180); pager.animateScrollToPage(idx + 1) }
                    })
                }
                SheetAction(Icons.Rounded.DriveFileRenameOutline, "Renombrar documento", { showMore = false; renaming = true })
                SheetAction(Icons.Rounded.Image, "Guardar páginas como JPG", { showMore = false; vm.export(doc.id, ExportAction.SAVE_IMAGES) },
                    subtitle = "En Imágenes/GlassScan")
                SheetAction(Icons.Rounded.Share, "Compartir como imágenes", { showMore = false; vm.export(doc.id, ExportAction.SHARE_IMAGES) })
            }

            RenameSheet(if (renaming) doc.name else null, { renaming = false }) { vm.rename(doc.id, it); renaming = false }

            ConfirmDeleteSheet(
                if (confirmDelete) (if (doc.pages.size > 1) "¿Eliminar esta página?" else "¿Eliminar el documento?") else null,
                if (doc.pages.size > 1) "Se quitará la página ${idx + 1} del documento." else "Es la única página: se borrará el documento completo.",
                onDismiss = { confirmDelete = false },
            ) { confirmDelete = false; vm.deletePage(doc.id, page.id) }
        }
    }
}

@Composable
private fun PageView(vm: AppViewModel, docId: String, page: Page, modifier: Modifier) {
    val p = LocalGlass.current
    LaunchedEffect(page.id, page.processed) { vm.ensureProcessed(docId, page) }
    val img = rememberFileImage(vm.pageFile(docId, page.processed), 1800)
    val busy = vm.processing[page.id] == true
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Crossfade(img, label = "page") { bmp ->
            if (bmp != null) {
                val ratio = bmp.width.toFloat() / bmp.height
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        bmp, null, contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .then(Modifier.aspectRatioSafe(ratio))
                            .shadow(18.dp, RoundedCornerShape(6.dp), ambientColor = p.paperShadow, spotColor = p.paperShadow)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White),
                    )
                }
            } else Box(Modifier.fillMaxSize())
        }
        if (busy || img == null) {
            Box(
                Modifier.size(64.dp).glass(RoundedCornerShape(32.dp), elevation = 0.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(color = p.accent, strokeWidth = 3.dp, modifier = Modifier.size(30.dp)) }
        }
    }
}

private fun Modifier.aspectRatioSafe(ratio: Float): Modifier =
    if (ratio.isFinite() && ratio > 0f) this.aspectRatio(ratio) else this

@Composable
private fun FilterThumb(filter: ScanFilter, preview: androidx.compose.ui.graphics.ImageBitmap?, selected: Boolean, onClick: () -> Unit) {
    val p = LocalGlass.current
    val border by animateFloatAsState(if (selected) 1f else 0f, label = "sel")
    Column(Modifier.pressable(onClick).widthIn(min = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(width = 56.dp, height = 64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .border(
                    (1 + 2 * border).dp,
                    if (selected) Brush.linearGradient(listOf(p.accent, p.accent2)) else Brush.linearGradient(listOf(p.text.copy(alpha = 0.12f), p.text.copy(alpha = 0.12f))),
                    RoundedCornerShape(14.dp),
                ),
        ) {
            if (preview != null) Image(preview, filter.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(5.dp))
        Text(
            filter.label, style = MaterialTheme.typography.labelSmall,
            color = if (selected) p.accent else p.textSecondary, maxLines = 1,
        )
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalGlass.current
    Column(
        Modifier.pressable(onClick).width(64.dp).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = p.text, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, maxLines = 1)
    }
}

@Composable
private fun ExportSheet(vm: AppViewModel, doc: ScanDoc, visible: Boolean, onDismiss: () -> Unit) {
    val p = LocalGlass.current
    val o = vm.pdfOptions
    GlassSheet(visible, onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Exportar", style = MaterialTheme.typography.headlineSmall, color = p.text, modifier = Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(p.accent.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Verified, null, tint = p.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sin marca de agua", style = MaterialTheme.typography.labelSmall, color = p.accent)
            }
        }
        Text(
            "${doc.pages.size} ${if (doc.pages.size == 1) "página" else "páginas"} · cada foto se encaja centrada en su hoja",
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        )
        Spacer(Modifier.height(16.dp))
        OptionLabel("Tamaño de página")
        GlassSegmented(PdfPageSize.entries, o.size, { it.label }, { vm.updatePdfOptions(o.copy(size = it)) })
        if (o.size == PdfPageSize.FIT) {
            Text("La hoja toma exactamente la forma del documento escaneado.", style = MaterialTheme.typography.bodySmall,
                color = p.textSecondary, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
        OptionLabel("Márgenes")
        GlassSegmented(PdfMargin.entries, o.margin, { it.label }, { vm.updatePdfOptions(o.copy(margin = it)) })
        Spacer(Modifier.height(12.dp))
        OptionLabel("Calidad")
        GlassSegmented(PdfQuality.entries, o.quality, { it.label }, { vm.updatePdfOptions(o.copy(quality = it)) })
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton("Guardar PDF", { onDismiss(); vm.export(doc.id, ExportAction.SAVE_PDF) }, Modifier.weight(1f), icon = Icons.Rounded.Download)
            GlassPill("Compartir", { onDismiss(); vm.export(doc.id, ExportAction.SHARE_PDF) }, Modifier.weight(1f), icon = Icons.Rounded.Share, height = 52.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Se guarda en Descargas/GlassScan",
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalGlass.current.textSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}

@Suppress("unused")
private val unusedIcon = Icons.Rounded.AddPhotoAlternate
