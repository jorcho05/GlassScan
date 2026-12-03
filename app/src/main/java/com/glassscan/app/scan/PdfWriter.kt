package com.glassscan.app.scan

import android.graphics.Bitmap
import com.glassscan.app.data.PdfOptions
import com.glassscan.app.data.PdfPageSize
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Escritor de PDF mínimo que incrusta los JPEG tal cual (filtro DCTDecode).
 * Resultado: PDF pequeño, con la calidad intacta y sin ninguna marca de agua.
 */
object PdfWriter {

    private class CountingStream(private val out: OutputStream) : OutputStream() {
        var count = 0L
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
        override fun flush() = out.flush()
    }

    private data class PageImage(val jpeg: ByteArray, val w: Int, val h: Int)

    /** Prepara el JPEG de cada página según la calidad elegida. */
    private fun loadPage(file: File, options: PdfOptions): PageImage {
        val q = options.quality
        val (w, h) = ImageIO.size(file)
        if (q.maxDim == 0 || max(w, h) <= q.maxDim && q.jpeg >= 90) {
            return PageImage(file.readBytes(), w, h)
        }
        val bmp = ImageIO.decode(file, if (q.maxDim == 0) max(w, h) else q.maxDim)
            ?: return PageImage(file.readBytes(), w, h)
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, q.jpeg, bos)
        val res = PageImage(bos.toByteArray(), bmp.width, bmp.height)
        bmp.recycle()
        return res
    }

    fun write(pages: List<File>, title: String, options: PdfOptions, rawOut: OutputStream) {
        val out = CountingStream(rawOut)
        val offsets = HashMap<Int, Long>()
        fun s(str: String) = out.write(str.toByteArray(Charsets.ISO_8859_1))
        fun obj(n: Int) { offsets[n] = out.count; s("$n 0 obj\n") }
        fun f(v: Float) = String.format(Locale.US, "%.2f", v)

        val n = pages.size
        // Numeración: 1 = catálogo, 2 = árbol de páginas, 3 = info, y 3 objetos por página.
        fun pageObj(i: Int) = 4 + i * 3
        fun contentObj(i: Int) = 5 + i * 3
        fun imageObj(i: Int) = 6 + i * 3
        val total = 4 + n * 3

        s("%PDF-1.4\n%âãÏÓ\n")
        obj(1); s("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        obj(2)
        s("<< /Type /Pages /Count $n /Kids [" + (0 until n).joinToString(" ") { "${pageObj(it)} 0 R" } + "] >>\nendobj\n")
        obj(3)
        s("<< /Title (${pdfString(title)}) /Producer (GlassScan) /Creator (GlassScan) >>\nendobj\n")

        pages.forEachIndexed { i, file ->
            val img = loadPage(file, options)
            // Tamaño de la página
            var pw: Float
            var ph: Float
            if (options.size == PdfPageSize.FIT) {
                pw = 595.28f
                ph = pw * img.h / img.w
                pw += options.margin.pt * 2
                ph += options.margin.pt * 2
            } else {
                pw = options.size.widthPt
                ph = options.size.heightPt
                // Orientación automática: hoja apaisada si la imagen lo es.
                if (img.w > img.h) { val t = pw; pw = ph; ph = t }
            }
            val m = options.margin.pt
            val availW = pw - 2 * m
            val availH = ph - 2 * m
            val scale = min(availW / img.w, availH / img.h)
            val dw = img.w * scale
            val dh = img.h * scale
            val dx = (pw - dw) / 2f
            val dy = (ph - dh) / 2f

            obj(pageObj(i))
            s(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${f(pw)} ${f(ph)}] " +
                    "/Resources << /XObject << /Im0 ${imageObj(i)} 0 R >> /ProcSet [/PDF /ImageC] >> " +
                    "/Contents ${contentObj(i)} 0 R >>\nendobj\n"
            )
            val content = "q\n${f(dw)} 0 0 ${f(dh)} ${f(dx)} ${f(dy)} cm\n/Im0 Do\nQ\n"
            obj(contentObj(i))
            s("<< /Length ${content.length} >>\nstream\n$content\nendstream\nendobj\n")
            obj(imageObj(i))
            s(
                "<< /Type /XObject /Subtype /Image /Width ${img.w} /Height ${img.h} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${img.jpeg.size} >>\nstream\n"
            )
            out.write(img.jpeg)
            s("\nendstream\nendobj\n")
        }

        val xref = out.count
        s("xref\n0 $total\n0000000000 65535 f \n")
        for (i in 1 until total) s(String.format(Locale.US, "%010d 00000 n \n", offsets[i] ?: 0L))
        s("trailer\n<< /Size $total /Root 1 0 R /Info 3 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.flush()
    }

    /** Cadena PDF segura (solo Latin-1, con escapes). */
    private fun pdfString(t: String): String = buildString {
        for (c in t) {
            when {
                c == '(' || c == ')' || c == '\\' -> { append('\\'); append(c) }
                c.code in 32..255 -> append(c)
                else -> append('?')
            }
        }
    }
}
