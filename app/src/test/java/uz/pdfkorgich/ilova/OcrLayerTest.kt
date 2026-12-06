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

    @Test
    fun emptyWordsLeavePageUntouched() {
        val src = blank()
        val dst = tmp.newFile("dst.pdf")
        OcrLayer.apply(src, dst, null, mapOf(0 to emptyList())) { fontFile.inputStream() }
        val (text, _) = extract(dst)
        assertEquals("", text.trim())
    }
}
