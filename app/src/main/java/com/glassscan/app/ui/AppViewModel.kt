package com.glassscan.app.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glassscan.app.data.DocumentRepository
import com.glassscan.app.data.Page
import com.glassscan.app.data.PdfMargin
import com.glassscan.app.data.PdfOptions
import com.glassscan.app.data.PdfPageSize
import com.glassscan.app.data.PdfQuality
import com.glassscan.app.data.Quad
import com.glassscan.app.data.ScanDoc
import com.glassscan.app.data.ScanFilter
import com.glassscan.app.scan.DocumentDetector
import com.glassscan.app.scan.Exporter
import com.glassscan.app.scan.ImageIO
import com.glassscan.app.scan.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

sealed interface Screen {
    data object Home : Screen
    data class Camera(val targetDocId: String?) : Screen
    data class Crop(val docId: String, val pageIds: List<String>, val mode: CropMode) : Screen
    data class Editor(val docId: String, val initialPage: Int = 0) : Screen
}

enum class CropMode { NEW_DOC, ADD_PAGES, RECROP }

data class UiMessage(val text: String, val actionLabel: String? = null, val action: (() -> Unit)? = null) {
    val id: Long = System.nanoTime()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication()
    val repo = DocumentRepository(app)
    val docs = repo.docs

    val stack = mutableStateListOf<Screen>(Screen.Home)
    var loaded by mutableStateOf(false); private set
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<UiMessage?>(null)
    val processing = mutableStateMapOf<String, Boolean>()
    val filterPreviews = mutableStateMapOf<String, Map<ScanFilter, ImageBitmap>>()

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var pdfOptions by mutableStateOf(loadOptions()); private set

    /** Todas las modificaciones de documentos pasan por aquí para evitar condiciones de carrera. */
    private val editLock = Mutex()
    /** Limita el procesado pesado de imágenes a uno a la vez (memoria). */
    private val heavyLock = Mutex()

    init {
        viewModelScope.launch {
            repo.loadAll()
            loaded = true
        }
    }

    // ------------------------------------------------------------------ Navegación

    val current: Screen get() = stack.last()

    fun push(s: Screen) { stack.add(s) }

    fun back(): Boolean {
        val top = stack.lastOrNull()
        if (top is Screen.Crop) { cancelCrop(top); return true }
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    private fun replaceTop(s: Screen) {
        if (stack.isEmpty()) stack.add(s) else stack[stack.lastIndex] = s
    }

    private fun popTo(predicate: (Screen) -> Boolean) {
        while (stack.size > 1 && !predicate(stack.last())) stack.removeAt(stack.lastIndex)
    }

    fun toast(text: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        message = UiMessage(text, actionLabel, action)
    }

    private fun launchIntent(intent: Intent) {
        runCatching { ctx.startActivity(intent) }.onFailure { toast("No hay ninguna app para abrir esto") }
    }

    // ------------------------------------------------------------------ Importación

    fun importCaptured(files: List<File>, targetDocId: String?) {
        importAll(files.map { f -> { f.takeIf { it.exists() }?.inputStream() } }, targetDocId) {
            files.forEach { it.delete() }
        }
    }

    fun importUris(uris: List<Uri>, targetDocId: String?) {
        importAll(uris.map { u -> { runCatching { ctx.contentResolver.openInputStream(u) }.getOrNull() } }, targetDocId) {}
    }

    private fun importAll(sources: List<() -> InputStream?>, targetDocId: String?, cleanup: () -> Unit) {
        if (sources.isEmpty()) return
        viewModelScope.launch {
            busy = "Preparando imágenes…"
            editLock.withLock {
                val base = targetDocId?.let { repo.get(it) } ?: repo.newDoc()
                val newPages = withContext(Dispatchers.Default) {
                    sources.mapIndexedNotNull { i, open ->
                        busy = if (sources.size > 1) "Detectando bordes ${i + 1}/${sources.size}…" else "Detectando bordes…"
                        val id = DocumentRepository.newId()
                        val name = "orig_$id.jpg"
                        val dest = repo.file(base.id, name)
                        val ok = runCatching { ImageIO.importNormalized(open, dest) }.getOrDefault(false)
                        if (!ok) { dest.delete(); return@mapIndexedNotNull null }
                        val preview = ImageIO.decode(dest, 1200)
                        val quad = preview?.let { runCatching { DocumentDetector.detect(it) }.getOrNull() } ?: Quad.FULL
                        preview?.recycle()
                        Page(id = id, original = name, quad = quad, filter = defaultFilter())
                    }
                }
                cleanup()
                if (newPages.isEmpty()) {
                    if (targetDocId == null) repo.delete(base.id)
                    busy = null
                    toast("No se pudo leer ninguna imagen")
                    return@launch
                }
                val doc = base.copy(pages = base.pages + newPages, updatedAt = System.currentTimeMillis())
                repo.save(doc)
                val mode = if (targetDocId == null) CropMode.NEW_DOC else CropMode.ADD_PAGES
                val crop = Screen.Crop(doc.id, newPages.map { it.id }, mode)
                if (current is Screen.Camera) replaceTop(crop) else push(crop)
            }
            busy = null
        }
    }

    private fun defaultFilter(): ScanFilter =
        runCatching { ScanFilter.valueOf(prefs.getString("filter", ScanFilter.ENHANCED.name)!!) }
            .getOrDefault(ScanFilter.ENHANCED)

    // ------------------------------------------------------------------ Recorte

    fun finishCrop(screen: Screen.Crop, quads: Map<String, Quad>) {
        viewModelScope.launch {
            editLock.withLock {
                var doc = repo.get(screen.docId) ?: return@launch
                doc = doc.copy(
                    draft = false,
                    pages = doc.pages.map { p -> quads[p.id]?.let { q -> p.copy(quad = q) } ?: p },
                )
                screen.pageIds.forEachIndexed { i, pid ->
                    busy = if (screen.pageIds.size > 1) "Escaneando página ${i + 1}/${screen.pageIds.size}…" else "Escaneando…"
                    val page = doc.pages.firstOrNull { it.id == pid } ?: return@forEachIndexed
                    val done = processPage(doc.id, page)
                    doc = doc.copy(pages = doc.pages.map { if (it.id == pid) done else it })
                }
                doc = doc.copy(updatedAt = System.currentTimeMillis())
                repo.save(doc)
                busy = null
                val firstIdx = doc.pages.indexOfFirst { it.id == screen.pageIds.firstOrNull() }.coerceAtLeast(0)
                when (screen.mode) {
                    CropMode.NEW_DOC -> replaceTop(Screen.Editor(doc.id, 0))
                    CropMode.ADD_PAGES, CropMode.RECROP -> {
                        stack.removeAt(stack.lastIndex)
                        popTo { it is Screen.Editor && it.docId == doc.id || it is Screen.Home }
                        val top = current
                        if (top is Screen.Editor && top.docId == doc.id) replaceTop(top.copy(initialPage = firstIdx))
                        else push(Screen.Editor(doc.id, firstIdx))
                    }
                }
            }
        }
    }

    fun cancelCrop(screen: Screen.Crop) {
        viewModelScope.launch {
            editLock.withLock {
                val doc = repo.get(screen.docId)
                when (screen.mode) {
                    CropMode.NEW_DOC -> repo.delete(screen.docId)
                    CropMode.ADD_PAGES -> if (doc != null) {
                        val removed = doc.pages.filter { it.id in screen.pageIds }
                        removed.forEach { repo.deleteFiles(doc.id, listOf(it.original, it.warped, it.processed)) }
                        repo.save(doc.copy(pages = doc.pages.filter { it.id !in screen.pageIds }))
                    }
                    CropMode.RECROP -> Unit
                }
            }
            if (stack.lastOrNull() == screen) stack.removeAt(stack.lastIndex)
        }
    }

    // ------------------------------------------------------------------ Procesado

    /** Recorta, rota y filtra una página. Reutiliza la imagen recortada si no ha cambiado. */
    private suspend fun processPage(docId: String, page: Page): Page = heavyLock.withLock {
        processing[page.id] = true
        try {
            withContext(Dispatchers.Default) {
                val key = page.currentWarpKey()
                val stamp = System.currentTimeMillis().toString(36)
                var warpedName = page.warped
                val cached = page.warped?.let { repo.file(docId, it) }
                val warped: Bitmap = if (page.warpKey == key && cached?.exists() == true) {
                    ImageIO.decode(cached, ImageProcessor.OUTPUT_MAX) ?: return@withContext page
                } else {
                    val orig = ImageIO.decode(repo.file(docId, page.original), ImageIO.ORIGINAL_MAX) ?: return@withContext page
                    val w = ImageProcessor.warp(orig, page.quad)
                    orig.recycle()
                    val r = ImageProcessor.rotate(w, page.rotation)
                    if (r !== w) w.recycle()
                    val newName = "warp_${page.id}_$stamp.jpg"
                    ImageIO.saveJpeg(r, repo.file(docId, newName), 95)
                    page.warped?.let { repo.file(docId, it).delete() }
                    warpedName = newName
                    r
                }
                val filtered = ImageProcessor.applyFilter(warped, page.filter)
                warped.recycle()
                val procName = "proc_${page.id}_$stamp.jpg"
                ImageIO.saveJpeg(filtered, repo.file(docId, procName), 92)
                filtered.recycle()
                page.processed?.let { if (it != procName) repo.file(docId, it).delete() }
                page.copy(warped = warpedName, warpKey = key, processed = procName)
            }
        } catch (t: Throwable) {
            toast("Error al procesar la página: ${t.message ?: t.javaClass.simpleName}")
            page
        } finally {
            processing.remove(page.id)
        }
    }

    private fun mutatePage(docId: String, pageId: String, block: suspend (ScanDoc, Page) -> Page) {
        viewModelScope.launch {
            try {
                editLock.withLock {
                    val doc = repo.get(docId) ?: return@launch
                    val page = doc.pages.firstOrNull { it.id == pageId } ?: return@launch
                    val updated = block(doc, page)
                    val fresh = repo.get(docId) ?: return@launch
                    repo.save(fresh.copy(pages = fresh.pages.map { if (it.id == pageId) updated else it }, updatedAt = System.currentTimeMillis()))
                }
            } finally {
                processing.remove(pageId)
            }
        }
    }

    /** Se llama al mostrar una página sin imagen final (p. ej. si la app se cerró a mitad). */
    fun ensureProcessed(docId: String, page: Page) {
        val missing = page.processed == null || !repo.file(docId, page.processed).exists()
        if (missing && processing[page.id] != true) {
            processing[page.id] = true
            mutatePage(docId, page.id) { d, p -> processPage(d.id, p) }
        }
    }

    fun setFilter(docId: String, pageId: String, filter: ScanFilter) {
        prefs.edit().putString("filter", filter.name).apply()
        processing[pageId] = true
        mutatePage(docId, pageId) { d, p -> if (p.filter == filter && p.processed != null) p else processPage(d.id, p.copy(filter = filter)) }
    }

    fun applyFilterToAll(docId: String, filter: ScanFilter) {
        val doc = repo.get(docId) ?: return
        doc.pages.forEach { p -> if (p.filter != filter) setFilter(docId, p.id, filter) }
        toast("Filtro «${filter.label}» aplicado a todas las páginas")
    }

    fun rotatePage(docId: String, pageId: String, delta: Int) {
        processing[pageId] = true
        mutatePage(docId, pageId) { d, p ->
            val rotated = p.copy(rotation = ((p.rotation + delta) % 360 + 360) % 360)
            val warpedFile = p.warped?.let { repo.file(d.id, it) }
            val procFile = p.processed?.let { repo.file(d.id, it) }
            if (p.warpKey == p.currentWarpKey() && warpedFile?.exists() == true && procFile?.exists() == true) {
                // Rápido: giramos las imágenes ya calculadas en vez de rehacer todo.
                heavyLock.withLock {
                    try {
                        withContext(Dispatchers.Default) {
                            val stamp = System.currentTimeMillis().toString(36)
                            fun rot(src: File, prefix: String, q: Int): String? {
                                val b = ImageIO.decode(src, ImageProcessor.OUTPUT_MAX) ?: return null
                                val r = ImageProcessor.rotate(b, delta)
                                val name = "${prefix}_${p.id}_$stamp.jpg"
                                ImageIO.saveJpeg(r, repo.file(d.id, name), q)
                                if (r !== b) r.recycle()
                                b.recycle()
                                src.delete()
                                return name
                            }
                            val w = rot(warpedFile, "warp", 95)
                            val pr = rot(procFile, "proc", 92)
                            if (w == null || pr == null) p else rotated.copy(warped = w, processed = pr, warpKey = rotated.currentWarpKey())
                        }
                    } finally {
                        processing.remove(p.id)
                    }
                }
            } else processPage(d.id, rotated)
        }
    }

    fun recrop(docId: String, pageId: String) = push(Screen.Crop(docId, listOf(pageId), CropMode.RECROP))

    fun deletePage(docId: String, pageId: String) {
        viewModelScope.launch {
            editLock.withLock {
                val doc = repo.get(docId) ?: return@launch
                val page = doc.pages.firstOrNull { it.id == pageId } ?: return@launch
                if (doc.pages.size <= 1) {
                    repo.delete(docId)
                    popTo { it is Screen.Home }
                    toast("Documento eliminado")
                } else {
                    repo.deleteFiles(docId, listOf(page.original, page.warped, page.processed))
                    repo.save(doc.copy(pages = doc.pages.filter { it.id != pageId }, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    fun movePage(docId: String, pageId: String, delta: Int) {
        viewModelScope.launch {
            editLock.withLock {
                val doc = repo.get(docId) ?: return@launch
                val i = doc.pages.indexOfFirst { it.id == pageId }
                val j = i + delta
                if (i < 0 || j !in doc.pages.indices) return@launch
                val list = doc.pages.toMutableList()
                val p = list.removeAt(i)
                list.add(j, p)
                repo.save(doc.copy(pages = list, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    fun rename(docId: String, name: String) {
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            editLock.withLock {
                val doc = repo.get(docId) ?: return@launch
                repo.save(doc.copy(name = clean, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    fun deleteDoc(docId: String) {
        viewModelScope.launch {
            editLock.withLock { repo.delete(docId) }
            toast("Documento eliminado")
        }
    }

    fun loadFilterPreviews(docId: String, page: Page) {
        val warped = page.warped ?: return
        val key = page.id + "|" + warped
        if (filterPreviews.containsKey(key)) return
        filterPreviews[key] = emptyMap()
        viewModelScope.launch(Dispatchers.Default) {
            val src = ImageIO.decode(repo.file(docId, warped), 260) ?: run { filterPreviews.remove(key); return@launch }
            val map = ScanFilter.entries.associateWith { f ->
                val b = runCatching { ImageProcessor.applyFilter(src, f) }.getOrNull() ?: src
                b.asImageBitmap()
            }
            filterPreviews[key] = map
        }
    }

    fun previewKey(page: Page): String? = page.warped?.let { page.id + "|" + it }

    // ------------------------------------------------------------------ Exportación

    fun updatePdfOptions(o: PdfOptions) {
        pdfOptions = o
        prefs.edit()
            .putString("pdf_size", o.size.name)
            .putString("pdf_margin", o.margin.name)
            .putString("pdf_quality", o.quality.name)
            .apply()
    }

    private fun loadOptions(): PdfOptions = PdfOptions(
        size = runCatching { PdfPageSize.valueOf(prefs.getString("pdf_size", null)!!) }.getOrDefault(PdfPageSize.A4),
        margin = runCatching { PdfMargin.valueOf(prefs.getString("pdf_margin", null)!!) }.getOrDefault(PdfMargin.NONE),
        quality = runCatching { PdfQuality.valueOf(prefs.getString("pdf_quality", null)!!) }.getOrDefault(PdfQuality.HIGH),
    )

    enum class ExportAction { SAVE_PDF, SHARE_PDF, SAVE_IMAGES, SHARE_IMAGES }

    fun export(docId: String, action: ExportAction, options: PdfOptions = pdfOptions) {
        viewModelScope.launch {
            busy = when (action) {
                ExportAction.SAVE_PDF, ExportAction.SHARE_PDF -> "Creando PDF…"
                else -> "Preparando imágenes…"
            }
            try {
                // Asegura que todas las páginas estén procesadas.
                val files = editLock.withLock {
                    var doc = repo.get(docId) ?: return@launch
                    doc.pages.forEach { p ->
                        if (p.processed == null || !repo.file(docId, p.processed).exists()) {
                            val done = processPage(docId, p)
                            doc = doc.copy(pages = doc.pages.map { if (it.id == p.id) done else it })
                        }
                    }
                    repo.save(doc)
                    doc to doc.pages.mapNotNull { it.processed?.let { n -> repo.file(docId, n) } }.filter { it.exists() }
                }
                val (doc, pages) = files
                if (pages.isEmpty()) { toast("El documento no tiene páginas"); return@launch }
                withContext(Dispatchers.IO) {
                    when (action) {
                        ExportAction.SAVE_PDF -> {
                            val uri = Exporter.savePdfToDownloads(ctx, pages, doc.name, options)
                            withContext(Dispatchers.Main) {
                                toast("PDF guardado en Descargas/${Exporter.FOLDER}", "Abrir") {
                                    launchIntent(Exporter.openIntent(uri, "application/pdf"))
                                }
                            }
                        }
                        ExportAction.SHARE_PDF -> {
                            val uri = Exporter.pdfForSharing(ctx, pages, doc.name, options)
                            withContext(Dispatchers.Main) { launchIntent(Exporter.shareIntent(uri, "application/pdf", doc.name)) }
                        }
                        ExportAction.SAVE_IMAGES -> {
                            val n = Exporter.saveImagesToGallery(ctx, pages, doc.name)
                            withContext(Dispatchers.Main) { toast("$n imagen(es) guardada(s) en Imágenes/${Exporter.FOLDER}") }
                        }
                        ExportAction.SHARE_IMAGES -> {
                            val intent = Exporter.shareImagesIntent(ctx, pages, doc.name)
                            withContext(Dispatchers.Main) { launchIntent(intent) }
                        }
                    }
                }
            } catch (t: Throwable) {
                toast("No se pudo exportar: ${t.message ?: t.javaClass.simpleName}")
            } finally {
                busy = null
            }
        }
    }

    fun pageFile(docId: String, name: String?): File? = name?.let { repo.file(docId, it) }
}
