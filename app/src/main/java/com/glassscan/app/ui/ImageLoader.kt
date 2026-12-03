package com.glassscan.app.ui

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.glassscan.app.scan.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Caché de miniaturas en memoria (por tamaño en bytes). */
object BitmapCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024 / 6).toInt()
    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4) / 1024
    }

    fun key(file: File, maxDim: Int) = file.path + "@" + maxDim
    fun get(file: File?, maxDim: Int): ImageBitmap? = file?.let { cache.get(key(it, maxDim)) }

    suspend fun load(file: File, maxDim: Int): ImageBitmap? {
        get(file, maxDim)?.let { return it }
        val bmp = withContext(Dispatchers.IO) { runCatching { ImageIO.decode(file, maxDim) }.getOrNull() } ?: return null
        return bmp.asImageBitmap().also { cache.put(key(file, maxDim), it) }
    }
}

/** Carga asíncrona de una imagen de disco para Compose. */
@Composable
fun rememberFileImage(file: File?, maxDim: Int): ImageBitmap? {
    val state by produceState(BitmapCache.get(file, maxDim), file?.path, maxDim) {
        value = file?.let { BitmapCache.load(it, maxDim) }
    }
    return state
}
