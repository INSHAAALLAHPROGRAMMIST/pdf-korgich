package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import uz.pdfkorgich.ilova.engine.normalizeApostrophes
import org.junit.Test

class ApostropheTest {
    @Test
    fun allApostropheKindsBecomePlain() {
        val variants = listOf("o'zbek", "oʻzbek", "oʼzbek", "o‘zbek", "o’zbek", "o´zbek", "o`zbek")
        for (v in variants) assertEquals(v, "o'zbek", normalizeApostrophes(v))
    }

    @Test
    fun lengthIsPreserved() {
        val s = "gʻoya va g’oya, maʼno"
        assertEquals(s.length, normalizeApostrophes(s).length)
    }

    @Test
    fun otherTextUntouched() {
        assertEquals("Salom, dunyo 123", normalizeApostrophes("Salom, dunyo 123"))
    }
}
