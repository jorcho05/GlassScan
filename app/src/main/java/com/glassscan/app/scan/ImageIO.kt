package com.glassscan.app.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageIO {

    /** Lado mayor máximo con el que guardamos las fotos originales (≈ 12 MP). */
    const val ORIGINAL_MAX = 4000

    private fun sampleSize(w: Int, h: Int, maxDim: Int): Int {
        var s = 1
        val m = max(w, h)
        while (m / (s * 2) >= maxDim) s *= 2
        return s
    }

    /**
     * Decodifica una imagen de cualquier origen, la endereza según su EXIF, la reduce a [maxDim]
     * y la guarda como JPEG "limpio" (sin EXIF) en [dest].
     */
    fun importNormalized(open: () -> InputStream?, dest: File, maxDim: Int = ORIGINAL_MAX): Boolean {
        val (rotation, flipped) = open()?.use { s ->
            runCatching { ExifInterface(s).let { it.rotationDegrees to it.isFlipped } }.getOrNull()
        } ?: (0 to false)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Con inJustDecodeBounds el resultado siempre es null: solo nos interesan las dimensiones.
        (open() ?: return false).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return false

        val scale = (maxDim.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
        val m = Matrix()
        if (flipped) m.postScale(-1f, 1f)
        if (rotation != 0) m.postRotate(rotation.toFloat())
        if (scale < 1f) m.postScale(scale, scale)
        val out = if (m.isIdentity) decoded else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
        saveJpeg(out, dest, 95)
        out.recycle()
        return true
    }

    /** Decodifica un archivo ya normalizado (sin rotación EXIF) limitando su tamaño. */
    fun decode(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeFile(file.path, opts) ?: return null
        val scale = maxDim.toFloat() / max(bmp.width, bmp.height)
        if (scale >= 1f) return bmp
        val scaled = Bitmap.createScaledBitmap(
            bmp, (bmp.width * scale).roundToInt().coerceAtLeast(1), (bmp.height * scale).roundToInt().coerceAtLeast(1), true
        )
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }

    fun size(file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        return o.outWidth to o.outHeight
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }
}
