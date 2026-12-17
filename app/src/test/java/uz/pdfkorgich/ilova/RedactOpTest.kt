package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import android.graphics.Color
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
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRenderer
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.RedactArea
import uz.pdfkorgich.ilova.engine.ops.RedactOp
import uz.pdfkorgich.ilova.engine.ops.RedactParams
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RedactOpTest {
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

    /** Pdfium o'rnida: so'ralgan sahifa va o'lçamni yozib oladi, 8x8 oq bitmap qaytaradi. */
    private class FakeRenderer : PageRenderer {
        val requests = ArrayList<Triple<Int, Int, Int>>()
        val bitmaps = ArrayList<Bitmap>()
        var closed = false

        override fun open(file: File, password: String?) {}
        override fun pageCount(): Int = 0
        override fun size(index: Int): PageSize = PageSize(1f, 1f)
        override fun render(index: Int, width: Int, height: Int): Bitmap {
            requests.add(Triple(index, width, height))
            val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.WHITE)
            bitmaps.add(b)
            return b
        }

        override fun close() {
            closed = true
        }
    }

    private val labels = listOf("ALFA", "BETA", "GAMMA")

    /** Har sahifada özgaça matn; [rotations] — asl aylantirişlar; hamma sahifa 300 x 400. */
    private fun sample(rotations: List<Int> = listOf(0, 0, 0)): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            labels.forEachIndexed { i, text ->
                val p = PDPage(PDRectangle(300f, 400f))
                p.rotation = rotations[i]
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 18f)
                    cs.newLineAtOffset(50f, 200f)
                    cs.showText(text)
                    cs.endText()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun area(page: Int, rect: NRect = NRect(0.1f, 0.1f, 0.6f, 0.4f)) = RedactArea(page, rect)

    private fun redact(
        src: File,
        areas: List<RedactArea>,
        r: FakeRenderer = FakeRenderer(),
        label: String = "kitob.pdf",
    ): File {
        val res = RedactOp.run(
            listOf(OpFile(src, label)),
            RedactParams(areas),
            tmp.newFolder(),
            OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) }, newRenderer = { r }),
            sink,
        )
        assertEquals(1, res.files.size)
        return res.files[0]
    }

    private fun texts(f: File): List<String> = PDDocument.load(f).use { d ->
        (1..d.numberOfPages).map { n ->
            val s = PDFTextStripper()
            s.startPage = n
            s.endPage = n
            s.getText(d).replace(Regex("\\s+"), "") // aylantirilgan sahifada harflar qatorlarga bölinadi
        }
    }

    @Test
    fun redactedPageLosesTextOthersKeepIt() {
        val src = sample()
        assertEquals(labels, texts(src)) // oracle: asl faylda matn bor
        val out = redact(src, listOf(area(1)))
        val t = texts(out)
        assertEquals(3, t.size)
        assertEquals("ALFA", t[0])
        assertEquals("", t[1])
        assertEquals("GAMMA", t[2])
        assertEquals("kitob-qoraytirilgan.pdf", out.name)
    }

    @Test
    fun redactedPageIsOneImageWithoutAnnotations() {
        val out = redact(sample(), listOf(area(0)))
        PDDocument.load(out).use { d ->
            val p = d.getPage(0)
            assertTrue(p.annotations.isEmpty())
            val names = p.resources.xObjectNames.toList()
            assertEquals(1, names.size)
            assertTrue(p.resources.isImageXObject(names[0]))
            assertTrue(p.resources.fontNames.none())
        }
    }

    @Test
    fun pageCountAndOrderArePreserved() {
        val out = redact(sample(), listOf(area(0), area(2)))
        val t = texts(out)
        assertEquals(listOf("", "BETA", ""), t)
    }

    @Test
    fun severalAreasOnOnePageRenderThePageOnce() {
        val r = FakeRenderer()
        val out = redact(sample(), listOf(area(1), area(1, NRect(0.5f, 0.5f, 0.9f, 0.9f)), area(1)), r)
        assertEquals(1, r.requests.size)
        assertEquals(1, r.requests[0].first)
        assertEquals(3, texts(out).size)
        assertEquals("1 sahifa rasmga aylantirildi", note(sample(), listOf(area(1), area(1))))
    }

    private fun note(src: File, areas: List<RedactArea>): String? =
        RedactOp.run(
            listOf(OpFile(src, "kitob.pdf")),
            RedactParams(areas),
            tmp.newFolder(),
            OpContext(
                tmpDir = tmp.newFolder(),
                font = { ByteArrayInputStream(ByteArray(0)) },
                newRenderer = { FakeRenderer() },
            ),
            sink,
        ).note

    @Test
    fun pageSizeEqualsVisibleSize() {
        val src = sample(rotations = listOf(0, 90, 270))
        val r = FakeRenderer()
        val out = redact(src, listOf(area(0), area(1), area(2)), r)
        PDDocument.load(out).use { d ->
            // 0° — 300 x 400; 90° va 270° — köringan 400 x 300
            val sizes = (0 until 3).map { d.getPage(it).mediaBox.let { b -> b.width to b.height } }
            assertEquals(listOf(300f to 400f, 400f to 300f, 400f to 300f), sizes)
            assertTrue((0 until 3).all { d.getPage(it).rotation == 0 })
        }
        // rasm so'rovi ham köringan o'lçamda: 150 dpi
        assertEquals(Triple(0, 625, 833), r.requests[0])
        assertEquals(Triple(1, 833, 625), r.requests[1])
        assertEquals(Triple(2, 833, 625), r.requests[2])
    }

    @Test
    fun rotatedSourceLosesTextToo() {
        val out = redact(sample(rotations = listOf(0, 90, 0)), listOf(area(1)))
        assertEquals(listOf("ALFA", "", "GAMMA"), texts(out))
    }

    @Test
    fun everyBitmapIsRecycledAndRendererClosed() {
        val r = FakeRenderer()
        redact(sample(), listOf(area(0), area(1)), r)
        assertEquals(2, r.bitmaps.size)
        assertTrue(r.bitmaps.all { it.isRecycled })
        assertTrue(r.closed)
    }

    @Test
    fun sourceFileIsNotModified() {
        val src = sample()
        val before = src.readBytes()
        redact(src, listOf(area(0)))
        assertTrue(before.contentEquals(src.readBytes()))
        assertEquals(labels, texts(src))
    }

    @Test
    fun emptyAreasIsBadInput() {
        val r = FakeRenderer()
        try {
            redact(sample(), emptyList(), r)
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertFalse(e.message.isNullOrBlank())
        }
        assertTrue(r.requests.isEmpty())
    }

    @Test
    fun pageOutOfRangeAndEmptyRectAreBadInput() {
        for (bad in listOf(area(3), area(-1), area(0, NRect(0.3f, 0.3f, 0.3f, 0.8f)))) {
            try {
                redact(sample(), listOf(bad))
                fail("BadInput kutilgan edi: $bad")
            } catch (e: OpFail.BadInput) {
                // kutilgan
            }
        }
    }

    @Test
    fun needsExactlyOneInput() {
        val f = OpFile(sample(), "kitob.pdf")
        try {
            RedactOp.run(
                listOf(f, f),
                RedactParams(listOf(area(0))),
                tmp.newFolder(),
                OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) }),
                sink,
            )
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
