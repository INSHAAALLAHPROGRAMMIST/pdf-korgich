package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.OcrWord
import uz.pdfkorgich.ilova.engine.tidyWords

class OcrTidyTest {
    private val h = 0.02f

    private fun w(text: String, l: Float, r: Float, cy: Float, eol: Boolean = false) =
        OcrWord(text, NRect(l, cy - h / 2f, r, cy + h / 2f), eol)

    @Test
    fun splitRowPiecesAreBroughtBackTogether() {
        // OCR chap bö'lakni, keyin pastdagi qatorni, keyin shu qatorning o'ng bö'lagini bergan
        val out = tidyWords(
            listOf(
                w("left", 0.10f, 0.20f, 0.50f, true),
                w("below", 0.10f, 0.30f, 0.53f, true),
                w("right", 0.205f, 0.30f, 0.50f, true),
            ),
        )
        assertEquals(listOf("left", "right", "below"), out.map { it.text })
        assertEquals(listOf(false, true, true), out.map { it.endOfLine })
    }

    @Test
    fun columnsWithBigGapStayApart() {
        val input = listOf(
            w("Sana:", 0.10f, 0.15f, 0.10f, true),
            w("Nom:", 0.10f, 0.15f, 0.13f, true),
            w("05.12", 0.40f, 0.50f, 0.10f, true),
            w("G9", 0.40f, 0.45f, 0.13f, true),
        )
        assertEquals(listOf("Sana:", "Nom:", "05.12", "G9"), tidyWords(input).map { it.text })
    }

    @Test
    fun tinyGapIsJoinedButNormalSpaceIsNot() {
        val out = tidyWords(
            listOf(
                w("CPC", 0.10f, 0.15f, 0.50f),
                w("10Q", 0.1505f, 0.20f, 0.50f),
                w("EXE", 0.21f, 0.26f, 0.50f, true),
            ),
        )
        assertEquals(listOf("CPC10Q", "EXE"), out.map { it.text })
        assertEquals(0.10f, out[0].rect.l, 1e-6f)
        assertEquals(0.20f, out[0].rect.r, 1e-6f)
    }

    @Test
    fun emptyAndSingleWordPassThrough() {
        assertEquals(emptyList<OcrWord>(), tidyWords(emptyList()))
        assertEquals(listOf("a"), tidyWords(listOf(w("a", 0.1f, 0.2f, 0.5f))).map { it.text })
    }
}
