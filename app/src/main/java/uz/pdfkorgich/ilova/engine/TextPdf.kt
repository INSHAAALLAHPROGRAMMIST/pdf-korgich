package uz.pdfkorgich.ilova.engine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import java.io.File
import java.io.InputStream

/** Matn faylini A4 sahifali PDF'ga aylantiradi: şundan keyin tanlaş, qidiriş va belgi PDF'dagidek işlaydi. */
object TextPdf {
    internal const val MAX_BYTES = 600 * 1024
    private const val MARGIN = 40f
    private const val SIZE = 10f
    private const val LEADING = 14f

    fun convert(src: File, dst: File, font: () -> InputStream) {
        val (bytes, cut) = TableReader.readHead(src, MAX_BYTES)
        var text = TableReader.decodeText(bytes)
        if (cut) text += "\n\n[Fayl juda katta: faqat boşlanişi körsatildi]"
        val page = PDRectangle.A4
        val width = page.width - 2 * MARGIN
        val perPage = ((page.height - 2 * MARGIN) / LEADING).toInt()

        PDDocument().use { doc ->
            val f = font().use { PDType0Font.load(doc, it, true) }
            // belgi → eni (1000 birlikda); şriftda yöq belgi uçun null
            val widths = HashMap<Int, Float?>()
            fun widthOf(cp: Int): Float? = widths.getOrPut(cp) {
                try {
                    f.getStringWidth(String(Character.toChars(cp))) / 1000f * SIZE
                } catch (e: Exception) {
                    null
                }
            }

            val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
                .flatMap { wrap(clean(it) { cp -> widthOf(cp) != null }, width) { cp -> widthOf(cp) ?: 0f } }
            for (chunk in lines.chunked(perPage)) {
                val p = PDPage(page)
                doc.addPage(p)
                PDPageContentStream(doc, p).use { cs ->
                    cs.beginText()
                    cs.setFont(f, SIZE)
                    cs.newLineAtOffset(MARGIN, page.height - MARGIN - SIZE)
                    for (line in chunk) {
                        if (line.isNotEmpty()) cs.showText(line)
                        cs.newLineAtOffset(0f, -LEADING)
                    }
                    cs.endText()
                }
            }
            if (doc.numberOfPages == 0) doc.addPage(PDPage(page))
            doc.save(dst)
        }
    }

    /** Tab to'rt probelga, boşqaruv belgilari olib taşlanadi, şriftda yöq belgi «?» bölib qoladi. */
    internal fun clean(line: String, has: (Int) -> Boolean): String {
        val sb = StringBuilder()
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '\t'.code -> sb.append("    ")
                Character.isISOControl(cp) || cp == 0xFEFF -> Unit
                has(cp) -> sb.appendCodePoint(cp)
                else -> sb.append('?')
            }
        }
        return sb.toString()
    }

    /** Qatorni [max] enga siğadigan bö'laklarga bö'ladi: iloji bölsa probeldan, bölmasa so'z içidan. */
    internal fun wrap(line: String, max: Float, widthOf: (Int) -> Float): List<String> {
        val out = ArrayList<String>()
        var start = 0
        var i = 0
        var w = 0f
        var space = -1
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val n = Character.charCount(cp)
            val cw = widthOf(cp)
            if (w + cw > max && i > start) {
                val end = if (space > start) space else i
                out.add(line.substring(start, end).trimEnd())
                start = if (space > start) space + 1 else i
                i = start
                w = 0f
                space = -1
                continue
            }
            if (cp == ' '.code) space = i
            w += cw
            i += n
        }
        out.add(line.substring(start))
        return out
    }
}
