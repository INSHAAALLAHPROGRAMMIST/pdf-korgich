package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.pdfkorgich.ilova.engine.ops.PageRanges

class PageRangesTest {

    private fun ok(text: String, total: Int): List<Int> {
        val r = PageRanges.parse(text, total)
        assertTrue("«$text» xato bergan: $r", r is PageRanges.Result.Ok)
        return (r as PageRanges.Result.Ok).pages
    }

    private fun err(text: String, total: Int): String {
        val r = PageRanges.parse(text, total)
        assertTrue("«$text» xato bermagan: $r", r is PageRanges.Result.Error)
        return (r as PageRanges.Result.Error).message
    }

    @Test
    fun singlePagesAndRangesAreZeroBased() {
        assertEquals(listOf(0, 1, 2, 6), ok("1-3, 7", 10))
    }

    @Test
    fun openEndedRangeGoesToLastPage() {
        assertEquals(listOf(8, 9), ok("9-", 10))
    }

    @Test
    fun openStartGoesFromFirstPage() {
        assertEquals(listOf(0, 1, 2), ok("-3", 10))
    }

    @Test
    fun orderIsKeptAndDuplicatesAllowed() {
        assertEquals(listOf(4, 0, 4), ok("5, 1, 5", 5))
    }

    @Test
    fun spacesSemicolonsAndUnicodeDashesAreAccepted() {
        assertEquals(listOf(0, 1, 2, 4), ok(" 1 – 3 ; 5 ", 5))
    }

    @Test
    fun emptyInputAsksForRange() {
        assertEquals("Sahifa oraliğini kiriting. Masalan: 1-3, 7", err("", 10))
        assertEquals("Sahifa oraliğini kiriting. Masalan: 1-3, 7", err("  ,  ", 10))
    }

    @Test
    fun reversedRangeIsRejected() {
        assertEquals("«8-5»: boşi oxiridan katta", err("8-5", 10))
    }

    @Test
    fun pageBeyondDocumentIsRejected() {
        assertEquals("«12»: hujjatda 10 sahifa bor", err("12", 10))
        assertEquals("«3-12»: hujjatda 10 sahifa bor", err("3-12", 10))
        assertEquals("«0»: hujjatda 10 sahifa bor", err("0", 10))
    }

    @Test
    fun foreignCharactersAreRejected() {
        assertEquals("«a»: faqat raqam, vergul va tire", err("a", 10))
        assertEquals("«1-3x»: faqat raqam, vergul va tire", err("1-3x", 10))
    }

    @Test
    fun loneDashIsRejected() {
        assertEquals("«-»: raqam yetişmaydi", err("-", 10))
    }

    @Test
    fun hugeNumbersDoNotCrash() {
        assertEquals("«99999999999999999999»: hujjatda 10 sahifa bor", err("99999999999999999999", 10))
    }

    @Test
    fun everyNSplitsWithShorterTail() {
        assertEquals(listOf(0..2, 3..5, 6..6), PageRanges.everyN(7, 3))
        assertEquals(listOf(0..4), PageRanges.everyN(5, 10))
        assertEquals(listOf(0..0, 1..1), PageRanges.everyN(2, 1))
    }

    @Test
    fun labelIsOneBased() {
        assertEquals("1-3", PageRanges.label(0..2))
        assertEquals("7", PageRanges.label(6..6))
    }
}
