package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import uz.pdfkorgich.ilova.engine.PdfEditor
import java.io.File
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Matn uzunligi: çiziq bo'ylab bo'sh joyning qançalik qismini egallaydi. */
enum class WatermarkSize(val fraction: Float, val title: String) {
    Small(0.35f, "Kiçik"),
    Medium(0.6f, "Örta"),
    Large(0.85f, "Katta"),
}

/** [Over] — sahifa mazmuni ustiga, [Under] — ostiga (mazmun o'zi to'liq oq fonli bölsa, körinmay qolişi mümkin). */
enum class WatermarkLayer { Over, Under }

/**
 * [text] — suv belgisi matni (bir qatorga keltiriladi). [angle] — 0 yoki 45 gradus (soat strelkasiga qarşi).
 * [opacity] — 0.1..1.0 (1.0 — to'liq quyuq). [pages] — sahifa oraliği; bo'ş — hamma sahifa.
 */
data class WatermarkParams(
    val text: String,
    val angle: Int = 45,
    val opacity: Float = 0.3f,
    val size: WatermarkSize = WatermarkSize.Medium,
    val layer: WatermarkLayer = WatermarkLayer.Over,
    val pages: String = "",
    val color: MarkColor = MarkColor.Gray,
)

/**
 * Sahifalarga matn suv belgisi qöyadi (sahifa markazida). Belgi sahifa mazmuniga qöşiladi: saqlangandan keyin
 * öçirib bölmaydi. 1-versiyada rasm suv belgisi va takrorlangan to'r yöq.
 */
object WatermarkOp : PdfOp<WatermarkParams> {

    const val MAX_TEXT = 100

    override fun run(
        inputs: List<OpFile>,
        params: WatermarkParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.firstOrNull() ?: throw OpFail.BadInput("Avval PDF tanlang")
        if (params.text.isBlank()) throw OpFail.BadInput("Matn kiriting")
        if (params.angle != 0 && params.angle != 45) throw OpFail.BadInput("Burçak 0 yoki 45 gradus bölişi kerak")
        val opacity = params.opacity.coerceIn(0.1f, 1f)

        return OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            if (total == 0) throw OpFail.Broken(input.label)
            val selected = MarkSupport.selectPages(params.pages, total)
            val font = ctx.font().use { PDType0Font.load(doc, it, true) }
            val text = MarkSupport.clean(font, params.text.trim().take(MAX_TEXT))
            if (text.isEmpty()) throw OpFail.BadInput("Matn kiriting")
            val unit = MarkSupport.width(font, text, 1f)
            if (unit <= 0f) throw OpFail.BadInput("Matn kiriting")

            val gs = PDExtendedGraphicsState()
            gs.setNonStrokingAlphaConstant(opacity)
            gs.setStrokingAlphaConstant(opacity)
            val mode = if (params.layer == WatermarkLayer.Over) AppendMode.APPEND else AppendMode.PREPEND
            val c = params.color
            val th = Math.toRadians(params.angle.toDouble())
            val cs0 = cos(th).toFloat()
            val sn0 = sin(th).toFloat()

            for ((k, idx) in selected.withIndex()) {
                progress.check()
                val page = doc.getPage(idx)
                val box = PdfEditor.boxOf(page)
                val (dw, dh) = MarkSupport.displayed(box)
                // matn uzunligi: 0° da sahifa eni, 45° da kiçik tomonning çiziq bo'ylab uzunligi
                val room = if (params.angle == 0) dw else min(dw, dh) * 1.2f
                val fontSize = (room * params.size.fraction / unit).coerceIn(4f, 400f)
                val w = unit * fontSize
                val halfH = MarkSupport.CAP * fontSize / 2f
                // matn markazi sahifa markaziga tüşadi: boşlanğich nuqta = markaz − R(θ)·(w/2, halfH)
                val offRight = -(cs0 * w / 2f - sn0 * halfH)
                val offUp = -(sn0 * w / 2f + cs0 * halfH)
                val x = dw / 2f + offRight
                val y = dh / 2f - offUp
                val m = MarkSupport.matrixAt(box, x, y, params.angle.toFloat())

                PDPageContentStream(doc, page, mode, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(c.r, c.g, c.b)
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.setTextMatrix(m)
                    cs.showText(text)
                    cs.endText()
                    cs.restoreGraphicsState()
                }
                progress.step(k + 1, selected.size)
            }
            progress.check()
            val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "belgili", "pdf"))
            OpFiles.save(doc, dst)
            OpOutput(listOf(dst), "Suv belgisi qöyildi: ${selected.size} sahifa")
        }
    }
}
