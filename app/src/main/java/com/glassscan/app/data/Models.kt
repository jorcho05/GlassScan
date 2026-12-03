package com.glassscan.app.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Punto normalizado (0..1) dentro de la imagen original. */
data class Pt(val x: Float, val y: Float)

/** Cuadrilátero del documento: TL, TR, BR, BL en coordenadas normalizadas. */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val points: List<Pt> get() = listOf(tl, tr, br, bl)

    fun with(index: Int, p: Pt): Quad = when (index) {
        0 -> copy(tl = p)
        1 -> copy(tr = p)
        2 -> copy(br = p)
        else -> copy(bl = p)
    }

    fun isFull(): Boolean = points.zip(FULL.points).all { (a, b) -> abs(a.x - b.x) < 1e-3 && abs(a.y - b.y) < 1e-3 }

    /** Comprueba que el cuadrilátero sea convexo (si no, la deformación sería absurda). */
    fun isConvex(): Boolean {
        val p = points
        var sign = 0
        for (i in 0 until 4) {
            val a = p[i]; val b = p[(i + 1) % 4]; val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            val s = if (cross > 0) 1 else if (cross < 0) -1 else 0
            if (s == 0) return false
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    /** ¿Todos los ángulos entre ~60° y ~120°? (una hoja vista más o menos desde arriba) */
    fun isRoughlyRectangular(aspect: Float = 0.75f): Boolean {
        val p = points.map { Pt(it.x * aspect, it.y) }
        for (i in 0 until 4) {
            val a = p[(i + 3) % 4]; val b = p[i]; val c = p[(i + 1) % 4]
            val v1x = a.x - b.x; val v1y = a.y - b.y; val v2x = c.x - b.x; val v2y = c.y - b.y
            val d = kotlin.math.sqrt((v1x * v1x + v1y * v1y) * (v2x * v2x + v2y * v2y))
            if (d == 0f || abs((v1x * v2x + v1y * v2y) / d) > 0.5f) return false
        }
        return true
    }

    /** Área normalizada (fórmula del polígono). */
    fun area(): Float {
        val p = points
        var a = 0f
        for (i in 0 until 4) { val j = (i + 1) % 4; a += p[i].x * p[j].y - p[j].x * p[i].y }
        return abs(a) / 2f
    }

    fun key(): String = points.joinToString(",") { "%.4f:%.4f".format(java.util.Locale.US, it.x, it.y) }

    fun toJson(): JSONArray = JSONArray().apply { points.forEach { put(it.x.toDouble()); put(it.y.toDouble()) } }

    companion object {
        val FULL = Quad(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))
        fun fromJson(a: JSONArray?): Quad {
            if (a == null || a.length() < 8) return FULL
            fun p(i: Int) = Pt(a.getDouble(i * 2).toFloat(), a.getDouble(i * 2 + 1).toFloat())
            return Quad(p(0), p(1), p(2), p(3))
        }
    }
}

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    ENHANCED("Mejorado"),
    SHARP("Nítido"),
    LIGHTEN("Aclarar"),
    GRAY("Grises"),
    BW("B/N");
}

data class Page(
    val id: String,
    /** Imagen original (ya enderezada según EXIF) dentro de la carpeta del documento. */
    val original: String,
    val quad: Quad = Quad.FULL,
    /** Rotación en grados (0, 90, 180, 270) aplicada después de recortar. */
    val rotation: Int = 0,
    val filter: ScanFilter = ScanFilter.ENHANCED,
    /** Imagen recortada + rotada (sin filtro). */
    val warped: String? = null,
    val warpKey: String? = null,
    /** Imagen final (recortada + rotada + filtro). */
    val processed: String? = null,
) {
    fun currentWarpKey(): String = quad.key() + "|" + rotation

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("original", original)
        put("quad", quad.toJson())
        put("rotation", rotation)
        put("filter", filter.name)
        put("warped", warped ?: JSONObject.NULL)
        put("warpKey", warpKey ?: JSONObject.NULL)
        put("processed", processed ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(o: JSONObject): Page = Page(
            id = o.getString("id"),
            original = o.getString("original"),
            quad = Quad.fromJson(o.optJSONArray("quad")),
            rotation = o.optInt("rotation", 0),
            filter = runCatching { ScanFilter.valueOf(o.optString("filter")) }.getOrDefault(ScanFilter.ENHANCED),
            warped = o.optString("warped").takeIf { !o.isNull("warped") && it.isNotEmpty() },
            warpKey = o.optString("warpKey").takeIf { !o.isNull("warpKey") && it.isNotEmpty() },
            processed = o.optString("processed").takeIf { !o.isNull("processed") && it.isNotEmpty() },
        )
    }
}

data class ScanDoc(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pages: List<Page>,
    /** Un borrador es un escaneo que todavía no se ha confirmado (pantalla de recorte). */
    val draft: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
        put("draft", draft)
        put("pages", JSONArray().apply { pages.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): ScanDoc {
            val arr = o.optJSONArray("pages") ?: JSONArray()
            return ScanDoc(
                id = o.getString("id"),
                name = o.optString("name", "Escaneo"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                draft = o.optBoolean("draft", false),
                pages = (0 until arr.length()).map { Page.fromJson(arr.getJSONObject(it)) },
            )
        }
    }
}

enum class PdfPageSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A4("A4", 595.28f, 841.89f),
    LETTER("Carta", 612f, 792f),
    LEGAL("Legal", 612f, 1008f),
    FIT("Ajustada", 0f, 0f),
}

enum class PdfMargin(val label: String, val pt: Float) {
    NONE("Sin margen", 0f),
    SMALL("Pequeño", 14f),
    NORMAL("Normal", 28f),
}

enum class PdfQuality(val label: String, val maxDim: Int, val jpeg: Int) {
    MAX("Máxima", 0, 0),
    HIGH("Alta", 2480, 85),
    COMPACT("Compacta", 1600, 72),
}

data class PdfOptions(
    val size: PdfPageSize = PdfPageSize.A4,
    val margin: PdfMargin = PdfMargin.NONE,
    val quality: PdfQuality = PdfQuality.HIGH,
)
