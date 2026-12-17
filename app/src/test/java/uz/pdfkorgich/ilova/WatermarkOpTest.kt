package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.WatermarkLayer
import uz.pdfkorgich.ilova.engine.ops.WatermarkOp
import uz.pdfkorgich.ilova.engine.ops.WatermarkParams
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatermarkOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private object Sink : ProgressSink {
        override val cancelled: Boolean get() = false
        override fun step(done: Int, total: Int) {}
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    /** Har sahifada kichik to'rtburçak çizilgan (asl mazmun): tartibni tekşirişga. */
    private fun source(pages: Int, rotation: Int = 0): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            repeat(pages) {
                val p = PDPage(PDRectangle(600f, 800f))
                p.rotation = rotation
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.addRect(10f, 10f, 20f, 20f)
                    cs.fill()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun run(src: File, params: WatermarkParams): File {
        val out = tmp.newFolder()
        val r = WatermarkOp.run(listOf(OpFile(src, "kitob.pdf")), params, out, ctx(), Sink)
        assertEquals(1, r.files.size)
        assertEquals("kitob-belgili.pdf", r.files[0].name)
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
            val t = g.getText(d).trim()
            Pair(t, g.chars.filter { !it.unicode.isBlank() })
        }

    private fun content(f: File, page: Int): String =
        PDDocument.load(f).use { d -> d.getPage(page).contents.readBytes().toString(Charsets.ISO_8859_1) }

    private fun firstTm(f: File, page: Int): List<Float> {
        val line = content(f, page).lines().map { it.trim() }.first { it.endsWith(" Tm") }
        return line.removeSuffix("Tm").trim().split(Regex("\\s+")).map { it.toFloat() }
    }

    @Test
    fun horizontalTextIsCenteredOnPage() {
        val out = run(source(1), WatermarkParams(text = "MAXFIY", angle = 0))
        val (text, ch) = glyphs(out, 0)
        assertEquals("MAXFIY", text)
        val center = (ch.first().xDirAdj + ch.last().xDirAdj + ch.last().widthDirAdj) / 2f
        assertEquals(300f, center, 3f)
        // asos çizig'i markazdan yarim bosh harf balandligiça pastda: 400 + 0.36 * şrift o'lçami
        val size = ch.first().fontSizeInPt
        assertEquals(400f + 0.36f * size, ch.first().yDirAdj, 2f)
    }

    @Test
    fun opacityIsStoredInExtGState() {
        val out = run(source(1), WatermarkParams(text = "X", opacity = 0.3f))
        PDDocument.load(out).use { d ->
            val res = d.getPage(0).resources
            val names = res.extGStateNames.toList()
            assertEquals(1, names.size)
            val gs = res.getExtGState(names[0])
            assertNotNull(gs)
            assertEquals(0.3f, gs.nonStrokingAlphaConstant, 1e-4f)
        }
        assertTrue(content(out, 0).contains(" gs"))
    }

    @Test
    fun angleFortyFiveRotatesTextMatrix() {
        val out = run(source(1), WatermarkParams(text = "MAXFIY", angle = 45))
        val tm = firstTm(out, 0)
        val k = 0.70710678f
        assertEquals(k, tm[0], 1e-3f)
        assertEquals(k, tm[1], 1e-3f)
        assertEquals(-k, tm[2], 1e-3f)
        assertEquals(k, tm[3], 1e-3f)
    }

    @Test
    fun angleFortyFiveOnRotatedPageFollowsVisiblePage() {
        // 90°: köringan "öng" = +y, köringan "yuqori" = −x; 45° çiziq: (−k, k) va (−k, −k)
        val out = run(source(1, rotation = 90), WatermarkParams(text = "MAXFIY", angle = 45))
        val tm = firstTm(out, 0)
        val k = 0.70710678f
        assertEquals(-k, tm[0], 1e-3f)
        assertEquals(k, tm[1], 1e-3f)
        assertEquals(-k, tm[2], 1e-3f)
        assertEquals(-k, tm[3], 1e-3f)
    }

    @Test
    fun layerOrderOverAndUnder() {
        val over = content(run(source(1), WatermarkParams(text = "A", layer = WatermarkLayer.Over)), 0)
        assertTrue(over.indexOf(" re") in 0 until over.indexOf("BT"))
        val under = content(run(source(1), WatermarkParams(text = "A", layer = WatermarkLayer.Under)), 0)
        assertTrue(under.indexOf("BT") in 0 until under.indexOf(" re"))
    }

    @Test
    fun onlySelectedPagesGetWatermark() {
        val out = run(source(3), WatermarkParams(text = "NUSXA", angle = 0, pages = "2"))
        assertEquals("", glyphs(out, 0).first)
        assertEquals("NUSXA", glyphs(out, 1).first)
        assertEquals("", glyphs(out, 2).first)
    }

    @Test
    fun uzbekCyrillicAndMissingGlyphs() {
        val out = run(source(1), WatermarkParams(text = "Öğşç Привет  A😀B", angle = 0))
        assertEquals("Öğşç Привет A?B", glyphs(out, 0).first)
    }

    @Test
    fun blankTextAndBadRangeAreRejected() {
        val src = source(1)
        for (p in listOf(WatermarkParams(text = "  "), WatermarkParams(text = "A", pages = "3"))) {
            try {
                WatermarkOp.run(listOf(OpFile(src, "kitob.pdf")), p, tmp.newFolder(), ctx(), Sink)
                fail("xato kutilgan edi")
            } catch (e: OpFail.BadInput) {
                assertTrue(e.message!!.isNotBlank())
            }
        }
    }
}
