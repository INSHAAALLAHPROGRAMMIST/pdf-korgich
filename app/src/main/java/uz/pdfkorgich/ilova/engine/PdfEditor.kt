package uz.pdfkorgich.ilova.engine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * PDF'ni özgartiriş (PdfBox). Asl fayl [src] ga tegilmaydi: natija [dst] ga yoziladi.
 *
 * Belgilar (highlight) — haqiqiy PDF annotatsiyasi: boşqa körgiçlarda ham körinadi va ularda öçirsa bölardi.
 * Çizmalar — sahifa mazmuniga qöşiladi (boşqa körgiçlarda ham körinadi, lekin öçirib bölmaydi).
 */
object PdfEditor {

    private fun load(file: File, password: String?): PDDocument =
        if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password)

    internal fun boxOf(page: PDPage): PageBox {
        val r = page.cropBox ?: page.mediaBox
        return PageBox(r.lowerLeftX, r.lowerLeftY, r.width, r.height, page.rotation)
    }

    fun applyEdits(
        src: File,
        dst: File,
        password: String?,
        highlights: List<Highlight>,
        strokes: List<Stroke>,
    ) {
        load(src, password).use { doc ->
            val pageCount = doc.numberOfPages
            for (h in highlights) {
                if (h.page !in 0 until pageCount || h.rects.isEmpty()) continue
                addHighlight(doc.getPage(h.page), h)
            }
            for ((pageIdx, list) in strokes.groupBy { it.page }) {
                if (pageIdx !in 0 until pageCount) continue
                drawStrokes(doc, doc.getPage(pageIdx), list)
            }
            doc.save(dst)
        }
    }

    private fun addHighlight(page: PDPage, h: Highlight) {
        val box = boxOf(page)
        val quads = FloatArray(8 * h.rects.size)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        h.rects.forEachIndexed { i, r ->
            val a = Geometry.toUser(box, r.l, r.t)
            val b = Geometry.toUser(box, r.r, r.b)
            val left = min(a.x, b.x)
            val right = max(a.x, b.x)
            val bottom = min(a.y, b.y)
            val top = max(a.y, b.y)
            // PDF standarti: yuqori-çap, yuqori-o'ng, past-çap, past-o'ng
            val q = floatArrayOf(left, top, right, top, left, bottom, right, bottom)
            q.copyInto(quads, i * 8)
            minX = min(minX, left)
            minY = min(minY, bottom)
            maxX = max(maxX, right)
            maxY = max(maxY, top)
        }
        val ann = PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT)
        ann.quadPoints = quads
        ann.rectangle = PDRectangle(minX, minY, maxX - minX, maxY - minY)
        ann.color = PDColor(rgb(h.color), PDDeviceRGB.INSTANCE)
        ann.isPrinted = true
        // Körinişi (appearance stream) bölmasa ba'zi körgiçlar belgini çizmaydi
        runCatching { ann.constructAppearances() }
        val list = page.annotations
        list.add(ann)
        page.annotations = list
    }

    private fun drawStrokes(doc: PDDocument, page: PDPage, list: List<Stroke>) {
        val box = boxOf(page)
        val dispW = Geometry.displayedWidth(box)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            for (s in list) {
                if (s.points.isEmpty()) continue
                val c = s.color
                cs.setStrokingColor((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                cs.setLineWidth(max(0.3f, s.width * dispW))
                cs.setLineCapStyle(1)
                cs.setLineJoinStyle(1)
                val first = Geometry.toUser(box, s.points[0].x, s.points[0].y)
                cs.moveTo(first.x, first.y)
                if (s.points.size == 1) {
                    cs.lineTo(first.x, first.y) // bitta nuqta: yumaloq uç bilan dög'ça
                } else {
                    for (i in 1 until s.points.size) {
                        val p = Geometry.toUser(box, s.points[i].x, s.points[i].y)
                        cs.lineTo(p.x, p.y)
                    }
                }
                cs.stroke()
            }
        }
    }

    /** [delta] — 90 ning ukratnisi (soat strelkasi bölib). */
    fun rotatePage(src: File, dst: File, password: String?, index: Int, delta: Int) {
        load(src, password).use { doc ->
            val page = doc.getPage(index)
            page.rotation = (((page.rotation + delta) % 360) + 360) % 360
            doc.save(dst)
        }
    }

    fun deletePage(src: File, dst: File, password: String?, index: Int) {
        load(src, password).use { doc ->
            require(doc.numberOfPages > 1) { "Oxirgi sahifani öçirib bölmaydi" }
            doc.removePage(index)
            doc.save(dst)
        }
    }

    private fun rgb(color: Int): FloatArray = floatArrayOf(
        ((color shr 16) and 0xFF) / 255f,
        ((color shr 8) and 0xFF) / 255f,
        (color and 0xFF) / 255f,
    )
}
