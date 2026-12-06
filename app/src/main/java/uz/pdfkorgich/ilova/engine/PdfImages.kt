package uz.pdfkorgich.ilova.engine

import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.Closeable
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Sahifadagi rasmlarning joyini topadi (Sumatra/MuPDF kabi: sahifa mazmunini o'qib, har bir rasm
 * qayerga çizilganini aniqlaydi). Rasm özi bu yerda dekodlanmaydi, faqat joyi va o'lçami olinadi.
 * Nusxani keyin Pdfium şu joyni çizib beradi.
 *
 * Hujjat birinçi so'rovda yuklanadi va keyingi so'rovlar uçun oçiq qoladi.
 */
class PdfImages(private val file: File, private val password: String?) : Closeable {
    private var doc: PDDocument? = null

    @Synchronized
    fun find(pageIndex: Int): List<ImageHit> {
        val d = doc ?: (if (password.isNullOrEmpty()) PDDocument.load(file) else PDDocument.load(file, password))
            .also { doc = it }
        if (pageIndex !in 0 until d.numberOfPages) return emptyList()
        val page = d.getPage(pageIndex)
        val finder = Finder(PdfEditor.boxOf(page))
        finder.processPage(page)
        return finder.hits
    }

    @Synchronized
    override fun close() {
        runCatching { doc?.close() }
        doc = null
    }

    private class Finder(private val box: PageBox) : PDFStreamEngine() {
        val hits = mutableListOf<ImageHit>()

        init {
            // Rasm joyini bilişimiz uçun matritsa va holat saqlaş buyruqlari kifoya
            addOperator(Concatenate())
            addOperator(SetGraphicsStateParameters())
            addOperator(Save())
            addOperator(Restore())
            addOperator(SetMatrix())
        }

        override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
            if (operator.name == "Do" && operands.isNotEmpty()) {
                val name = operands[0] as? COSName
                val xobject = if (name != null) resources?.getXObject(name) else null
                if (xobject is PDImageXObject) {
                    record(xobject)
                } else if (xobject is PDFormXObject) {
                    showForm(xobject)
                }
            } else {
                super.processOperator(operator, operands)
            }
        }

        private fun record(image: PDImageXObject) {
            // Maska (stencil) — rasm emas, joriy rangda bo'yalgan shakl; Sumatra ham tashlab ketadi
            if (image.isStencil) return
            val m = graphicsState.currentTransformationMatrix
            val a = m.getValue(0, 0)
            val b = m.getValue(0, 1)
            val c = m.getValue(1, 0)
            val d = m.getValue(1, 1)
            val e = m.getValue(2, 0)
            val f = m.getValue(2, 1)
            // birlik kvadratning to'rt burçagi (x' = a*x + c*y + e, y' = b*x + d*y + f)
            val corners = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f).map { (x, y) ->
                Geometry.fromUser(box, a * x + c * y + e, b * x + d * y + f)
            }
            val l = corners.minOf { it.x }.coerceIn(0f, 1f)
            val t = corners.minOf { it.y }.coerceIn(0f, 1f)
            val r = corners.maxOf { it.x }.coerceIn(0f, 1f)
            val bt = corners.maxOf { it.y }.coerceIn(0f, 1f)
            // 1% dan kiçik narsa — rasm emas, nişon yoki çiziq
            if (r - l < 0.01f || bt - t < 0.01f) return
            hits += ImageHit(NRect(min(l, r), min(t, bt), max(l, r), max(t, bt)), image.width, image.height)
        }
    }
}
