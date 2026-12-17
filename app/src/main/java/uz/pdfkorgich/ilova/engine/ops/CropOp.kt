package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.File
import uz.pdfkorgich.ilova.engine.Geometry
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PageBox
import uz.pdfkorgich.ilova.engine.PdfEditor
import kotlin.math.max
import kotlin.math.min

/**
 * [rect] — köringan sahifaga nisbatan (0..1, çapdan o'ngga, yuqoridan pastga); har sahifaga o'z o'lçami,
 * aylanişi va hozirgi köringan qismi (cropBox) bo'yiça qöllanadi. [pages] — 0 dan sanalgan sahifalar; `null` — hammasi.
 */
data class CropParams(val rect: NRect, val pages: List<Int>? = null)

/**
 * Qirqiş: sahifaning cropBox'ini özgartiradi. Mazmun öçirilmaydi, faqat köringan qismi kiçrayadi.
 * Natija har doim mediaBox içida; eni va boyi kamida [MIN_SIDE_PT].
 */
object CropOp : PdfOp<CropParams> {

    /** Natijaning eng kiçik tomoni (PDF nuqtasida). */
    const val MIN_SIDE_PT = 10f

    override fun run(
        inputs: List<OpFile>,
        params: CropParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Qirqiş uçun bitta PDF kerak")
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "qirqilgan", "pdf"))
        OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            val targets: List<Int> = (params.pages ?: (0 until total).toList()).distinct().sorted()
            if (targets.isEmpty()) throw OpFail.BadInput("Sahifa tanlanmadi")
            if (targets.first() < 0 || targets.last() >= total) {
                throw OpFail.BadInput("Hujjatda $total sahifa bor")
            }
            progress.step(0, targets.size)
            targets.forEachIndexed { i, index ->
                progress.check()
                val page = doc.getPage(index)
                val newBox = cropBoxFor(PdfEditor.boxOf(page), page.mediaBox, params.rect)
                    ?: throw OpFail.BadInput("${index + 1}-sahifada soha juda kiçik")
                page.cropBox = newBox
                progress.step(i + 1, targets.size)
            }
            progress.check()
            OpFiles.save(doc, dst)
        }
        val n = params.pages?.distinct()?.size ?: -1
        val note = (if (n < 0) "Hamma sahifa qirqildi. " else "$n sahifa qirqildi. ") +
            "Qirqilgan joydagi matn faylda qoladi."
        return OpOutput(listOf(dst), note)
    }

    /**
     * Köringan sahifa uçun [rect] ni PDF fazosidagi to'rtburçakka aylantiradi: [box] — sahifaning hozirgi köringan qismi
     * (`PdfEditor.boxOf`: cropBox, yöq bölsa mediaBox), [media] — mediaBox. Natija [media] bilan kesiştiriladi; tomonlari
     * [MIN_SIDE_PT] dan kiçik bölsa `null`.
     */
    internal fun cropBoxFor(box: PageBox, media: PDRectangle, rect: NRect): PDRectangle? {
        val l = rect.l.coerceIn(0f, 1f)
        val t = rect.t.coerceIn(0f, 1f)
        val r = rect.r.coerceIn(0f, 1f)
        val b = rect.b.coerceIn(0f, 1f)
        val p1 = Geometry.toUser(box, min(l, r), min(t, b))
        val p2 = Geometry.toUser(box, max(l, r), max(t, b))
        val x0 = max(min(p1.x, p2.x), media.lowerLeftX)
        val x1 = min(max(p1.x, p2.x), media.upperRightX)
        val y0 = max(min(p1.y, p2.y), media.lowerLeftY)
        val y1 = min(max(p1.y, p2.y), media.upperRightY)
        if (x1 - x0 < MIN_SIDE_PT || y1 - y0 < MIN_SIDE_PT) return null
        return PDRectangle(x0, y0, x1 - x0, y1 - y0)
    }
}
