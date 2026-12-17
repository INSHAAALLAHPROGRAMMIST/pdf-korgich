package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.ops.MarkColor
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.SignOp
import uz.pdfkorgich.ilova.engine.ops.SignParams
import uz.pdfkorgich.ilova.engine.ops.SignPt
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SignOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private val sink = object : ProgressSink {
        override fun step(done: Int, total: Int) {}
        override val cancelled: Boolean get() = false
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) })

    /** Her sahifada "Sahifa N" matni bor PDF. */
    private fun pdf(vararg pages: PDPage): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            pages.forEachIndexed { i, p ->
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(100f, 100f)
                    cs.showText("Page${i + 1}")
                    cs.endText()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun page(media: PDRectangle = PDRectangle(600f, 800f), rotation: Int = 0, crop: PDRectangle? = null): PDPage {
        val p = PDPage(media)
        p.rotation = rotation
        if (crop != null) p.cropBox = crop
        return p
    }

    /** A: (0,0)-(0.5,0.5)-(1,1); B: (0,1)-(1,0). Nisbat 2:1. */
    private val strokes = listOf(
        listOf(SignPt(0f, 0f), SignPt(0.5f, 0.5f), SignPt(1f, 1f)),
        listOf(SignPt(0f, 1f), SignPt(1f, 0f)),
    )

    private fun sign(src: File, params: SignParams): File {
        val out = tmp.newFolder()
        val res = SignOp.run(listOf(OpFile(src, "shartnoma.pdf")), params, out, ctx(), sink)
        assertEquals(1, res.files.size)
        assertEquals(out, res.files[0].parentFile)
        assertEquals("shartnoma-imzolangan.pdf", res.files[0].name)
        return res.files[0]
    }

    /** Sahifa mazmunidagi `m` va `l` buyruqlarining koordinatalari (ketma-ket, ikkita sondan). */
    private fun path(f: File, index: Int): List<Pair<String, FloatArray>> =
        PDDocument.load(f).use { d ->
            val s = d.getPage(index).contents.readBytes().toString(Charsets.ISO_8859_1)
            val tokens = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val res = mutableListOf<Pair<String, FloatArray>>()
            for (i in 2 until tokens.size) {
                if (tokens[i] == "m" || tokens[i] == "l") {
                    val x = tokens[i - 2].toFloatOrNull()
                    val y = tokens[i - 1].toFloatOrNull()
                    if (x != null && y != null) res += Pair(tokens[i], floatArrayOf(x, y))
                }
            }
            res
        }

    private fun assertPath(expected: List<Triple<String, Float, Float>>, actual: List<Pair<String, FloatArray>>) {
        assertEquals(expected.size, actual.size)
        expected.forEachIndexed { i, e ->
            assertEquals("buyruq $i", e.first, actual[i].first)
            assertEquals("x $i", e.second, actual[i].second[0], 0.02f)
            assertEquals("y $i", e.third, actual[i].second[1], 0.02f)
        }
    }

    private fun text(f: File): String =
        PDDocument.load(f).use { d -> PDFTextStripper().getText(d) }.replace(Regex("\\s+"), "")

    @Test
    fun plainPageCoordinates() {
        val src = pdf(page())
        // quti: 0.4*600=240 en, 0.25*800=200 boy; nisbat 2 → imzo 240x120, markaz (420, 800-300=500)
        val out = sign(src, SignParams(strokes, 2f, NRect(0.5f, 0.25f, 0.9f, 0.5f)))
        assertPath(
            listOf(
                Triple("m", 300f, 560f), Triple("l", 420f, 500f), Triple("l", 540f, 440f),
                Triple("m", 300f, 440f), Triple("l", 540f, 560f),
            ),
            path(out, 0),
        )
        // matn va sahifa soni saqlangan
        PDDocument.load(out).use { assertEquals(1, it.numberOfPages) }
        assertEquals("Page1", text(out))
    }

    @Test
    fun heightLimitedBox() {
        val src = pdf(page())
        // quti 0.2*600=120 en, 0.5*800=400 boy; nisbat 2 → en cheklaydi: 120x60; markaz u=0.3→180, v=0.5→ y=400
        val out = sign(src, SignParams(strokes, 2f, NRect(0.2f, 0.25f, 0.4f, 0.75f)))
        assertPath(
            listOf(
                Triple("m", 120f, 430f), Triple("l", 180f, 400f), Triple("l", 240f, 370f),
                Triple("m", 120f, 370f), Triple("l", 240f, 430f),
            ),
            path(out, 0),
        )
    }

    @Test
    fun rotatedNinetyPage() {
        val src = pdf(page(rotation = 90))
        // köringan sahifa 800x600; quti 320x150; nisbat 2 → imzo 300x150, markaz (u=0.7, v=0.375)
        // (0,0): u=0.7-150/800=0.5125, v=0.25 → x=v*600=150, y=u*800=410
        // (0.5,0.5): u=0.7, v=0.375 → 225, 560
        // (1,1): u=0.8875, v=0.5 → 300, 710
        // (0,1): u=0.5125, v=0.5 → 300, 410; (1,0): u=0.8875, v=0.25 → 150, 710
        val out = sign(src, SignParams(strokes, 2f, NRect(0.5f, 0.25f, 0.9f, 0.5f)))
        assertPath(
            listOf(
                Triple("m", 150f, 410f), Triple("l", 225f, 560f), Triple("l", 300f, 710f),
                Triple("m", 300f, 410f), Triple("l", 150f, 710f),
            ),
            path(out, 0),
        )
    }

    @Test
    fun cropBoxPage() {
        val src = pdf(page(crop = PDRectangle(50f, 100f, 500f, 600f)))
        // köringan 500x600 (50..550, 100..700); quti 0.4*500=200 x 0.3*600=180; nisbat 1 → 180x180
        // markaz u=0.4→x=50+200=250, v=0.35 → y=100+600-210=490
        val single = listOf(listOf(SignPt(0f, 0f), SignPt(1f, 1f)))
        val out = sign(src, SignParams(single, 1f, NRect(0.2f, 0.2f, 0.6f, 0.5f)))
        assertPath(listOf(Triple("m", 160f, 580f), Triple("l", 340f, 400f)), path(out, 0))
    }

    @Test
    fun pageRangeOnlySelected() {
        val src = pdf(page(), page(), page())
        val out = sign(src, SignParams(strokes, 2f, NRect(0.5f, 0.25f, 0.9f, 0.5f), pages = listOf(0, 2)))
        PDDocument.load(out).use { d ->
            assertEquals(3, d.numberOfPages)
        }
        assertEquals(5, path(out, 0).size)
        assertEquals(5, path(out, 2).size)
        assertTrue(path(out, 1).isEmpty())
        assertEquals("Page1Page2Page3", text(out))
    }

    @Test
    fun allPagesByDefaultAndBlueColor() {
        val src = pdf(page(), page())
        val out = sign(src, SignParams(strokes, 2f, NRect(0.5f, 0.25f, 0.9f, 0.5f), color = MarkColor.Blue))
        assertEquals(5, path(out, 0).size)
        assertEquals(5, path(out, 1).size)
        PDDocument.load(out).use { d ->
            val s = d.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
            // kök rang: 30/255 80/255 200/255 RG
            assertTrue(s.contains(" RG"))
            assertTrue(s.contains(" J") && s.contains(" j"))
        }
    }

    @Test
    fun singlePointStrokeIsDrawn() {
        val src = pdf(page())
        val out = sign(src, SignParams(listOf(listOf(SignPt(0.5f, 0.5f))), 1f, NRect(0.5f, 0.25f, 0.9f, 0.5f)))
        val p = path(out, 0)
        assertEquals(2, p.size)
        assertEquals("m", p[0].first)
        assertEquals("l", p[1].first)
        assertEquals(p[0].second[0], p[1].second[0], 0.001f)
        assertEquals(p[0].second[1], p[1].second[1], 0.001f)
    }

    @Test
    fun normaliseFitsBoundingBox() {
        val raw = listOf(
            listOf(SignPt(10f, 20f), SignPt(30f, 20f)),
            listOf(SignPt(20f, 30f)),
        )
        val (n, aspect) = SignOp.normalise(raw)!!
        // en 20, boy 10 → nisbat 2
        assertEquals(2f, aspect, 1e-4f)
        assertEquals(0f, n[0][0].x, 1e-4f)
        assertEquals(0f, n[0][0].y, 1e-4f)
        assertEquals(1f, n[0][1].x, 1e-4f)
        assertEquals(0.5f, n[1][0].x, 1e-4f)
        assertEquals(1f, n[1][0].y, 1e-4f)
        assertNull(SignOp.normalise(emptyList()))
        assertNull(SignOp.normalise(listOf(emptyList())))
    }

    @Test
    fun badInputs() {
        val src = pdf(page(), page())
        val rect = NRect(0.5f, 0.25f, 0.9f, 0.5f)
        fun fails(p: SignParams) {
            try {
                sign(src, p)
                fail("OpFail.BadInput kutilgan edi")
            } catch (e: OpFail.BadInput) {
                assertNotNull(e.message)
            }
        }
        fails(SignParams(emptyList(), 2f, rect))
        fails(SignParams(strokes, 0f, rect))
        fails(SignParams(strokes, 2f, NRect(0.5f, 0.5f, 0.5f, 0.9f)))
        fails(SignParams(strokes, 2f, rect, pages = listOf(5)))
        fails(SignParams(strokes, 2f, rect, pages = emptyList()))
    }

    @Test
    fun originalIsNotModified() {
        val src = pdf(page())
        val before = src.readBytes()
        sign(src, SignParams(strokes, 2f, NRect(0.5f, 0.25f, 0.9f, 0.5f)))
        assertTrue(before.contentEquals(src.readBytes()))
        assertFalse(src.name.contains("imzolangan"))
    }
}
