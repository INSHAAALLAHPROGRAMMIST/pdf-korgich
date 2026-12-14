package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.pdfkorgich.ilova.engine.TextPdf

class TextWrapTest {
    // har belgi eni 1
    private fun wrap(s: String, max: Float) = TextPdf.wrap(s, max) { 1f }

    @Test
    fun breaksAtSpacesAndInsideLongWords() {
        assertEquals(listOf("bir ikki", "uç"), wrap("bir ikki uç", 9f))
        assertEquals(listOf("abcd", "efgh", "ij"), wrap("abcdefghij", 4f))
        assertEquals(listOf(""), wrap("", 4f))
    }

    @Test
    fun cleanExpandsTabsAndMarksMissingGlyphs() {
        assertEquals("a    b?", TextPdf.clean("a\tb\u0007☃") { it < 0x2000 })
    }
}
