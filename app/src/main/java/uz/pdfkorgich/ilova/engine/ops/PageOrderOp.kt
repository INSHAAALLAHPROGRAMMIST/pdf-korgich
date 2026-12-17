package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import java.io.File

/**
 * Yangi tartibdagi bitta sahifa: [source] — asl hujjatdagi sahifa (0 dan), [rotateDelta] — qö'şimça aylantiriş
 * (soat strelkasi böyiça, 90 ning karrasi).
 */
data class PageItem(val source: Int, val rotateDelta: Int = 0)

/** [items] — natijadagi sahifalar tartibi. Röyxatda bölmagan asl sahifalar öçiriladi; bir sahifa köp marta kelishi mumkin. */
data class PageOrderParams(val items: List<PageItem>)

/**
 * «Sahifalar tartibi»: asl hujjatning sahifa daraxti joyida qayta tuziladi (annotatsiyalar, havolalar saqlanadi).
 * Faqat takror sahifaning ikkinçi va keyingi nusxalari `importPage` bilan olinadi (ularning annotatsiyasi asl
 * sahifaniki bilan umumiy bölib qoladi).
 */
object PageOrderOp : PdfOp<PageOrderParams> {

    override fun run(
        inputs: List<OpFile>,
        params: PageOrderParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Bitta PDF kerak")
        val items = params.items
        if (items.isEmpty()) throw OpFail.BadInput("Kamida bitta sahifa qolişi kerak")
        for (item in items) {
            if (item.rotateDelta % 90 != 0) throw OpFail.BadInput("Aylantiriş 90 darajaning karrasi bölişi kerak")
        }

        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "tartib", "pdf"))
        OpFiles.open(input, ctx.tmpDir).use { doc ->
            val n = doc.numberOfPages
            for (item in items) {
                if (item.source < 0 || item.source >= n) {
                    throw OpFail.BadInput("${item.source + 1}-sahifa yöq: hujjatda $n sahifa bor")
                }
            }
            progress.check()

            val originals = (0 until n).map { doc.getPage(it) }
            val baseRotation = originals.map { it.rotation }

            // Daraxtdan çiqarilgan sahifa ota-tugundan meros olgan qiymatlarni (öçam, resurs, aylantiriş) yöqotadi:
            // oldindan sahifaning özida aniq yozib qöyamiz.
            for (page in originals) {
                page.mediaBox = page.mediaBox
                page.cropBox = page.cropBox
                val res: PDResources? = page.resources
                if (res != null) page.resources = res
                page.rotation = page.rotation
            }

            while (doc.numberOfPages > 0) doc.removePage(doc.numberOfPages - 1)

            val used = HashSet<Int>()
            items.forEachIndexed { i, item ->
                progress.check()
                val original = originals[item.source]
                val page: PDPage = if (used.add(item.source)) {
                    doc.addPage(original)
                    original
                } else {
                    doc.importPage(original)
                }
                page.rotation = (((baseRotation[item.source] + item.rotateDelta) % 360) + 360) % 360
                progress.step(i + 1, items.size)
            }
            progress.check()
            OpFiles.save(doc, dst)
        }
        return OpOutput(listOf(dst), "${items.size} sahifa")
    }
}
