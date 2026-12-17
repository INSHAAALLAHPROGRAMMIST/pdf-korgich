package uz.pdfkorgich.ilova.engine.ops

import android.content.Context
import android.graphics.Bitmap
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.PdfEngine
import java.io.File

/** [PageRenderer] ning Pdfium bilan amalga oşirilişi (har nusxa o'z [PdfEngine]'i bilan, bitta hujjat uçun). */
class PdfiumRenderer(context: Context) : PageRenderer {
    private val engine = PdfEngine(context)

    override fun open(file: File, password: String?) = engine.open(file, password)

    override fun pageCount(): Int = engine.pageCount

    override fun size(index: Int): PageSize = engine.sizes[index]

    override fun render(index: Int, width: Int, height: Int): Bitmap = engine.render(index, width, height)

    override fun close() = engine.close()
}
