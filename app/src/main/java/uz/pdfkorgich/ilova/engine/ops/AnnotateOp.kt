package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import uz.pdfkorgich.ilova.engine.PdfEditor
import java.io.File

/** Matn kattaligi: pt hisobida. */
enum class TextSize(val pt: Float, val title: String) {
    Small(10f, "Kiçik"),
    Medium(14f, "Örta"),
    Large(20f, "Katta"),
}

/**
 * Bitta matn bloki. [page] — 0 dan; [nx], [ny] — blokning yuqori-çap burçagi, köringan sahifaga nisbatan (0..1, [ny] pastga);
 * [sizePt] — şrift o'lçami.
 */
data class TextItem(
    val page: Int,
    val nx: Float,
    val ny: Float,
    val text: String,
    val sizePt: Float = TextSize.Medium.pt,
    val color: MarkColor = MarkColor.Black,
)

data class AnnotateParams(val items: List<TextItem>)

/**
 * Sahifa mazmuniga matn yozadi (Noto Sans: özbek va kirill harflari bor). Matn sahifaning öng çetigacha qatorlarga
 * bölinadi; aylantirilgan va qirqilgan sahifada ham köringan joyda turadi. Saqlangandan keyin tahrir qilib bölmaydi.
 */
object AnnotateOp : PdfOp<AnnotateParams> {

    const val MAX_ITEMS = 100
    const val MAX_TEXT = 2000

    /** Öng çetdan qoldiriladigan bo'ş joy (pt). */
    private const val RIGHT_MARGIN = 12f

    /** Qatorlar orasi (şrift o'lçamiga nisbatan). */
    private const val LEADING = 1.25f

    override fun run(
        inputs: List<OpFile>,
        params: AnnotateParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.firstOrNull() ?: throw OpFail.BadInput("Avval PDF tanlang")
        if (params.items.isEmpty()) throw OpFail.BadInput("Avval matn qöşing")
        if (params.items.size > MAX_ITEMS) throw OpFail.BadInput("Matn bloki $MAX_ITEMS tadan oşmasin")

        return OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            if (total == 0) throw OpFail.Broken(input.label)
            for (it in params.items) {
                if (it.page !in 0 until total) throw OpFail.BadInput("«${it.page + 1}»: hujjatda $total sahifa bor")
            }
            val font = ctx.font().use { PDType0Font.load(doc, it, true) }

            val byPage = params.items.groupBy { it.page }.toSortedMap()
            var written = 0
            for ((k, entry) in byPage.entries.withIndex()) {
                progress.check()
                val page = doc.getPage(entry.key)
                val box = PdfEditor.boxOf(page)
                val (dw, dh) = MarkSupport.displayed(box)

                // (matritsa, rang, qator) ro'yxati: avval hammasi hisoblanadi, keyin bir oqimda yoziladi
                val lines = mutableListOf<Triple<com.tom_roush.pdfbox.util.Matrix, MarkColor, Pair<String, Float>>>()
                for (item in entry.value) {
                    val size = item.sizePt.coerceIn(4f, 72f)
                    val paragraphs = item.text.take(MAX_TEXT).split('\n').map { MarkSupport.clean(font, it) }
                    if (paragraphs.all { it.isEmpty() }) continue

                    val maxW = maxOf(dw - RIGHT_MARGIN - maxOf(0f, item.nx * dw), size * 3f).coerceAtMost(dw)
                    val x = (item.nx * dw).coerceIn(0f, maxOf(0f, dw - maxW))
                    var y = item.ny.coerceIn(0f, 1f) * dh + MarkSupport.CAP * size
                    for (para in paragraphs) {
                        if (para.isEmpty()) {
                            y += size * LEADING
                            continue
                        }
                        for (line in wrap(font, para, size, maxW)) {
                            if (y > dh) throw OpFail.BadInput("${entry.key + 1}-sahifada matn sig'madi. Yuqoriroq qöying yoki qisqartiring.")
                            lines += Triple(MarkSupport.matrixAt(box, x, y, 0f), item.color, Pair(line, size))
                            y += size * LEADING
                        }
                    }
                    written++
                }

                if (lines.isNotEmpty()) {
                    PDPageContentStream(doc, page, AppendMode.APPEND, true, true).use { cs ->
                        for ((m, c, ls) in lines) {
                            cs.setNonStrokingColor(c.r, c.g, c.b)
                            cs.beginText()
                            cs.setFont(font, ls.second)
                            cs.setTextMatrix(m)
                            cs.showText(ls.first)
                            cs.endText()
                        }
                    }
                }
                progress.step(k + 1, byPage.size)
            }
            if (written == 0) throw OpFail.BadInput("Matn böş")
            progress.check()
            val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "yozuvli", "pdf"))
            OpFiles.save(doc, dst)
            OpOutput(listOf(dst), "Matn qöyildi: $written blok")
        }
    }

    /** Bir qatorli [text] ni eni [maxW] dan oşmaydigan qatorlarga böladi (so'z çegarasida; uzun so'z harfma-harf). */
    internal fun wrap(font: PDFont, text: String, size: Float, maxW: Float): List<String> {
        val out = mutableListOf<String>()
        var cur = ""
        for (word in text.split(' ')) {
            if (word.isEmpty()) continue
            val tryLine = if (cur.isEmpty()) word else "$cur $word"
            if (MarkSupport.width(font, tryLine, size) <= maxW) {
                cur = tryLine
                continue
            }
            if (cur.isNotEmpty()) {
                out += cur
                cur = ""
            }
            // so'zning özi sig'masa, harfma-harf bölinadi
            var piece = ""
            for (ch in word) {
                val next = piece + ch
                if (piece.isNotEmpty() && MarkSupport.width(font, next, size) > maxW) {
                    out += piece
                    piece = ch.toString()
                } else {
                    piece = next
                }
            }
            cur = piece
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }
}
