package com.glassscan.app.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import com.glassscan.app.data.Quad
import com.glassscan.app.data.ScanFilter
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object ImageProcessor {

    /** Tamaño máximo (lado mayor) de la página final. ≈ 360 ppp en A4. */
    const val OUTPUT_MAX = 3000

    // ---------------------------------------------------------------- Perspectiva

    /** Recorta y endereza el documento delimitado por [quad] (coordenadas normalizadas). */
    fun warp(src: Bitmap, quad: Quad): Bitmap {
        if (quad.isFull()) return src.copy(Bitmap.Config.ARGB_8888, false)
        val w = src.width; val h = src.height
        val p = quad.points.map { Point(it.x.toDouble() * w, it.y.toDouble() * h) }
        var (outW, outH) = estimateSize(p, w, h)
        val s = min(1.0, OUTPUT_MAX.toDouble() / max(outW, outH))
        outW *= s; outH *= s
        val ow = outW.roundToInt().coerceAtLeast(16)
        val oh = outH.roundToInt().coerceAtLeast(16)

        val srcPts = MatOfPoint2f(*p.toTypedArray())
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0), Point(ow - 1.0, 0.0), Point(ow - 1.0, oh - 1.0), Point(0.0, oh - 1.0)
        )
        val m = Imgproc.getPerspectiveTransform(srcPts, dstPts)
        val srcMat = Mat()
        Utils.bitmapToMat(src, srcMat)
        val out = Mat()
        Imgproc.warpPerspective(srcMat, out, m, Size(ow.toDouble(), oh.toDouble()), Imgproc.INTER_CUBIC, Core.BORDER_REPLICATE)
        srcMat.release(); m.release(); srcPts.release(); dstPts.release()
        return toBitmap(out).also { out.release() }
    }

    /**
     * Calcula el tamaño de salida. Además de la longitud de los lados, estima la proporción
     * real del papel a partir de la geometría proyectiva (Zhang & He, "Whiteboard scanning"),
     * de modo que una hoja fotografiada en ángulo no salga "estirada".
     */
    private fun estimateSize(p: List<Point>, imgW: Int, imgH: Int): Pair<Double, Double> {
        val tl = p[0]; val tr = p[1]; val br = p[2]; val bl = p[3]
        val outW = max(dist(tl, tr), dist(bl, br))
        val outH = max(dist(tl, bl), dist(tr, br))
        val naive = outW / outH
        val u0 = imgW / 2.0; val v0 = imgH / 2.0
        fun v(pt: Point) = doubleArrayOf(pt.x - u0, pt.y - v0, 1.0)
        val m1 = v(tl); val m2 = v(tr); val m3 = v(bl); val m4 = v(br)
        val k2 = dot(cross(m1, m4), m3) / dot(cross(m2, m4), m3)
        val k3 = dot(cross(m1, m4), m2) / dot(cross(m3, m4), m2)
        val n2 = DoubleArray(3) { k2 * m2[it] - m1[it] }
        val n3 = DoubleArray(3) { k3 * m3[it] - m1[it] }
        val denom = n2[2] * n3[2]
        var ratio = naive
        if (abs(denom) > 1e-12 && k2.isFinite() && k3.isFinite()) {
            val f2 = -(n2[0] * n3[0] + n2[1] * n3[1]) / denom
            val diag = hypot(imgW.toDouble(), imgH.toDouble())
            if (f2 > 0 && sqrt(f2) in (0.3 * diag)..(4.0 * diag)) {
                val r = sqrt((n2[0] * n2[0] + n2[1] * n2[1]) / f2 + n2[2] * n2[2]) /
                    sqrt((n3[0] * n3[0] + n3[1] * n3[1]) / f2 + n3[2] * n3[2])
                if (r.isFinite() && r > 0 && (r / naive) in 0.65..1.5) ratio = r
            }
        }
        // Conservamos aproximadamente el área en píxeles y aplicamos la proporción estimada.
        val area = outW * outH
        val h = sqrt(area / ratio)
        return (h * ratio) to h
    }

    private fun dist(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]
    )

    fun rotate(src: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return src
        val m = Matrix().apply { postRotate(d.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    // ---------------------------------------------------------------- Filtros

    fun applyFilter(src: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) return src.copy(Bitmap.Config.ARGB_8888, false)
        val rgba = Mat()
        Utils.bitmapToMat(src, rgba)
        val result: Mat = when (filter) {
            ScanFilter.ENHANCED -> enhanced(rgba, sharpen = false)
            ScanFilter.SHARP -> enhanced(rgba, sharpen = true)
            ScanFilter.LIGHTEN -> lighten(rgba)
            ScanFilter.GRAY -> grayDoc(rgba)
            ScanFilter.BW -> blackWhite(rgba)
            ScanFilter.ORIGINAL -> rgba
        }
        if (result !== rgba) rgba.release()
        return toBitmap(result).also { result.release() }
    }

    /** Estima el fondo (papel + sombras) de un canal eliminando el texto, a baja resolución. */
    private fun background(ch: Mat): Mat {
        val f = (700.0 / max(ch.cols(), ch.rows())).coerceAtMost(1.0)
        val small = Mat()
        Imgproc.resize(ch, small, Size(), f, f, Imgproc.INTER_AREA)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0))
        Imgproc.dilate(small, small, k)
        Imgproc.medianBlur(small, small, 21)
        val bg = Mat()
        Imgproc.resize(small, bg, ch.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        small.release(); k.release()
        return bg
    }

    /** Divide por el fondo: papel blanco uniforme y sombras eliminadas. */
    private fun flatten(ch: Mat): Mat {
        val bg = background(ch)
        val out = Mat()
        Core.divide(ch, bg, out, 255.0)
        bg.release()
        return out
    }

    private fun enhanced(rgba: Mat, sharpen: Boolean): Mat {
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val chans = ArrayList<Mat>()
        Core.split(rgb, chans)
        val flat = chans.map { flatten(it).also { _ -> it.release() } }
        Core.merge(flat, rgb)
        flat.forEach { it.release() }
        // Más contraste: los oscuros más oscuros, el blanco se queda en 255.
        rgb.convertTo(rgb, -1, 1.15, -22.0)
        // Colores más vivos (como el "color mágico").
        val hsv = Mat()
        Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        val hs = ArrayList<Mat>()
        Core.split(hsv, hs)
        Core.multiply(hs[1], Scalar(1.35), hs[1])
        Core.merge(hs, hsv)
        hs.forEach { it.release() }
        Imgproc.cvtColor(hsv, rgb, Imgproc.COLOR_HSV2RGB)
        hsv.release()
        if (sharpen) unsharp(rgb, 2.0, 0.8)
        return rgb
    }

    private fun lighten(rgba: Mat): Mat {
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val lut = Mat(1, 256, CvType.CV_8UC1)
        val table = ByteArray(256) { i -> (255.0 * (i / 255.0).pow(0.72)).roundToInt().coerceIn(0, 255).toByte() }
        lut.put(0, 0, table)
        Core.LUT(rgb, lut, rgb)
        lut.release()
        rgb.convertTo(rgb, -1, 1.08, 6.0)
        return rgb
    }

    private fun grayDoc(rgba: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val flat = flatten(gray)
        gray.release()
        flat.convertTo(flat, -1, 1.12, -18.0)
        unsharp(flat, 1.5, 0.5)
        return flat
    }

    private fun blackWhite(rgba: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val flat = flatten(gray)
        gray.release()
        Imgproc.GaussianBlur(flat, flat, Size(3.0, 3.0), 0.0)
        val out = Mat()
        var block = (min(flat.cols(), flat.rows()) / 28) or 1
        if (block < 15) block = 15
        Imgproc.adaptiveThreshold(flat, out, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 14.0)
        flat.release()
        return out
    }

    private fun unsharp(m: Mat, sigma: Double, amount: Double) {
        val blur = Mat()
        Imgproc.GaussianBlur(m, blur, Size(0.0, 0.0), sigma)
        Core.addWeighted(m, 1.0 + amount, blur, -amount, 0.0, m)
        blur.release()
    }

    private fun toBitmap(m: Mat): Bitmap {
        val bmp = Bitmap.createBitmap(m.cols(), m.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(m, bmp)
        return bmp
    }
}
