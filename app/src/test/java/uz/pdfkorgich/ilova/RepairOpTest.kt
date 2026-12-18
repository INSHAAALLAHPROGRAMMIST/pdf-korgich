package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.OpOutput
import uz.pdfkorgich.ilova.engine.ops.PageRenderer
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.RepairOp
import uz.pdfkorgich.ilova.engine.ops.RepairParams
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepairOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    /** Pdfium o'rnida: [failOn] dagi sahifalarni render qilolmaydi, qolganlari uçun kiçik oq bitmap beradi. */
    private class FakeRenderer(
        private val sizes: List<PageSize>,
        private val openError: Throwable? = null,
        private val failOn: Set<Int> = emptySet(),
    ) : PageRenderer {
        val requests = ArrayList<Triple<Int, Int, Int>>()
        val bitmaps = ArrayList<Bitmap>()
        var closed = false

        override fun open(file: File, password: String?) {
            if (openError != null) throw openError
        }

        override fun pageCount(): Int = sizes.size
        override fun size(index: Int): PageSize = sizes[index]
        override fun render(index: Int, width: Int, height: Int): Bitmap {
            requests.add(Triple(index, width, height))
            if (index in failOn) throw RuntimeException("render xato")
            val b = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            bitmaps.add(b)
            return b
        }

        override fun close() {
            closed = true
        }
    }

    private class Sink(private val stopAfter: Int = Int.MAX_VALUE) : ProgressSink {
        val steps = ArrayList<Pair<Int, Int>>()
        override val cancelled: Boolean get() = steps.size >= stopAfter
        override fun step(done: Int, total: Int) {
            steps.add(done to total)
        }
    }

    private val a4 = PageSize(612f, 792f)

    private fun healthy(pages: Int = 3): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            repeat(pages) { i ->
                val p = PDPage(PDRectangle(300f, 400f))
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 18f)
                    cs.newLineAtOffset(50f, 200f)
                    cs.showText("Sahifa${i + 1}")
                    cs.endText()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun garbage(): File {
        val f = tmp.newFile()
        f.writeBytes(ByteArray(2000) { ((it * 31 + 7) % 251).toByte() })
        return f
    }

    private fun run(
        src: File,
        renderer: FakeRenderer? = null,
        sink: ProgressSink = Sink(),
        label: String = "doc.pdf",
    ): OpOutput {
        val ctx = if (renderer != null) {
            OpContext(tmpDir = tmp.newFolder(), font = { throw IllegalStateException("kerak emas") }, newRenderer = { renderer })
        } else {
            OpContext(tmpDir = tmp.newFolder(), font = { throw IllegalStateException("kerak emas") })
        }
        return RepairOp.run(listOf(OpFile(src, label)), RepairParams, tmp.newFolder(), ctx, sink)
    }

    private fun pageCount(f: File): Int = PDDocument.load(f).use { it.numberOfPages }

    private fun text(f: File, page: Int): String = PDDocument.load(f).use { d ->
        val s = PDFTextStripper()
        s.startPage = page + 1
        s.endPage = page + 1
        s.getText(d).replace(Regex("\\s+"), "")
    }

    @Test
    fun healthyFileIsResavedWithTextAndOriginalUntouched() {
        val src = healthy(3)
        val before = src.readBytes()
        val r = FakeRenderer(listOf(a4, a4, a4))
        val res = run(src, r)
        assertEquals(1, res.files.size)
        assertEquals("doc-tuzatilgan.pdf", res.files[0].name)
        assertEquals(3, pageCount(res.files[0]))
        assertEquals("Sahifa1", text(res.files[0], 0))
        assertEquals("Sahifa3", text(res.files[0], 2))
        assertTrue(res.note!!.contains("3 sahifa saqlandi"))
        assertFalse(res.note!!.contains("rasm"))
        assertTrue(r.requests.isEmpty()) // Pdfium kerak bölmadi
        assertArrayEquals(before, src.readBytes())
    }

    @Test
    fun truncatedFileEndsWithReadableResult() {
        val src = healthy(3)
        val bytes = src.readBytes()
        src.writeBytes(bytes.copyOf(bytes.size - 150)) // trailer va startxref kesildi
        val r = FakeRenderer(listOf(a4, a4, a4))
        val res = run(src, r)
        val out = res.files[0]
        val pages = pageCount(out)
        assertTrue("sahifalar: $pages", pages in 1..3)
        assertNotNull(res.note)
        if (r.requests.isEmpty()) {
            // PdfBox özi tikladi: matn saqlanadi
            assertEquals("Sahifa1", text(out, 0))
        } else {
            assertTrue(res.note!!.contains("matn yöq"))
        }
    }

    @Test
    fun brokenXrefIsRebuilt() {
        val src = healthy(3)
        val s = String(src.readBytes(), Charsets.ISO_8859_1)
        val broken = s.replace(Regex("startxref\\s+\\d+"), "startxref\n9999999")
        assertTrue(broken != s)
        src.writeBytes(broken.toByteArray(Charsets.ISO_8859_1))
        val r = FakeRenderer(listOf(a4, a4, a4))
        val res = run(src, r)
        assertEquals(3, pageCount(res.files[0]))
        if (r.requests.isEmpty()) {
            assertEquals("Sahifa2", text(res.files[0], 1))
        }
    }

    @Test
    fun garbageWithoutRendererIsBroken() {
        try {
            run(garbage(), label = "axlat.pdf")
            fail("Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertEquals("axlat.pdf", e.label)
        }
    }

    @Test
    fun garbageWithFailingRendererIsBroken() {
        val r = FakeRenderer(emptyList(), RuntimeException("format error"))
        try {
            run(garbage(), r, label = "axlat.pdf")
            fail("Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertEquals("axlat.pdf", e.label)
        }
        assertTrue(r.closed)
    }

    @Test
    fun garbageFallsBackToImagePages() {
        val r = FakeRenderer(listOf(a4, a4, a4))
        val res = run(garbage(), r)
        val out = res.files[0]
        assertEquals("doc-tuzatilgan.pdf", out.name)
        PDDocument.load(out).use { d ->
            assertEquals(3, d.numberOfPages)
            for (i in 0 until 3) {
                assertTrue(d.getPage(i).resources.xObjectNames.toList().isNotEmpty())
                assertEquals(612f, d.getPage(i).mediaBox.width, 0.5f)
            }
        }
        // 612 x 792 pt, 150 dpi → 1275 x 1650
        assertEquals(listOf(Triple(0, 1275, 1650), Triple(1, 1275, 1650), Triple(2, 1275, 1650)), r.requests)
        assertTrue(res.note!!.contains("rasm"))
        assertTrue(res.note!!.contains("matn yöq"))
        assertTrue(res.note!!.contains("3 sahifa"))
        assertTrue(r.closed)
        assertTrue(r.bitmaps.all { it.isRecycled })
    }

    @Test
    fun unrenderablePageIsSkippedAndReported() {
        val r = FakeRenderer(listOf(a4, a4, a4), failOn = setOf(1))
        val res = run(garbage(), r)
        assertEquals(2, pageCount(res.files[0]))
        assertTrue(res.note!!.contains("1 sahifa tiklanmadi"))
        assertTrue(r.bitmaps.all { it.isRecycled })
    }

    @Test
    fun nothingRenderableIsBroken() {
        val r = FakeRenderer(listOf(a4, a4), failOn = setOf(0, 1))
        try {
            run(garbage(), r)
            fail("Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            // kutilgan
        }
        assertTrue(r.closed)
    }

    @Test
    fun cancelDuringImagePagesStopsAndCleansUp() {
        val r = FakeRenderer(listOf(a4, a4, a4, a4, a4))
        try {
            run(garbage(), r, Sink(stopAfter = 3))
            fail("Cancelled kutilgan edi")
        } catch (e: OpFail) {
            assertTrue(e === OpFail.Cancelled)
        }
        assertEquals(2, r.requests.size)
        assertTrue(r.closed)
        assertTrue(r.bitmaps.all { it.isRecycled })
    }

    @Test
    fun cancelOnHealthyFileStops() {
        try {
            run(healthy(4), sink = Sink(stopAfter = 2))
            fail("Cancelled kutilgan edi")
        } catch (e: OpFail) {
            assertTrue(e === OpFail.Cancelled)
        }
    }

    @Test
    fun exactlyOneInputRequired() {
        val a = OpFile(healthy(1), "a.pdf")
        val b = OpFile(healthy(1), "b.pdf")
        try {
            RepairOp.run(
                listOf(a, b),
                RepairParams,
                tmp.newFolder(),
                OpContext(tmpDir = tmp.newFolder(), font = { throw IllegalStateException() }),
                Sink(),
            )
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
