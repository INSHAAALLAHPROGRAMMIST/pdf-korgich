package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import uz.pdfkorgich.ilova.engine.PdfEditor
import java.io.File

/** Raqam yozilişi: «1», «1 / N», «— 1 —». */
enum class NumberStyle(val title: String) {
    Plain("1"),
    OfTotal("1 / N"),
    Dashed("— 1 —"),
}

/**
 * [start] — birinçi raqamlanadigan sahifaning raqami; keyingilari birdan oşib boradi.
 * [pages] — sahifa oraliği («1-3, 7»); bo'ş — hamma sahifa. [fontSize] va [margin] — pt.
 */
data class PageNumbersParams(
    val spot: MarkSpot = MarkSpot.BottomCenter,
    val style: NumberStyle = NumberStyle.Plain,
    val start: Int = 1,
    val pages: String = "",
    val fontSize: Float = 10f,
    val margin: Float = 36f,
    val color: MarkColor = MarkColor.Black,
)

/**
 * Sahifalarga raqam qöyadi. Raqam sahifa mazmuniga qöşiladi (aylantirilgan va qirqilgan sahifada ham
 * körinadigan joyda turadi). Oraliq berilsa, raqam faqat şu sahifalarga qöyiladi va [PageNumbersParams.start]
 * dan boşlab oşib boradi: «1 / N» dagi N — oxirgi qöyilgan raqam.
 */
object PageNumbersOp : PdfOp<PageNumbersParams> {

    const val MAX_START = 99999

    override fun run(
        inputs: List<OpFile>,
        params: PageNumbersParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.firstOrNull() ?: throw OpFail.BadInput("Avval PDF tanlang")
        if (params.start < 0 || params.start > MAX_START) {
            throw OpFail.BadInput("Boşlanğiç raqam 0 dan $MAX_START gaça bölişi kerak")
        }
        val size = params.fontSize.coerceIn(4f, 72f)
        val margin = params.margin.coerceIn(0f, 200f)

        return OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            if (total == 0) throw OpFail.Broken(input.label)
            val selected = MarkSupport.selectPages(params.pages, total)
            val last = params.start + selected.size - 1
            val font = ctx.font().use { PDType0Font.load(doc, it, true) }
            val c = params.color

            for ((k, idx) in selected.withIndex()) {
                progress.check()
                val page = doc.getPage(idx)
                val box = PdfEditor.boxOf(page)
                val (dw, dh) = MarkSupport.displayed(box)
                val n = params.start + k
                val label = when (params.style) {
                    NumberStyle.Plain -> "$n"
                    NumberStyle.OfTotal -> "$n / $last"
                    NumberStyle.Dashed -> "— $n —"
                }
                val text = MarkSupport.clean(font, label)
                val w = MarkSupport.width(font, text, size)
                val cap = MarkSupport.CAP * size

                val x = when (params.spot.col) {
                    0 -> margin
                    1 -> (dw - w) / 2f
                    else -> dw - margin - w
                }.coerceIn(0f, maxOf(0f, dw - w))
                val y = when (params.spot.row) {
                    0 -> margin + cap
                    1 -> (dh + cap) / 2f
                    else -> dh - margin
                }.coerceIn(cap, maxOf(cap, dh))

                val m = MarkSupport.matrixAt(box, x, y, 0f)
                PDPageContentStream(doc, page, AppendMode.APPEND, true, true).use { cs ->
                    cs.setNonStrokingColor(c.r, c.g, c.b)
                    cs.beginText()
                    cs.setFont(font, size)
                    cs.setTextMatrix(m)
                    cs.showText(text)
                    cs.endText()
                }
                progress.step(k + 1, selected.size)
            }
            progress.check()
            val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "raqamli", "pdf"))
            OpFiles.save(doc, dst)
            OpOutput(listOf(dst), "Raqam qöyildi: ${selected.size} sahifa")
        }
    }
}
