package com.glassscan.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Guarda cada documento en files/docs/<id>/ con un doc.json y sus imágenes. */
class DocumentRepository(context: Context) {

    private val root = File(context.filesDir, "docs").apply { mkdirs() }
    private val _docs = MutableStateFlow<Map<String, ScanDoc>>(emptyMap())
    val docs: StateFlow<Map<String, ScanDoc>> = _docs.asStateFlow()

    fun dir(docId: String): File = File(root, docId).apply { mkdirs() }
    fun file(docId: String, name: String): File = File(dir(docId), name)

    fun get(id: String): ScanDoc? = _docs.value[id]

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        val map = mutableMapOf<String, ScanDoc>()
        root.listFiles()?.forEach { d ->
            val json = File(d, "doc.json")
            val doc = if (json.exists()) runCatching { ScanDoc.fromJson(JSONObject(json.readText())) }.getOrNull() else null
            // Borradores abandonados (la app se cerró en mitad de un escaneo) o carpetas rotas: se limpian.
            if (doc == null || doc.draft || doc.pages.isEmpty()) d.deleteRecursively() else map[doc.id] = doc
        }
        _docs.value = map
    }

    fun newDoc(): ScanDoc {
        val now = System.currentTimeMillis()
        val name = "Escaneo " + SimpleDateFormat("d MMM yyyy HH.mm", Locale("es", "ES")).format(Date(now))
        return ScanDoc(UUID.randomUUID().toString(), name, now, now, emptyList(), draft = true)
    }

    suspend fun save(doc: ScanDoc) {
        _docs.update { it + (doc.id to doc) }
        withContext(Dispatchers.IO) {
            val d = dir(doc.id)
            val tmp = File(d, "doc.json.tmp")
            tmp.writeText(doc.toJson().toString())
            val target = File(d, "doc.json")
            if (!tmp.renameTo(target)) {
                target.delete(); tmp.renameTo(target)
            }
        }
    }

    suspend fun delete(id: String) {
        _docs.update { it - id }
        withContext(Dispatchers.IO) { File(root, id).deleteRecursively() }
    }

    fun deleteFiles(docId: String, names: List<String?>) {
        names.filterNotNull().forEach { File(File(root, docId), it).delete() }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString().substring(0, 12)
    }
}
