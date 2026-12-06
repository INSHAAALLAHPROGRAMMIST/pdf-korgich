package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import uz.pdfkorgich.ilova.engine.joinLines
import org.junit.Test

class JoinLinesTest {
    private val charW = 5f
    private val h = 10f

    /** Har qator (matn, chapdan x, yuqoridan y) uchun belgi qutilari; qatorlar orasi [sep] ("" yoki "\r\n" yoki " "). */
    private fun build(lines: List<Triple<String, Float, Float>>, sep: String): Pair<String, List<FloatArray?>> {
        val sb = StringBuilder()
        val boxes = ArrayList<FloatArray?>()
        for ((k, line) in lines.withIndex()) {
            if (k > 0) {
                for (c in sep) {
                    sb.append(c)
                    boxes.add(null)
                }
            }
            var x = line.second
            val top = line.third
            for (c in line.first) {
                sb.append(c)
                if (c.isWhitespace()) boxes.add(null) else boxes.add(floatArrayOf(x, top - h, x + charW, top))
                x += charW
            }
        }
        return Pair(sb.toString(), boxes)
    }

    // blok: x = 0..100 (20 belgi)
    private val full = "aaaa bbbb cccc dddd "   // 20 belgi: hoşiyagaçha yetadi
    private val tail = "eeee ffff"               // qisqa: abzasning oxirgi qatori

    @org.junit.Test
    fun wrappedSentenceJoinsWithSpace() {
        for (sep in listOf("", "\r\n", " ")) {
            val (t, b) = build(listOf(Triple(full.trim(), 0f, 100f), Triple("eeee ffff gggg hhhh", 0f, 88f)), sep)
            // birinçi qator 19 belgi => o'ng çeti 95; blok eni 100: 95 >= 100 - 12 => to'liq qator
            val out = joinLines(t, b, 0f, 100f)
            assertEquals("sep='$sep' -> $out", "aaaa bbbb cccc dddd eeee ffff gggg hhhh", out)
        }
    }

    @org.junit.Test
    fun shortLineEndsWithNewline() {
        for (sep in listOf("", "\r\n")) {
            val (t, b) = build(listOf(Triple(tail, 0f, 100f), Triple("kkkk llll mmmm nnnn", 0f, 88f)), sep)
            val out = joinLines(t, b, 0f, 100f)
            assertEquals("sep='$sep' -> $out", "eeee ffff\nkkkk llll mmmm nnnn", out)
        }
    }

    @org.junit.Test
    fun blankLineBetweenIsNewlineEvenIfFull() {
        val (t, b) = build(listOf(Triple(full.trim(), 0f, 100f), Triple("Sarlavha", 0f, 60f)), "\r\n")
        assertEquals("aaaa bbbb cccc dddd\nSarlavha", joinLines(t, b, 0f, 100f))
    }

    @org.junit.Test
    fun fullLinesStartingWithCapitalStayOnSeparateLines() {
        // fayl yo'llari, ro'yxat: qatorlar hoşiyagaçha yetadi, lekin bosh harf bilan boşlanadi
        for (sep in listOf("", "\r\n", " ")) {
            val (t, b) = build(listOf(Triple("C:\\win\\sys\\aaaa.DLL", 0f, 100f), Triple("C:\\win\\sys\\bbbb.DLL", 0f, 88f)), sep)
            val out = joinLines(t, b, 0f, 100f)
            assertEquals("sep='$sep' -> $out", "C:\\win\\sys\\aaaa.DLL\nC:\\win\\sys\\bbbb.DLL", out)
        }
    }

    @org.junit.Test
    fun hyphenAtLineEndJoinsWithoutSpace() {
        val (t, b) = build(listOf(Triple("aaaa bbbb cccc ddd-", 0f, 100f), Triple("eeee ffff", 0f, 88f)), "")
        assertEquals("aaaa bbbb cccc ddd-eeee ffff", joinLines(t, b, 0f, 100f))
    }

    @org.junit.Test
    fun sameLineSuperscriptIsNotALineBreak() {
        // "x2": ikkinçi belgi kichik va biroz yuqorida, lekin o'ngda: qator o'tişi emas
        val boxes = listOf(floatArrayOf(0f, 90f, 5f, 100f), floatArrayOf(5f, 97f, 8f, 104f))
        assertEquals("x2", joinLines("x2", boxes, 0f, 100f))
    }

    @org.junit.Test
    fun textWithoutBoxesIsUntouched() {
        val s = "salom\r\ndunyo"
        assertEquals(s, joinLines(s, List(s.length) { null }, 0f, 100f))
    }
}
