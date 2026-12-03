package com.glassscan.app.scan

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.glassscan.app.data.PdfOptions
import java.io.File
import java.io.FileOutputStream

object Exporter {

    const val FOLDER = "GlassScan"

    fun safeName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), "_").trim().ifEmpty { "Escaneo" }.take(80)

    /** Guarda el PDF en Descargas/GlassScan y devuelve su Uri. */
    fun savePdfToDownloads(context: Context, pages: List<File>, name: String, options: PdfOptions): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName(name) + ".pdf")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("No se pudo crear el archivo en Descargas")
        try {
            resolver.openOutputStream(uri)?.use { PdfWriter.write(pages, name, options, it.buffered()) }
                ?: error("No se pudo escribir el PDF")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    /** Crea el PDF en la caché para compartirlo. */
    fun pdfForSharing(context: Context, pages: List<File>, name: String, options: PdfOptions): Uri {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, safeName(name) + ".pdf")
        FileOutputStream(file).buffered().use { PdfWriter.write(pages, name, options, it) }
        return FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }

    fun shareIntent(uri: Uri, mime: String, title: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun shareImagesIntent(context: Context, pages: List<File>, name: String): Intent {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val uris = ArrayList<Uri>()
        pages.forEachIndexed { i, f ->
            val copy = File(dir, "${safeName(name)}_${i + 1}.jpg")
            f.copyTo(copy, overwrite = true)
            uris += FileProvider.getUriForFile(context, context.packageName + ".files", copy)
        }
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun openIntent(uri: Uri, mime: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Guarda las páginas como JPG en la galería (Imágenes/GlassScan). */
    fun saveImagesToGallery(context: Context, pages: List<File>, name: String): Int {
        val resolver = context.contentResolver
        var count = 0
        pages.forEachIndexed { i, f ->
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "${safeName(name)}_${i + 1}.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + FOLDER)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@forEachIndexed
            resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            count++
        }
        return count
    }
}
