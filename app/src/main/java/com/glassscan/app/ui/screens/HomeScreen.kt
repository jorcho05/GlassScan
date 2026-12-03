package com.glassscan.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassscan.app.data.ScanDoc
import com.glassscan.app.ui.AppViewModel
import com.glassscan.app.ui.Screen
import com.glassscan.app.ui.glass.GlassIconButton
import com.glassscan.app.ui.glass.GlassPanel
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: AppViewModel) {
    val p = LocalGlass.current
    val haze = remember { HazeState() }
    val docsMap by vm.docs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var menuDoc by remember { mutableStateOf<ScanDoc?>(null) }
    var renameDoc by remember { mutableStateOf<ScanDoc?>(null) }
    var deleteDoc by remember { mutableStateOf<ScanDoc?>(null) }

    val docs = docsMap.values
        .filter { !it.draft && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
        .sortedByDescending { it.updatedAt }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris, null)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris, null)
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(LocalHaze provides haze) {
        Box(Modifier.fillMaxSize()) {
            // ---------- Contenido (se ve desenfocado a través del cristal)
            Box(Modifier.fillMaxSize().hazeSource(haze)) {
                LiquidBackground()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = top + 78.dp, bottom = bottom + 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(start = 4.dp, bottom = 2.dp)) {
                            Text("Documentos", style = MaterialTheme.typography.displaySmall, color = p.text)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Verified, null, tint = p.accent, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    when (docs.size) { 0 -> "Sin marcas de agua, nunca"; 1 -> "1 documento · sin marcas de agua"; else -> "${docs.size} documentos · sin marcas de agua" },
                                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                                )
                            }
                        }
                    }
                    items(docs, key = { it.id }) { doc ->
                        DocCard(vm, doc, onOpen = { vm.push(Screen.Editor(doc.id)) }, onMenu = { menuDoc = doc })
                    }
                }

                if (vm.loaded && docs.isEmpty()) {
                    // Dentro de la fuente de desenfoque no se puede usar hazeEffect: cristal "opaco".
                    CompositionLocalProvider(LocalHaze provides null) {
                        EmptyState(Modifier.align(Alignment.Center).padding(28.dp), searching = query.isNotBlank())
                    }
                }
            }

            // ---------- Barra superior de cristal
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(searching, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "search", modifier = Modifier.weight(1f)) { s ->
                    if (!s) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.height(46.dp).glass(RoundedCornerShape(23.dp), elevation = 10.dp).padding(start = 6.dp, end = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent2))),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.DocumentScanner, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
                                Spacer(Modifier.width(10.dp))
                                Text("GlassScan", style = MaterialTheme.typography.titleMedium, color = p.text)
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().height(46.dp).glass(RoundedCornerShape(23.dp), elevation = 10.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) Text("Buscar documentos", color = p.textSecondary, style = MaterialTheme.typography.bodyMedium)
                                BasicTextField(
                                    query, { query = it }, singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.text),
                                    cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Buscar",
                    onClick = { searching = !searching; if (!searching) query = "" },
                )
            }

            // ---------- Dock inferior de cristal
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp)
                    .height(84.dp)
                    .glass(RoundedCornerShape(42.dp), elevation = 22.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockItem(Icons.Rounded.PhotoLibrary, "Galería") {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.pressable({ vm.push(Screen.Camera(null)) }, pressedScale = 0.9f)
                        .size(66.dp)
                        .shadow(16.dp, CircleShape, ambientColor = p.accent, spotColor = p.accent)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(p.accent, p.accent2)))
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)))
                        .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.15f))), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CameraAlt, "Escanear con la cámara", tint = Color.White, modifier = Modifier.size(30.dp)) }
                Spacer(Modifier.width(6.dp))
                DockItem(Icons.Rounded.FolderOpen, "Archivos") { files.launch(arrayOf("image/*")) }
            }

            // ---------- Hojas
            GlassSheet(visible = menuDoc != null, onDismiss = { menuDoc = null }) {
                val d = menuDoc
                Text(d?.name ?: "", style = MaterialTheme.typography.titleMedium, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(8.dp))
                SheetAction(Icons.Rounded.Share, "Compartir PDF", { d?.let { vm.export(it.id, AppViewModel.ExportAction.SHARE_PDF) }; menuDoc = null })
                SheetAction(Icons.Rounded.Download, "Guardar PDF en Descargas", { d?.let { vm.export(it.id, AppViewModel.ExportAction.SAVE_PDF) }; menuDoc = null })
                SheetAction(Icons.Rounded.DriveFileRenameOutline, "Renombrar", { renameDoc = d; menuDoc = null })
                SheetAction(Icons.Rounded.DeleteOutline, "Eliminar", { deleteDoc = d; menuDoc = null }, destructive = true)
            }
            RenameSheet(renameDoc?.name, onDismiss = { renameDoc = null }) { name ->
                renameDoc?.let { vm.rename(it.id, name) }; renameDoc = null
            }
            ConfirmDeleteSheet(
                deleteDoc?.let { "¿Eliminar «${it.name}»?" },
                "Se borrarán todas sus páginas. Esta acción no se puede deshacer.",
                onDismiss = { deleteDoc = null },
            ) { deleteDoc?.let { vm.deleteDoc(it.id) }; deleteDoc = null }
        }
    }
}

@Composable
private fun DockItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalGlass.current
    Column(
        Modifier.pressable(onClick).width(84.dp).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = p.text, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
    }
}

private val dateFmt = SimpleDateFormat("d MMM yyyy · HH:mm", Locale("es", "ES"))

@Composable
private fun DocCard(vm: AppViewModel, doc: ScanDoc, onOpen: () -> Unit, onMenu: () -> Unit) {
    val p = LocalGlass.current
    val first = doc.pages.firstOrNull()
    val img = rememberFileImage(vm.pageFile(doc.id, first?.processed), 520)
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.pressable(onOpen, pressedScale = 0.95f, onLongClick = onMenu)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.76f)
                .shadow(14.dp, shape, ambientColor = p.paperShadow, spotColor = p.paperShadow)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, Color.White.copy(alpha = if (p.dark) 0.18f else 0.9f), shape),
        ) {
            if (img != null) {
                Image(img, doc.name, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Description, null, tint = Color(0xFFB8BFD0), modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
            // Contador de páginas
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) { Text("${doc.pages.size} pág.", color = Color.White, style = MaterialTheme.typography.labelSmall) }
            // Botón de opciones
            Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).pressable(onMenu)
                    .size(32.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.MoreHoriz, "Opciones", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(9.dp))
        Text(doc.name, style = MaterialTheme.typography.titleSmall, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp))
        Text(dateFmt.format(Date(doc.updatedAt)), style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun EmptyState(modifier: Modifier, searching: Boolean) {
    val p = LocalGlass.current
    GlassPanel(modifier, RoundedCornerShape(32.dp)) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent2))),
                contentAlignment = Alignment.Center,
            ) { Icon(if (searching) Icons.Rounded.Search else Icons.Rounded.DocumentScanner, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            Spacer(Modifier.height(18.dp))
            Text(
                if (searching) "Sin resultados" else "Escanea tu primer documento",
                style = MaterialTheme.typography.headlineSmall, color = p.text, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (searching) "Prueba con otro nombre." else "Pulsa la cámara o importa fotos de tu galería. Detectamos los bordes, enderezamos la hoja y creamos el PDF sin marcas de agua.",
                style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, textAlign = TextAlign.Center,
            )
        }
    }
}
