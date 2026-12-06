package uz.pdfkorgich.ilova.engine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream
import kotlin.math.sqrt

/**
 * OCR natijasi: bitta so'z. [rect] — köringan sahifada (0..1, v pastga). [endOfLine] — satrdagi oxirgi so'z.
 */
data class OcrWord(val text: String, val rect: NRect, val endOfLine: Boolean)

/**
 * Tanilgan matnni PDF sahifasiga körinmas qatlam qilib yozadi (text rendering mode 3, OCRmyPDF kabi):
 * sahifa körinişi özgarmaydi, lekin matn tanlanadi, nusxalanadi va qidiriladi. Har so'z OCR bergan quti
 * ichiga siğadigan qilib joylanadi, şuning uçun tanlanma sahifadagi so'zlar ustidan çiqadi.
 */
object OcrLayer {

    /** [font] — Unicode TTF (o', ö, ğ, ş, kirill harflari bölişi kerak) oqimini beradi. */
    fun apply(
        src: File,
        dst: File,
        password: String?,
        pages: Map<Int, List<OcrWord>>,
        font: () -> InputStream,
    ) {
        val doc = if (password.isNullOrEmpty()) PDDocument.load(src) else PDDocument.load(src, password)
        doc.use { d ->
            val f = font().use { PDType0Font.load(d, it, true) }
            val cache = HashMap<Int, String>()
            for ((idx, words) in pages) {
                if (idx !in 0 until d.numberOfPages || words.isEmpty()) continue
                writePage(d, d.getPage(idx), f, words, cache)
            }
            d.save(dst)
        }
    }

    private fun writePage(doc: PDDocument, page: PDPage, font: PDFont, words: List<OcrWord>, cache: HashMap<Int, String>) {
        val box = PdfEditor.boxOf(page)
        val dispW = Geometry.displayedWidth(box)
        val dispH = if (((box.rotation % 360) + 360) % 360 % 180 == 90) box.width else box.height

        // so'zlar satrlarga bölinadi (OCR özi "satr oxiri" belgisini beradi)
        val lines = ArrayList<List<OcrWord>>()
        var cur = ArrayList<OcrWord>()
        for (w in words) {
            cur.add(w)
            if (w.endOfLine) {
                lines.add(cur)
                cur = ArrayList()
            }
        }
        if (cur.isNotEmpty()) lines.add(cur)

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.beginText()
            cs.setRenderingMode(RenderingMode.NEITHER)
            for (line in lines) {
                // bir satrdagi hamma so'z bir xil balandlik va asos çizig'ida: tanlanma tekis çiqadi
                val top = median(line.map { it.rect.t })
                val bottom = median(line.map { it.rect.b })
                val lineH = bottom - top
                if (lineH * dispH < 1f) continue
                val sizePt = (lineH * dispH * 0.75f).coerceAtLeast(1f)
                val baseV = bottom - 0.22f * lineH
                cs.setFont(font, sizePt)
                for ((k, w) in line.withIndex()) {
                    val clean = sanitize(font, w.text, cache)
                    if (clean.isEmpty()) continue
                    val natural = font.getStringWidth(clean) / 1000f * sizePt
                    if (natural <= 0f) continue
                    val boxW = (w.rect.r - w.rect.l) * dispW
                    if (boxW <= 0f) continue
                    val sx = (boxW / natural).coerceIn(0.05f, 10f)
                    val o = Geometry.toUser(box, w.rect.l, baseV)
                    val right = Geometry.toUser(box, w.rect.l + 0.01f, baseV)
                    val up = Geometry.toUser(box, w.rect.l, baseV - 0.01f)
                    val (ax, ay) = unit(right.x - o.x, right.y - o.y)
                    val (bx, by) = unit(up.x - o.x, up.y - o.y)
                    cs.setTextMatrix(Matrix(ax * sx, ay * sx, bx, by, o.x, o.y))
                    // so'zlar aro bo'şliq: satr içida har so'zdan keyin probel (nusxada so'zlar yopişmasin)
                    cs.showText(if (k < line.lastIndex) "$clean " else clean)
                }
            }
            cs.endText()
        }
    }

    private fun median(xs: List<Float>): Float = xs.sorted()[xs.size / 2]

    private fun unit(x: Float, y: Float): Pair<Float, Float> {
        val len = sqrt(x * x + y * y)
        return if (len < 1e-6f) Pair(1f, 0f) else Pair(x / len, y / len)
    }

    /** Şriftda yöq belgilar PdfBox'da istisno beradi: ularni tashlab yuboradi (apostrofga o'xşaşlari ' bölib qoladi). */
    private fun sanitize(font: PDFont, s: String, cache: HashMap<Int, String>): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            sb.append(cache.getOrPut(cp) { encodable(font, cp) })
        }
        return sb.toString()
    }

    private fun encodable(font: PDFont, cp: Int): String {
        if (Character.isISOControl(cp) || Character.isWhitespace(cp)) return ""
        val s = String(Character.toChars(cp))
        if (canEncode(font, s)) return s
        val apostrophe = cp in intArrayOf(0x2BB, 0x2BC, 0x2B9, 0x2018, 0x2019, 0x201B, 0xB4, 0x60, 0x2C8)
        return if (apostrophe && canEncode(font, "'")) "'" else ""
    }

    private fun canEncode(font: PDFont, s: String): Boolean =
        try {
            font.encode(s)
            true
        } catch (e: Exception) {
            false
        }
}
