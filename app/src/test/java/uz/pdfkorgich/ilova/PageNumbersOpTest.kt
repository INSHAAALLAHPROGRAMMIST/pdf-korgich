package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.MarkSpot
import uz.pdfkorgich.ilova.engine.ops.NumberStyle
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageNumbersOp
import uz.pdfkorgich.ilova.engine.ops.PageNumbersParams
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageNumbersOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private class Sink(private val cancelAfter: Int = Int.MAX_VALUE) : ProgressSink {
        var steps = 0
        override val cancelled: Boolean get() = steps >= cancelAfter
        override fun step(done: Int, total: Int) {
            steps = done
        }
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

    private fun run(src: File, params: PageNumbersParams, sink: ProgressSink = Sink()): File {
        val out = tmp.newFolder()
        val r = PageNumbersOp.run(listOf(OpFile(src, "kitob.pdf")), params, out, ctx(), sink)
        assertEquals(1, r.files.size)
        assertEquals(out, r.files[0].parentFile)
        assertEquals("kitob-raqamli.pdf", r.files[0].name)
        return r.files[0]
    }

    private class Grab : PDFTextStripper() {
        val chars = mutableListOf<TextPosition>()
        override fun processTextPosition(text: TextPosition) {
            chars += text
            super.processTextPosition(text)
        }
    }

    /** [page] (0 dan) dagi belgilar va matn. */
    private fun glyphs(f: File, page: Int): Pair<String, List<TextPosition>> =
        PDDocument.load(f).use { d ->
            val g = Grab()
            g.startPage = page + 1
            g.endPage = page + 1
            val t = g.getText(d).trim()
            Pair(t, g.chars.filter { !it.unicode.isBlank() })
        }

    /** Sahifa mazmunidagi birinçi `Tm` buyrug'ining 6 soni (sahifa matnini PdfBox'siz tekşirişga). */
    private fun firstTm(f: File, page: Int): List<Float> =
        PDDocument.load(f).use { d ->
            val s = d.getPage(page).contents.readBytes().toString(Charsets.ISO_8859_1)
            val line = s.lines().map { it.trim() }.first { it.endsWith(" Tm") }
            line.removeSuffix("Tm").trim().split(Regex("\\s+")).map { it.toFloat() }
        }

    @Test
    fun numbersAllPagesBottomCenter() {
        val out = run(source(3), PageNumbersParams())
        for (i in 0..2) {
            val (text, ch) = glyphs(out, i)
            assertEquals("${i + 1}", text)
            val center = (ch.first().xDirAdj + ch.last().xDirAdj + ch.last().widthDirAdj) / 2f
            assertEquals("markaz sahifa $i", 300f, center, 2f)
            // past çetdan 36 pt: asos çizig'i tepadan 800 - 36
            assertEquals("asos çizig'i sahifa $i", 764f, ch.first().yDirAdj, 1.5f)
        }
    }

    @Test
    fun rangeStartAndTotalFormat() {
        val out = run(
            source(4),
            PageNumbersParams(style = NumberStyle.OfTotal, start = 5, pages = "2-3"),
        )
        assertEquals("", glyphs(out, 0).first)
        assertEquals("5 / 6", glyphs(out, 1).first)
        assertEquals("6 / 6", glyphs(out, 2).first)
        assertEquals("", glyphs(out, 3).first)
    }

    @Test
    fun dashedFormatKeepsEmDashes() {
        val out = run(source(1), PageNumbersParams(style = NumberStyle.Dashed, start = 12))
        assertEquals("— 12 —", glyphs(out, 0).first)
    }

    @Test
    fun rotatedPageNumberStaysBottomCenterOfVisiblePage() {
        // 90°: köringan sahifa 800 × 600; matn köringan past-markazda, asos çizig'i tepadan 564
        val out = run(source(1, rotation = 90), PageNumbersParams())
        val (_, ch) = glyphs(out, 0)
        val center = (ch.first().xDirAdj + ch.last().xDirAdj + ch.last().widthDirAdj) / 2f
        assertEquals(400f, center, 2f)
        assertEquals(564f, ch.first().yDirAdj, 1.5f)
        // PDF fazosida: köringan "öng" = +y, köringan "yuqori" = −x; asos nuqtasi x = 564
        val tm = firstTm(out, 0)
        assertEquals(0f, tm[0], 1e-3f)
        assertEquals(1f, tm[1], 1e-3f)
        assertEquals(-1f, tm[2], 1e-3f)
        assertEquals(0f, tm[3], 1e-3f)
        assertEquals(564f, tm[4], 0.5f)
        assertTrue("y=${tm[5]}", tm[5] in 385f..400f)
    }

    @Test
    fun croppedPageUsesCropBoxCorner() {
        // mediaBox 600 × 800, cropBox: (50, 100) dan 400 × 500. Yuqori-öng: öng çetdan 36, tepadan 36 + 0.72 * 10
        val src = source(1, crop = PDRectangle(50f, 100f, 400f, 500f))
        val out = run(src, PageNumbersParams(spot = MarkSpot.TopRight))
        val tm = firstTm(out, 0)
        // asos çizig'i PDF fazosida: cropBox tepasi (100 + 500) − 43.2
        assertEquals(556.8f, tm[5], 0.5f)
        // matn boşi: cropBox çapi 50 + (400 − 36 − eni); eni 3 ... 7 pt oraliqda
        assertTrue("x=${tm[4]}", tm[4] in (50f + 400f - 36f - 8f)..(50f + 400f - 36f - 2f))
        val (_, ch) = glyphs(out, 0)
        assertEquals(364f, ch.last().xDirAdj + ch.last().widthDirAdj, 1.5f)
    }

    @Test
    fun originalIsNotChangedAndBadRangeFails() {
        val src = source(2)
        val before = src.readBytes()
        run(src, PageNumbersParams())
        assertTrue(before.contentEquals(src.readBytes()))
        try {
            PageNumbersOp.run(
                listOf(OpFile(src, "kitob.pdf")),
                PageNumbersParams(pages = "5"),
                tmp.newFolder(),
                ctx(),
                Sink(),
            )
            fail("oraliq xatosi kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertEquals("«5»: hujjatda 2 sahifa bor", e.message)
        }
    }

    @Test
    fun cancelledBetweenPagesLeavesNoOutput() {
        val out = tmp.newFolder()
        try {
            PageNumbersOp.run(
                listOf(OpFile(source(3), "kitob.pdf")),
                PageNumbersParams(),
                out,
                ctx(),
                Sink(cancelAfter = 1),
            )
            fail("bekor qilinişi kerak edi")
        } catch (e: OpFail) {
            assertSame(OpFail.Cancelled, e)
        }
        assertEquals(0, out.listFiles()?.size ?: 0)
    }
}
