package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.OcrLayer
import uz.pdfkorgich.ilova.engine.OcrWord
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OcrLayerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun blank(rotation: Int = 0): File {
        val f = tmp.newFile("src.pdf")
        PDDocument().use { d ->
            val p = PDPage(PDRectangle(600f, 800f))
            p.rotation = rotation
            d.addPage(p)
            d.save(f)
        }
        return f
    }

    private fun layer(src: File, words: List<OcrWord>): File {
        val dst = tmp.newFile("dst.pdf")
        OcrLayer.apply(src, dst, null, mapOf(0 to words)) { fontFile.inputStream() }
        return dst
    }

    private class Grab : PDFTextStripper() {
        val chars = mutableListOf<TextPosition>()
        override fun processTextPosition(text: TextPosition) {
            chars += text
            super.processTextPosition(text)
        }
    }

    private fun extract(f: File): Pair<String, List<TextPosition>> =
        PDDocument.load(f).use { d ->
            val g = Grab()
            val t = g.getText(d)
            Pair(t, g.chars)
        }

    private val twoLines = listOf(
        OcrWord("Salom", NRect(0.10f, 0.10f, 0.30f, 0.13f), false),
        OcrWord("dunyo", NRect(0.35f, 0.10f, 0.55f, 0.13f), true),
        OcrWord("Oʻzbekiston", NRect(0.10f, 0.20f, 0.50f, 0.23f), true),
    )

    @Test
    fun hiddenTextIsExtractableInOrder() {
        val (text, _) = extract(layer(blank(), twoLines))
        val flat = text.replace("\r", "").replace("\n", " ").replace(Regex("\\s+"), " ")
        assertTrue(flat, flat.indexOf("Salom dunyo") >= 0)
        assertTrue(flat, flat.indexOf("Oʻzbekiston") > flat.indexOf("Salom dunyo"))
    }

    @Test
    fun textIsInvisibleRenderMode3() {
        val dst = layer(blank(), twoLines)
        PDDocument.load(dst).use { d ->
            val raw = d.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
            assertTrue(raw, Regex("\\b3 Tr\\b").containsMatchIn(raw))
        }
    }

    @Test
    fun wordIsPlacedInsideItsBox() {
        val (_, chars) = extract(layer(blank(), twoLines))
        val s = chars.first { it.unicode == "S" }
        // so'z qutisining çap çetidan boşlanadi: u=0.10 → 60 pt
        assertEquals(60f, s.xDirAdj, 1.5f)
        // asos çizig'i: v = bottom - 0.22 * balandlik = 0.13 - 0.0066 = 0.1234 → 98.7 pt (yuqoridan)
        assertEquals(98.7f, s.yDirAdj, 1.5f)
        // "Salom" 0.10..0.30 oralig'ida (60..180 pt) tugaydi
        val m = chars.first { it.unicode == "m" }
        assertTrue("m at ${m.xDirAdj}", m.xDirAdj > 60f && m.xDirAdj + m.widthDirAdj <= 181.5f)
    }

    @Test
    fun rotatedPageKeepsDisplayedPositions() {
        // /Rotate 90: köringan sahifa 800 x 600. Birinçi so'z çapdan 0.10, yuqoridan 0.13 gaçha
        val (_, chars) = extract(layer(blank(90), twoLines))
        val s = chars.first { it.unicode == "S" }
        assertEquals(0.10f * 800f, s.xDirAdj, 1.5f)
        assertEquals(0.1234f * 600f, s.yDirAdj, 1.5f)
    }

    @Test
    fun cyrillicAndUnencodableCharacters() {
        val words = listOf(
            OcrWord("Ўзбек", NRect(0.1f, 0.1f, 0.4f, 0.13f), false),
            OcrWord("a中b", NRect(0.45f, 0.1f, 0.6f, 0.13f), true), // CJK şriftda yöq: tashlanadi
        )
        val (text, _) = extract(layer(blank(), words))
        assertTrue(text, text.contains("Ўзбек"))
        assertTrue(text, text.contains("ab"))
    }

    /** Namuna fayllar: CI ularni artefakt qilib saqlaydi (haqiqiy Pdfium bilan tekşirib körişş uçun). */
    @Test
    fun writeSamples() {
        val out = File("build/ocr-samples").apply { mkdirs() }
        layer(blank(), twoLines).copyTo(File(out, "ocr-layer-0.pdf"), overwrite = true)
    }

    /** Haqiqiyga yaqin namuna: surat sahifasi (1920 x 1440 pt), 12 satr, ko'p so'z. */
    @Test
    fun writeRealisticSample() {
        val out = File("build/ocr-samples").apply { mkdirs() }
        val src = tmp.newFile("photo.pdf")
        PDDocument().use { d ->
            val p = PDPage(PDRectangle(1920f, 1440f))
            d.addPage(p)
            val bytes = java.util.Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAYEBQYFBAYGBQYHBwYIChAKCgkJChQODwwQFxQYGBcUFhYaHSUfGhsjHBYWICwgIyYnKSopGR8tMC0oMCUoKSj/2wBDAQcHBwoIChMKChMoGhYaKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCj/wAARCAAwAEADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD6jooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigAooooAKKKKACiiigD/Z")
            val img = com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory.createFromByteArray(d, bytes)
            com.tom_roush.pdfbox.pdmodel.PDPageContentStream(d, p).use { it.drawImage(img, 0f, 0f, 1920f, 1440f) }
            d.save(src)
        }
        val words = ArrayList<OcrWord>()
        val rnd = java.util.Random(7)
        for (line in 0 until 12) {
            var x = 0.08f
            val top = 0.08f + line * 0.07f
            var k = 0
            while (x < 0.85f) {
                val len = 3 + rnd.nextInt(8)
                val w = len * 0.011f
                val text = (0 until len).map { "abcdefgxyzoʻ".random(kotlin.random.Random(rnd.nextInt())) }.joinToString("")
                words += OcrWord(text, NRect(x, top, x + w, top + 0.035f), false)
                x += w + 0.012f
                k++
            }
            words[words.lastIndex] = words.last().copy(endOfLine = true)
        }
        val dst = tmp.newFile("photo-ocr.pdf")
        OcrLayer.apply(src, dst, null, mapOf(0 to words)) { fontFile.inputStream() }
        dst.copyTo(File(out, "ocr-photo-0.pdf"), overwrite = true)
    }

    @Test
    fun wordMisgroupedIntoPreviousLineStaysOnItsOwnLine() {
        // OCR "C:" ni oldingi satrga qö'shib bergan (endOfLine yöq), lekin u haqiqatda keyingi satrda
        val words = listOf(
            OcrWord("aaa", NRect(0.10f, 0.10f, 0.20f, 0.13f), false),
            OcrWord("bbb", NRect(0.25f, 0.10f, 0.35f, 0.13f), false),
            OcrWord("C:", NRect(0.10f, 0.16f, 0.14f, 0.19f), false),
            OcrWord("ccc", NRect(0.17f, 0.16f, 0.27f, 0.19f), true),
        )
        val (text, _) = extract(layer(blank(), words))
        val lines = text.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(text, listOf("aaa bbb", "C: ccc"), lines)
    }

    @Test
    fun tiltedLineStaysOneLine() {
        // satr 1,5% qiyşiq: o'ng çetda 0.02 pastroq (yarim balandlikdan kam)
        val words = (0 until 6).map { k ->
            val l = 0.10f + k * 0.12f
            val top = 0.10f + k * 0.0035f
            OcrWord("w$k", NRect(l, top, l + 0.10f, top + 0.03f), false)
        }
        val (text, _) = extract(layer(blank(), words))
        val lines = text.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(text, 1, lines.size)
    }

    @Test
    fun emptyWordsLeavePageUntouched() {
        val src = blank()
        val dst = tmp.newFile("dst.pdf")
        OcrLayer.apply(src, dst, null, mapOf(0 to emptyList())) { fontFile.inputStream() }
        val (text, _) = extract(dst)
        assertEquals("", text.trim())
    }
}
