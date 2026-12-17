package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.util.Matrix
import uz.pdfkorgich.ilova.engine.ImagePdf
import java.io.File

/** Rasm sahifasining o'lçami: A4 (rasm siğdiriladi) yoki rasmning özi (150 dpi). */
enum class ImagePageSize { A4, Original }

/** A4 sahifada rasm atrofidagi çet (punkt, 1 pt = 1/72 dyuym). */
enum class ImageMargin(val points: Float) { None(0f), Small(24f), Large(48f) }

/**
 * [imagesOnly] — «Rasmlardan PDF» ekrani: faqat rasm qabul qilinadi, 1 ta rasm ham yetadi.
 * Aks holda («Birlaştiriş») PDF va rasm aralaş bölishi mumkin, kamida 2 ta fayl kerak.
 */
data class MergeParams(
    val imagesOnly: Boolean = false,
    val pageSize: ImagePageSize = ImagePageSize.A4,
    val margin: ImageMargin = ImageMargin.Small,
)

/**
 * Birlaştiriş va Rasmlardan PDF: kirişlarni körsatilgan tartibda bitta PDF'ga yiğadi.
 * Rasm → ImagePdf bilan bir sahifali PDF (A4 tanlansa, hoşiyali markazlanadi); parolli PDF avval parolsiz nusxaga
 * aylantiriladi (PDFMergerUtility parol qabul qilmaydi). Vaqtinçalik fayllar `tmpDir/merge` da, oxirida öçiriladi.
 */
object MergeOp : PdfOp<MergeParams> {

    const val OUT_NAME = "birlaşgan.pdf"

    override fun run(
        inputs: List<OpFile>,
        params: MergeParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (inputs.isEmpty()) {
            throw OpFail.BadInput(if (params.imagesOnly) "Rasm tanlang" else "Kamida 2 ta fayl kerak")
        }
        if (!params.imagesOnly && inputs.size < 2) throw OpFail.BadInput("Kamida 2 ta fayl kerak")

        val work = File(ctx.tmpDir, "merge")
        work.deleteRecursively()
        work.mkdirs()
        outDir.mkdirs()
        val dst = OpFiles.uniqueIn(outDir, OUT_NAME)
        var ok = false
        return try {
            val total = inputs.size + 1
            val sources = ArrayList<File>(inputs.size)
            var pages = 0

            for ((i, f) in inputs.withIndex()) {
                progress.check()
                if (ImagePdf.isImage(f.file)) {
                    val part = File(work, "p%03d.pdf".format(i))
                    pages += imageToPart(f, params, part, work, i)
                    sources.add(part)
                } else {
                    if (params.imagesOnly) throw OpFail.BadInput("«${f.label}» rasm emas. Faqat JPG yoki PNG tanlang.")
                    val (src, n) = pdfToPart(f, work, i, ctx)
                    pages += n
                    sources.add(src)
                }
                progress.step(i + 1, total)
            }

            progress.check()
            val util = PDFMergerUtility()
            for (s in sources) util.addSource(s)
            util.destinationFileName = dst.path
            util.mergeDocuments(MemoryUsageSetting.setupTempFileOnly().setTempDir(ctx.tmpDir))
            progress.step(total, total)
            ok = true
            OpOutput(listOf(dst), "${inputs.size} ta fayl birlaştirildi, $pages sahifa")
        } finally {
            work.deleteRecursively()
            if (!ok) dst.delete()
        }
    }

    /** Rasmni bir sahifali PDF'ga aylantiradi ([part]); sahifalar sonini (1) qaytaradi. */
    private fun imageToPart(f: OpFile, params: MergeParams, part: File, work: File, index: Int): Int {
        try {
            if (params.pageSize == ImagePageSize.A4) {
                val raw = File(work, "r%03d.pdf".format(index))
                ImagePdf.convert(f.file, raw)
                fitToA4(raw, part, params.margin.points)
                raw.delete()
            } else {
                ImagePdf.convert(f.file, part)
            }
        } catch (e: Exception) {
            throw OpFail.Broken(f.label)
        }
        return 1
    }

    /**
     * PDF'ni tekşiradi va PDFMergerUtility uçun parolsiz fayl qaytaradi: himoyasiz bölsa asl nusxaning özi
     * (nusxalanmaydi), himoyali bölsa [work] dagi parolsiz nusxa. Ikkinçi qiymat — sahifalar soni.
     */
    private fun pdfToPart(f: OpFile, work: File, index: Int, ctx: OpContext): Pair<File, Int> {
        OpFiles.open(f, ctx.tmpDir).use { doc ->
            val n = doc.numberOfPages
            if (!doc.isEncrypted) return f.file to n
            val copy = File(work, "d%03d.pdf".format(index))
            OpFiles.save(doc, copy)
            return copy to n
        }
    }

    /**
     * Bir sahifali [src] ni A4 sahifaga (rasm yotiq bölsa, yotiq A4) hoşiya [margin] bilan siğdirib markazlaydi.
     * Sahifa mazmuni özgarmaydi: boşiga «cm» qöyiladi, MediaBox/CropBox almaştiriladi.
     */
    internal fun fitToA4(src: File, dst: File, margin: Float) {
        PDDocument.load(src).use { doc ->
            val page = doc.getPage(0)
            val box = page.mediaBox
            val w = box.width
            val h = box.height
            val a4 = PDRectangle.A4
            val target = if (w > h) PDRectangle(a4.height, a4.width) else PDRectangle(a4.width, a4.height)
            val availW = (target.width - 2 * margin).coerceAtLeast(1f)
            val availH = (target.height - 2 * margin).coerceAtLeast(1f)
            val s = minOf(availW / w, availH / h)
            val dx = (target.width - w * s) / 2f - box.lowerLeftX * s
            val dy = (target.height - h * s) / 2f - box.lowerLeftY * s
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.PREPEND, true, false).use { cs ->
                cs.transform(Matrix(s, 0f, 0f, s, dx, dy))
            }
            page.mediaBox = target
            page.cropBox = target
            doc.save(dst)
        }
    }
}
