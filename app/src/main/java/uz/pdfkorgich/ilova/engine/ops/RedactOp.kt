package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import io.legere.pdfiumandroid.PdfPasswordException
import uz.pdfkorgich.ilova.engine.Geometry
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PdfEditor
import java.io.File
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Qoraytiriladigan joy: [page] — 0 dan sanalgan sahifa, [rect] — köringan sahifaga nisbatan (0..1, yuqoridan pastga). */
data class RedactArea(val page: Int, val rect: NRect)

/**
 * @param scrubDocumentInfo `true` bölsa fayl xossalari (`/Info`) va XMP metadata ham tozalanadi. Forma maydonlari va
 * qoraytirilgan sahifalarga olib boruvçi mundarija bandlari bunga boğliq emas: ular hamişa öçiriladi.
 */
data class RedactParams(val areas: List<RedactArea>, val scrubDocumentInfo: Boolean = true)

/**
 * Qoraytiriş: belgilangan sahifalar rasmga aylantiriladi, qora to'rtburçaklar rasmning özigа çiziladi va sahifa
 * şu rasm bilan TO'LIQ almaştiriladi. Natijada bu sahifalarda matn, annotatsiya va havola qolmaydi: qoraytirilgan
 * joy qaytarib bölmaydi. Qolgan sahifalar özgarmaydi, tartib saqlanadi. Asl fayl özgarmaydi.
 */
object RedactOp : PdfOp<RedactParams> {

    /** Rasm aniqligi (dpi). */
    const val DPI = 150

    override fun run(
        inputs: List<OpFile>,
        params: RedactParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Qoraytiriş uçun bitta PDF kerak")
        if (params.areas.isEmpty()) throw OpFail.BadInput("Qoraytiriladigan joy belgilanmadi")
        outDir.mkdirs()

        val byPage: Map<Int, List<NRect>> = params.areas
            .groupBy({ it.page }, { it.rect })
            .toSortedMap()

        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "qoraytirilgan", "pdf"))
        val removedPages = ArrayList<COSDictionary>()
        val widgets = ArrayList<COSDictionary>()
        var attachments = false
        OpFiles.open(input, ctx.tmpDir).use { doc ->
            val total = doc.numberOfPages
            val first = byPage.keys.first()
            val last = byPage.keys.last()
            if (first < 0 || last >= total) throw OpFail.BadInput("Hujjatda $total sahifa bor")
            for (rects in byPage.values) {
                for (r in rects) {
                    if (clampedBox(r) == null) throw OpFail.BadInput("Qoraytiriladigan joy juda kiçik")
                }
            }

            val renderer = ctx.newRenderer()
            try {
                try {
                    renderer.open(input.file, input.password)
                } catch (e: OpFail) {
                    throw e
                } catch (e: Throwable) {
                    val pw = e is PdfPasswordException || e.message?.contains("password", ignoreCase = true) == true
                    throw when {
                        pw && input.password.isNullOrEmpty() -> OpFail.NeedPassword(input.label)
                        pw -> OpFail.WrongPassword(input.label)
                        else -> OpFail.Broken(input.label)
                    }
                }

                progress.step(0, byPage.size)
                var done = 0
                for ((index, rects) in byPage) {
                    progress.check()
                    val old = doc.getPage(index)
                    widgets += RedactScrub.widgetsOf(old) // sahifa almaştirilgach annotatsiyalar yö'qoladi
                    val box = PdfEditor.boxOf(old)
                    // köringan o'lçam (/Rotate hisobga olingan): 90/270 da en va boy almaşadi
                    val wPt = Geometry.displayedWidth(box)
                    val hPt = if (wPt == box.width) box.height else box.width
                    val (pw, ph, _) = PdfToImagesOp.pixelSize(wPt, hPt, DPI)

                    var bmp = renderer.render(index, pw, ph)
                    try {
                        if (!bmp.isMutable) {
                            val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
                                ?: throw OpFail.TooBig("Sahifa rasmi xotiraga sig'madi")
                            bmp.recycle()
                            bmp = copy
                        }
                        blacken(bmp, rects)
                        val page = PDPage(PDRectangle(wPt, hPt))
                        val img = JPEGFactory.createFromImage(doc, bmp, 0.85f)
                        PDPageContentStream(doc, page).use { it.drawImage(img, 0f, 0f, wPt, hPt) }
                        doc.pages.insertBefore(page, old)
                        doc.pages.remove(old)
                        removedPages += old.cosObject
                    } finally {
                        bmp.recycle()
                    }
                    done++
                    progress.step(done, byPage.size)
                }
                progress.check()
            } finally {
                runCatching { renderer.close() }
            }
            attachments = RedactScrub.hasAttachments(doc)
            RedactScrub.run(doc, removedPages, widgets, params.scrubDocumentInfo)
            OpFiles.save(doc, dst)
        }
        // natijani qayta oçib tekşiramiz: qoraytirilgan sahifalarda matn qolgan bölsa, fayl berilmaydi
        val leftover = pagesWithText(dst, byPage.keys)
        if (leftover.isNotEmpty()) {
            dst.delete()
            throw OpFail.Unsafe("Tekşiruv ötmadi: ${leftover.size} sahifada matn qolib ketdi. Bu faylni ulaşmang; natija öçirildi.")
        }
        // forma maydoni sahifasiz (masalan /CO orqali) faylda qolib ketmaganini ham tekşiramiz
        val orphans = orphanFields(dst)
        if (orphans > 0) {
            dst.delete()
            throw OpFail.Unsafe("Tekşiruv ötmadi: $orphans ta forma maydoni (qiymati bilan) faylda qolib ketdi. Bu faylni ulaşmang; natija öçirildi.")
        }
        val warn = if (attachments) " Diqqat: faylga biriktirilgan fayllar bor, ular tozalanmadi." else ""
        return OpOutput(listOf(dst), "${byPage.size} sahifa rasmga aylantirildi. Tekşirildi: bu sahifalarda matn va faylda yashirin forma maydoni qolmadi.$warn")
    }

    /**
     * Faylda qiymati (/V) bor, lekin forma daraxtidan (`/AcroForm /Fields`) yetib bölmaydigan maydon lug'atlari soni.
     * Ular faylda yashirin matn bölib qoladi (masalan `/CO` havolasi tufayli).
     */
    internal fun orphanFields(file: File): Int =
        PDDocument.load(file).use { d ->
            val reachable = java.util.IdentityHashMap<Any, Boolean>()
            val form = d.documentCatalog.acroForm
            if (form != null) {
                for (f in form.fieldTree) reachable[f.cosObject] = true
            }
            val v = com.tom_roush.pdfbox.cos.COSName.V
            val ft = com.tom_roush.pdfbox.cos.COSName.FT
            val t = com.tom_roush.pdfbox.cos.COSName.T
            var count = 0
            for (o in d.document.objects) {
                val base = runCatching { o.getObject() }.getOrNull()
                if (base is com.tom_roush.pdfbox.cos.COSDictionary &&
                    base.containsKey(v) && (base.containsKey(ft) || base.containsKey(t)) &&
                    !reachable.containsKey(base)
                ) {
                    count++
                }
            }
            count
        }

    /** [file] ni qayta oçib, [pages] (0 dan) içida matni bor sahifalar ro'yxatini qaytaradi. */
    internal fun pagesWithText(file: File, pages: Collection<Int>): List<Int> =
        PDDocument.load(file).use { d ->
            pages.filter { index ->
                val s = PDFTextStripper()
                s.startPage = index + 1
                s.endPage = index + 1
                s.getText(d).isNotBlank()
            }
        }

    /** [r] ni 0..1 içiga qisadi va (l, t, r, b) tartibiga keltiradi; yuzi nol bölsa `null`. */
    internal fun clampedBox(r: NRect): NRect? {
        val l = min(r.l, r.r).coerceIn(0f, 1f)
        val rr = max(r.l, r.r).coerceIn(0f, 1f)
        val t = min(r.t, r.b).coerceIn(0f, 1f)
        val b = max(r.t, r.b).coerceIn(0f, 1f)
        if (rr - l <= 0f || b - t <= 0f) return null
        return NRect(l, t, rr, b)
    }

    /** Qora to'rtburçaklarni bitmap pikseliga yozadi (chetlar butun pikselga kengaytiriladi: hiç qirra qolmasin). */
    private fun blacken(bmp: Bitmap, rects: List<NRect>) {
        val canvas = Canvas(bmp)
        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        for (r in rects) {
            val c = clampedBox(r) ?: continue
            canvas.drawRect(floor(c.l * w), floor(c.t * h), ceil(c.r * w), ceil(c.b * h), paint)
        }
    }
}
