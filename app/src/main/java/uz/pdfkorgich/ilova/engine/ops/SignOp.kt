package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import uz.pdfkorgich.ilova.engine.Geometry
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PdfEditor
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Imzo çizig'ining nuqtasi: imzo qutisida 0..1 (çapdan o'ngga, yuqoridan pastga). */
data class SignPt(val x: Float, val y: Float)

/**
 * [strokes] — imzo çiziqlari (har biri nuqtalar ro'yxati), nuqtalar [0..1]×[0..1] imzo qutisida;
 * [aspect] — imzoning eni/boyi nisbati (qutiga sığdirilganda saqlanadi).
 * [rect] — imzo joyi, köringan sahifaga nisbatan (0..1). [pages] — 0 dan sanalgan sahifalar; `null` — hammasi.
 */
data class SignParams(
    val strokes: List<List<SignPt>>,
    val aspect: Float,
    val rect: NRect,
    val pages: List<Int>? = null,
    val color: MarkColor = MarkColor.Black,
)

/**
 * Imzo: qo'lda çizilgan imzoni sahifa(lar) mazmuniga vektor çiziq qilib qöşadi. Bu elektron çizma imzo,
 * kriptografik emas. Joy köringan sahifaga nisbatan; aylantirilgan va cropBox'li sahifada ham töğri tuşadi.
 */
object SignOp : PdfOp<SignParams> {

    /**
     * Xom çiziqlarni (istalgan koordinatada) 0..1 qutiga keltiradi. Qaytadi: normallaşgan çiziqlar va eni/boyi nisbati;
     * nuqta bölmasa `null`. Juda yupqa (to'g'ri çiziq, nuqta) imzo uçun eng kiçik nisbat 1:20 gaça saqlanadi.
     */
    fun normalise(raw: List<List<SignPt>>): Pair<List<List<SignPt>>, Float>? {
        val all = raw.flatten()
        if (all.isEmpty()) return null
        val minX = all.minOf { it.x }
        val maxX = all.maxOf { it.x }
        val minY = all.minOf { it.y }
        val maxY = all.maxOf { it.y }
        val ext = max(max(maxX - minX, maxY - minY), 1e-3f)
        val bw = max(maxX - minX, ext * 0.05f)
        val bh = max(maxY - minY, ext * 0.05f)
        val out = raw.filter { it.isNotEmpty() }.map { s -> s.map { SignPt((it.x - minX) / bw, (it.y - minY) / bh) } }
        return Pair(out, bw / bh)
    }

    override fun run(
        inputs: List<OpFile>,
        params: SignParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Imzo uçun bitta PDF kerak")
        val strokes = params.strokes.filter { it.isNotEmpty() }
        if (strokes.isEmpty()) throw OpFail.BadInput("Avval imzo çizing")
        if (!(params.aspect > 0f) || params.aspect.isInfinite()) throw OpFail.BadInput("Imzo ölçami töğri emas")
        val rect = NRect(
            min(params.rect.l, params.rect.r).coerceIn(0f, 1f),
            min(params.rect.t, params.rect.b).coerceIn(0f, 1f),
            max(params.rect.l, params.rect.r).coerceIn(0f, 1f),
            max(params.rect.t, params.rect.b).coerceIn(0f, 1f),
        )
        if (rect.width <= 0f || rect.height <= 0f) throw OpFail.BadInput("Imzo joyini belgilang")

        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "imzolangan", "pdf"))
        val done = OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            if (total == 0) throw OpFail.Broken(input.label)
            val targets: List<Int> = (params.pages ?: (0 until total).toList()).distinct().sorted()
            if (targets.isEmpty()) throw OpFail.BadInput("Sahifa tanlanmadi")
            if (targets.first() < 0 || targets.last() >= total) {
                throw OpFail.BadInput("Hujjatda $total sahifa bor")
            }
            val c = params.color
            progress.step(0, targets.size)
            targets.forEachIndexed { i, index ->
                progress.check()
                val page = doc.getPage(index)
                val box = PdfEditor.boxOf(page)
                val (dw, dh) = MarkSupport.displayed(box)
                // imzo qutisi (PDF birligida) va unga nisbatni saqlab sığdirilgan imzo
                val rw = rect.width * dw
                val rh = rect.height * dh
                val inkW: Float
                val inkH: Float
                if (rw / rh > params.aspect) {
                    inkH = rh
                    inkW = rh * params.aspect
                } else {
                    inkW = rw
                    inkH = rw / params.aspect
                }
                val cu = (rect.l + rect.r) / 2f
                val cv = (rect.t + rect.b) / 2f
                val pen = (0.012f * max(inkW, inkH)).coerceIn(0.7f, 4f)

                PDPageContentStream(doc, page, AppendMode.APPEND, true, true).use { cs ->
                    cs.setStrokingColor(c.r, c.g, c.b)
                    cs.setLineWidth(pen)
                    cs.setLineCapStyle(1)
                    cs.setLineJoinStyle(1)
                    for (s in strokes) {
                        for ((k, p) in s.withIndex()) {
                            val u = cu + (p.x.coerceIn(0f, 1f) - 0.5f) * inkW / dw
                            val v = cv + (p.y.coerceIn(0f, 1f) - 0.5f) * inkH / dh
                            val pt = Geometry.toUser(box, u, v)
                            if (k == 0) cs.moveTo(pt.x, pt.y) else cs.lineTo(pt.x, pt.y)
                        }
                        // bitta nuqtali çiziq: yumaloq uç bilan nuqta çiziladi
                        if (s.size == 1) {
                            val p = s[0]
                            val u = cu + (p.x.coerceIn(0f, 1f) - 0.5f) * inkW / dw
                            val v = cv + (p.y.coerceIn(0f, 1f) - 0.5f) * inkH / dh
                            val pt = Geometry.toUser(box, u, v)
                            cs.lineTo(pt.x, pt.y)
                        }
                        cs.stroke()
                    }
                }
                progress.step(i + 1, targets.size)
            }
            progress.check()
            OpFiles.save(doc, dst)
            targets.size
        }
        return OpOutput(listOf(dst), "Imzo qöyildi: $done sahifa. Bu elektron çizma imzo, kriptografik emas.")
    }
}
