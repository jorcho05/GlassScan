package com.glassscan.app.scan

import android.graphics.Bitmap
import com.glassscan.app.data.Pt
import com.glassscan.app.data.Quad
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Detección automática de los bordes de un documento (como el "auto-recorte" de CamScanner).
 *
 * Estrategia: sobre una versión pequeña de la imagen se generan varios mapas de bordes
 * (Canny adaptativo, Canny tras un "cierre" morfológico que borra el texto del papel, y
 * umbral de Otsu) y en cada uno se buscan contornos que se aproximen a un cuadrilátero
 * convexo grande. Gana el de mayor área con ángulos razonables.
 */
object DocumentDetector {

    private const val WORK_SIZE = 512.0

    /** Detección de alta calidad para una foto completa (usa también los canales de color). */
    fun detect(bitmap: Bitmap): Quad? {
        val scale = (WORK_SIZE / max(bitmap.width, bitmap.height)).coerceAtMost(1.0)
        val small = if (scale < 1.0) Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true
        ) else bitmap
        val rgba = Mat()
        Utils.bitmapToMat(small, rgba)
        if (small !== bitmap) small.recycle()
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val channels = ArrayList<Mat>()
        Core.split(rgba, channels)
        rgba.release()
        val inputs = listOf(gray) + channels.take(3)
        return try {
            findBest(inputs, gray.cols(), gray.rows(), thorough = true)
        } finally {
            gray.release(); channels.forEach { it.release() }
        }
    }

    /** Detección rápida sobre un fotograma en escala de grises (vista previa de la cámara). */
    fun detectGray(src: Mat): Quad? {
        val scale = (WORK_SIZE / max(src.cols(), src.rows())).coerceAtMost(1.0)
        val small = Mat()
        if (scale < 1.0) Imgproc.resize(src, small, Size(), scale, scale, Imgproc.INTER_AREA) else src.copyTo(small)
        return try {
            findBest(listOf(small), small.cols(), small.rows(), thorough = false)
        } finally {
            small.release()
        }
    }

    private fun findBest(inputs: List<Mat>, w: Int, h: Int, thorough: Boolean): Quad? {
        val imgArea = w.toDouble() * h
        // Candidatos: esquinas ordenadas (normalizadas) + puntuación base (área × rectangularidad)
        val cands = ArrayList<Pair<Array<Point>, Double>>()

        fun consider(edges: Mat) {
            val contours = ArrayList<MatOfPoint>()
            val hierarchy = Mat()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            hierarchy.release()
            for (c in contours) {
                val rect = Imgproc.boundingRect(c)
                if (rect.area() < imgArea * 0.10) { c.release(); continue }
                val pts = c.toArray()
                val hullIdx = MatOfInt()
                Imgproc.convexHull(c, hullIdx)
                val hullPts = hullIdx.toArray().map { pts[it] }.toTypedArray()
                hullIdx.release(); c.release()
                if (hullPts.size < 4) continue
                val hull = MatOfPoint2f(*hullPts)
                val peri = Imgproc.arcLength(hull, true)
                for (eps in doubleArrayOf(0.015, 0.025, 0.04, 0.06)) {
                    val approx = MatOfPoint2f()
                    Imgproc.approxPolyDP(hull, approx, eps * peri, true)
                    val n = approx.total()
                    if (n == 4L) {
                        val q = approx.toArray()
                        val mp = MatOfPoint(*q)
                        val area = Imgproc.contourArea(mp)
                        val convex = Imgproc.isContourConvex(mp)
                        mp.release()
                        if (convex && area > imgArea * 0.10 && area < imgArea * 0.985 && anglesOk(q)) {
                            val o = order(q).map { Point(it.x / w, it.y / h) }.toTypedArray()
                            cands += o to (area / imgArea) * rectangularity(q)
                        }
                        approx.release()
                        break
                    }
                    approx.release()
                    if (n < 4) break
                }
                hull.release()
            }
        }

        val kernel3 = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        val kernelClose = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(9.0, 9.0))
        inputs.forEachIndexed { idx, src ->
            val blurred = Mat()
            Imgproc.GaussianBlur(src, blurred, Size(5.0, 5.0), 0.0)

            // 1) Canny con umbrales según la mediana de la imagen.
            if (idx == 0 || thorough) {
                val m = median(blurred)
                val edges = Mat()
                Imgproc.Canny(blurred, edges, max(10.0, 0.66 * m), max(30.0, 1.33 * m).coerceAtMost(255.0))
                Imgproc.dilate(edges, edges, kernel3)
                consider(edges)
                edges.release()
            }

            // 2) Cierre morfológico (borra el texto del papel) + Canny.
            val closed = Mat()
            Imgproc.morphologyEx(blurred, closed, Imgproc.MORPH_CLOSE, kernelClose, Point(-1.0, -1.0), 2)
            val edges2 = Mat()
            Imgproc.Canny(closed, edges2, 40.0, 120.0)
            Imgproc.dilate(edges2, edges2, kernel3)
            consider(edges2)
            edges2.release()

            // 3) Umbral de Otsu: papel claro sobre fondo oscuro.
            if (idx == 0) {
                val bin = Mat()
                Imgproc.threshold(closed, bin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
                Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_OPEN, kernelClose)
                consider(bin)
                bin.release()
            }
            closed.release()
            blurred.release()
        }
        kernel3.release(); kernelClose.release()

        if (cands.isEmpty()) return null
        // Consenso: gana el cuadrilátero en el que coinciden más métodos/canales; así un
        // candidato aislado que "se come" parte del fondo no gana solo por ser más grande.
        fun close(a: Array<Point>, b: Array<Point>) =
            (0 until 4).all { abs(a[it].x - b[it].x) < 0.035 && abs(a[it].y - b[it].y) < 0.035 }
        val scored = cands.map { (q, base) -> Triple(q, base, cands.count { close(it.first, q) }) }
        // Un candidato que solo ve un método suele ser un falso positivo (texturas, muebles…).
        val best = scored.filter { it.third >= 2 }.maxByOrNull { it.second * it.third }?.first ?: return null
        // El contorno detectado queda ~1-2 px fuera del papel (por la dilatación de bordes):
        // metemos cada esquina un poco hacia el centro para no arrastrar el fondo.
        val cx = best.sumOf { it.x } / 4; val cy = best.sumOf { it.y } / 4
        fun n(p: Point): Pt {
            val dx = cx - p.x; val dy = cy - p.y
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-6)
            val inset = 0.005
            return Pt((p.x + dx / len * inset).toFloat().coerceIn(0f, 1f), (p.y + dy / len * inset).toFloat().coerceIn(0f, 1f))
        }
        return Quad(n(best[0]), n(best[1]), n(best[2]), n(best[3]))
    }

    private fun median(m: Mat): Double {
        val bytes = ByteArray((m.total() * m.channels()).toInt())
        m.get(0, 0, bytes)
        val hist = IntArray(256)
        for (b in bytes) hist[b.toInt() and 0xFF]++
        var acc = 0
        val half = bytes.size / 2
        for (i in 0 until 256) {
            acc += hist[i]
            if (acc >= half) return i.toDouble()
        }
        return 127.0
    }

    private fun anglesOk(q: Array<Point>): Boolean {
        val o = order(q)
        for (i in 0 until 4) {
            val a = o[(i + 3) % 4]; val b = o[i]; val c = o[(i + 1) % 4]
            val v1x = a.x - b.x; val v1y = a.y - b.y
            val v2x = c.x - b.x; val v2y = c.y - b.y
            val d = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
            if (d == 0.0) return false
            val cos = (v1x * v2x + v1y * v2y) / d
            if (abs(cos) > 0.82) return false // ángulos entre ~35° y ~145°
        }
        return true
    }

    private fun rectangularity(q: Array<Point>): Double {
        val o = order(q)
        var sum = 0.0
        for (i in 0 until 4) {
            val a = o[(i + 3) % 4]; val b = o[i]; val c = o[(i + 1) % 4]
            val v1x = a.x - b.x; val v1y = a.y - b.y
            val v2x = c.x - b.x; val v2y = c.y - b.y
            val d = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
            sum += abs((v1x * v2x + v1y * v2y) / d)
        }
        return 1.0 - 0.25 * (sum / 4.0)
    }

    /** Ordena 4 puntos como TL, TR, BR, BL (sentido horario empezando arriba-izquierda). */
    fun order(pts: Array<Point>): Array<Point> {
        val cx = pts.sumOf { it.x } / pts.size
        val cy = pts.sumOf { it.y } / pts.size
        val sorted = pts.sortedBy { atan2(it.y - cy, it.x - cx) }
        val start = sorted.indices.minBy { sorted[it].x + sorted[it].y }
        return Array(4) { sorted[(start + it) % 4] }
    }
}
