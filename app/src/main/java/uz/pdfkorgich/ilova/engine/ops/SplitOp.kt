package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import java.io.File

/**
 * [ranges] — 0 dan sanalgan, ikkala uçi kiritilgan oraliqlar (yozilgan tartibda, takror mumkin).
 * [separate] `false` bölsa, hamma oraliqdagi sahifalar BITTA faylga yiğiladi; `true` bölsa, har oraliq alohida fayl.
 */
data class SplitParams(val ranges: List<IntRange>, val separate: Boolean = false)

/** «Böliş va ajratiş»: bitta PDF'dan sahifalarni ajratadi yoki bölaklarga böladi. Mundarija va havola manzillari saqlanmaydi. */
object SplitOp : PdfOp<SplitParams> {

    /** Nomda oraliqlar juda uzun bölib ketmasin. */
    private const val MAX_LABEL = 40

    override fun run(
        inputs: List<OpFile>,
        params: SplitParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (inputs.size != 1) throw OpFail.BadInput("Bitta PDF tanlang")
        if (params.ranges.isEmpty()) throw OpFail.BadInput("Sahifa oraliğini kiriting. Masalan: 1-3, 7")
        val input = inputs[0]
        outDir.mkdirs()

        return OpFiles.open(input, ctx.tmpDir).use { src ->
            val total = src.numberOfPages
            for (r in params.ranges) {
                if (r.first < 0 || r.last >= total || r.isEmpty()) {
                    throw OpFail.BadInput("«${PageRanges.label(r)}»: hujjatda $total sahifa bor")
                }
            }

            // har fayl uçun (nom qismi, sahifalar ro'yxati)
            val jobs: List<Pair<String, List<Int>>> = if (params.separate) {
                params.ranges.map { PageRanges.label(it) to it.toList() }
            } else {
                val pages = params.ranges.flatMap { it.toList() }
                val joined = params.ranges.joinToString("_") { PageRanges.label(it) }
                listOf((if (joined.length <= MAX_LABEL) joined else "ajratma") to pages)
            }

            val pageCount = jobs.sumOf { it.second.size }
            var done = 0
            progress.step(0, pageCount)
            val outFiles = ArrayList<File>()
            for ((part, pages) in jobs) {
                val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, part, "pdf"))
                PDDocument().use { out ->
                    for (p in pages) {
                        val imported = out.importPage(src.getPage(p))
                        detachPageLinks(imported)
                        done++
                        progress.step(done, pageCount)
                        progress.check()
                    }
                    OpFiles.save(out, dst)
                }
                outFiles.add(dst)
            }

            val note = if (outFiles.size == 1) "$pageCount sahifa" else "${outFiles.size} ta fayl"
            OpOutput(outFiles, note)
        }
    }

    /**
     * Annotatsiyalarning boşqa sahifalarga havolasini uzadi (PdfBox `Splitter` kabi): aks holda saqlaşda butun
     * manba hujjat natijaga ergaşib kirib, fayl juda kattalaşib ketadi. Havolaning töğri manzili yöqoladi.
     */
    private fun detachPageLinks(page: PDPage) {
        val annots = try {
            page.annotations
        } catch (e: Exception) {
            return
        }
        for (a in annots) {
            try {
                if (a is PDAnnotationLink) {
                    val dest = a.destination ?: (a.action as? PDActionGoTo)?.destination
                    if (dest is PDPageDestination) dest.setPage(null)
                } else {
                    a.setPage(null)
                }
            } catch (e: Exception) {
                // buzuq annotatsiya: qoldiramiz
            }
        }
    }
}
