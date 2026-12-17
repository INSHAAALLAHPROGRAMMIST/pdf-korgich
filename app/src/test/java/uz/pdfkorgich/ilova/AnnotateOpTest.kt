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
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.AnnotateOp
import uz.pdfkorgich.ilova.engine.ops.AnnotateParams
import uz.pdfkorgich.ilova.engine.ops.MarkColor
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.TextItem
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnnotateOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private class Sink : ProgressSink {
        override val cancelled: Boolean get() = false
        override fun step(done: Int, total: Int) {}
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    private fun source(pages: Int, rotation: Int = 0, crop: PDRectangle? = null): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            repeat(pages) {
                val p = PDPage(PDRectangle(600f, 800f))
                p.rotation = rotation
                if (crop != null) p.cropBox = crop
                d.addPage(p)
            }
            d.save(f)
        }
        return f
    }

    private fun run(src: File, vararg items: TextItem): File {
        val out = tmp.newFolder()
        val r = AnnotateOp.run(listOf(OpFile(src, "kitob.pdf")), AnnotateParams(items.toList()), out, ctx(), Sink())
        assertEquals(1, r.files.size)
        assertEquals(out, r.files[0].parentFile)
        assertEquals("kitob-yozuvli.pdf", r.files[0].name)
        return r.files[0]
    }

    private class Grab : PDFTextStripper() {
        val chars = mutableListOf<TextPosition>()
        override fun processTextPosition(text: TextPosition) {
            chars += text
            super.processTextPosition(text)
        }
    }

    private fun glyphs(f: File, page: Int): Pair<String, List<TextPosition>> =
        PDDocument.load(f).use { d ->
            val g = Grab()
            g.startPage = page + 1
            g.endPage = page + 1
            val t = g.getText(d)
            Pair(t.replace(Regex("\\s+"), ""), g.chars.filter { !it.unicode.isBlank() })
        }

    /** Sahifa mazmunidagi birinçi `Tm` buyrug'ining 6 soni. */
    private fun firstTm(f: File, page: Int): List<Float> =
        PDDocument.load(f).use { d ->
            val s = d.getPage(page).contents.readBytes().toString(Charsets.ISO_8859_1)
            val line = s.lines().map { it.trim() }.first { it.endsWith(" Tm") }
            line.removeSuffix("Tm").trim().split(Regex("\\s+")).map { it.toFloat() }
        }

    @Test
    fun textIsFoundAndPlacedAtTappedPoint() {
        // 600 × 800; nx = 0.25 → x = 150; ny = 0.5, 20 pt: asos çizig'i tepadan 400 + 0.72 * 20 = 414.4
        val out = run(source(1), TextItem(0, 0.25f, 0.5f, "Salom", 20f))
        val (text, ch) = glyphs(out, 0)
        assertEquals("Salom", text)
        assertEquals(150f, ch.first().xDirAdj, 1.5f)
        assertEquals(414.4f, ch.first().yDirAdj, 1.5f)
        val tm = firstTm(out, 0)
        assertEquals(1f, tm[0], 1e-3f)
        assertEquals(0f, tm[1], 1e-3f)
        assertEquals(0f, tm[2], 1e-3f)
        assertEquals(1f, tm[3], 1e-3f)
        assertEquals(150f, tm[4], 0.5f)
        // PDF fazosida: 800 − 414.4
        assertEquals(385.6f, tm[5], 0.5f)
    }

    @Test
    fun uzbekAndCyrillicLettersAreWritten() {
        val out = run(source(1), TextItem(0, 0.1f, 0.1f, "ö ğ ş ç Ö Ğ Ş Ç Привет мир", 14f))
        assertEquals("öğşçÖĞŞÇПриветмир", glyphs(out, 0).first)
    }

    @Test
    fun longTextWrapsAtRightEdge() {
        val words = List(60) { "kitob" }.joinToString(" ")
        val out = run(source(1), TextItem(0, 0.1f, 0.1f, words, 14f))
        val (text, ch) = glyphs(out, 0)
        assertEquals(words.replace(" ", ""), text)
        val rows = ch.map { Math.round(it.yDirAdj) }.distinct()
        assertTrue("qatorlar: ${rows.size}", rows.size >= 3)
        // hech bir harf sahifadan çiqmaydi (öng çetdan 12 pt qoldiriladi)
        assertTrue(ch.maxOf { it.xDirAdj + it.widthDirAdj } <= 600f - 11f)
        // qatorlar orasi 14 * 1.25 = 17.5
        val sorted = rows.sorted()
        assertEquals(17.5f, (sorted[1] - sorted[0]).toFloat(), 1.5f)
    }

    @Test
    fun newLineStartsNewRowAndWordWithoutSpacesIsBroken() {
        val out = run(source(1), TextItem(0, 0.05f, 0.05f, "bir\niki", 14f))
        val (text, ch) = glyphs(out, 0)
        assertEquals("biriki", text)
        assertEquals(2, ch.map { Math.round(it.yDirAdj) }.distinct().size)

        val long = "x".repeat(300)
        val out2 = run(source(1), TextItem(0, 0.05f, 0.05f, long, 14f))
        val (t2, ch2) = glyphs(out2, 0)
        assertEquals(long, t2)
        assertTrue(ch2.map { Math.round(it.yDirAdj) }.distinct().size >= 2)
        assertTrue(ch2.maxOf { it.xDirAdj + it.widthDirAdj } <= 600f - 11f)
    }

    @Test
    fun rotatedPageKeepsVisiblePlacement() {
        // 90°: köringan sahifa 800 × 600; nx = 0.5 → x = 400; ny = 0.25, 10 pt: asos çizig'i tepadan 150 + 7.2
        val out = run(source(1, rotation = 90), TextItem(0, 0.5f, 0.25f, "Salom", 10f))
        val (text, ch) = glyphs(out, 0)
        assertEquals("Salom", text)
        val tm = firstTm(out, 0)
        // köringan "öng" = +y, köringan "yuqori" = −x: PDF nuqtasi (157.2, 400)
        assertEquals(0f, tm[0], 1e-3f)
        assertEquals(1f, tm[1], 1e-3f)
        assertEquals(-1f, tm[2], 1e-3f)
        assertEquals(0f, tm[3], 1e-3f)
        assertEquals(157.2f, tm[4], 0.5f)
        assertEquals(400f, tm[5], 0.5f)
        assertEquals(157.2f, ch.first().yDirAdj, 1.5f)
        assertEquals(400f, ch.first().xDirAdj, 1.5f)
    }

    @Test
    fun croppedPageUsesCropBoxCorner() {
        // cropBox (50, 100) dan 400 × 500; nx = 0.5 → x = 200; ny = 0, 10 pt: asos çizig'i tepadan 7.2
        val src = source(1, crop = PDRectangle(50f, 100f, 400f, 500f))
        val out = run(src, TextItem(0, 0.5f, 0f, "Salom", 10f))
        val tm = firstTm(out, 0)
        assertEquals(250f, tm[4], 0.5f)
        assertEquals(592.8f, tm[5], 0.5f)
    }

    @Test
    fun severalItemsOnSeveralPages() {
        val out = run(
            source(3),
            TextItem(0, 0.1f, 0.1f, "Bir", 14f),
            TextItem(2, 0.1f, 0.1f, "Uç", 14f, MarkColor.Red),
            TextItem(0, 0.1f, 0.5f, "Yana", 10f, MarkColor.Blue),
        )
        assertEquals("BirYana", glyphs(out, 0).first)
        assertEquals("", glyphs(out, 1).first)
        assertEquals("Uç", glyphs(out, 2).first)
    }

    @Test
    fun badInputAndOriginalUntouched() {
        val src = source(2)
        val before = src.readBytes()
        run(src, TextItem(0, 0.1f, 0.1f, "Salom", 12f))
        assertTrue(before.contentEquals(src.readBytes()))

        fun fails(vararg items: TextItem): String? =
            try {
                AnnotateOp.run(listOf(OpFile(src, "kitob.pdf")), AnnotateParams(items.toList()), tmp.newFolder(), ctx(), Sink())
                null
            } catch (e: OpFail.BadInput) {
                e.message
            }
        assertEquals("Avval matn qöşing", fails())
        assertEquals("«5»: hujjatda 2 sahifa bor", fails(TextItem(4, 0.1f, 0.1f, "x", 12f)))
        assertEquals("Matn böş", fails(TextItem(0, 0.1f, 0.1f, "  \n ", 12f)))
        val tooLow = fails(TextItem(0, 0.1f, 0.99f, "bir\niki\nuç\ntö'rt", 20f))
        assertTrue("sig'madi: $tooLow", tooLow != null && tooLow.contains("sig'madi"))
        if (tooLow == null) fail()
    }
}
