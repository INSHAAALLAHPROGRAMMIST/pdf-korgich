package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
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
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRenderer
import uz.pdfkorgich.ilova.engine.ops.PdfToImagesOp
import uz.pdfkorgich.ilova.engine.ops.PdfToImagesParams
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.RasterFormat
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfToImagesOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    /** Pdfium o'rnida: so'ralgan o'lçamni yozib oladi, o'zi kiçik oq bitmap qaytaradi. */
    private class FakeRenderer(
        private val sizes: List<PageSize>,
        private val openError: Throwable? = null,
    ) : PageRenderer {
        val requests = ArrayList<Triple<Int, Int, Int>>() // (sahifa, w, h)
        val bitmaps = ArrayList<Bitmap>()
        var closed = false
        var openedWith: String? = null

        override fun open(file: File, password: String?) {
            openedWith = password
            if (openError != null) throw openError
        }

        override fun pageCount(): Int = sizes.size
        override fun size(index: Int): PageSize = sizes[index]
        override fun render(index: Int, width: Int, height: Int): Bitmap {
            requests.add(Triple(index, width, height))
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

    private fun run(
        r: FakeRenderer,
        params: PdfToImagesParams,
        sink: ProgressSink = Sink(),
        label: String = "doc.pdf",
        password: String? = null,
    ) = PdfToImagesOp.run(
        listOf(OpFile(tmp.newFile(), label, password)),
        params,
        tmp.newFolder(),
        OpContext(tmpDir = tmp.newFolder(), font = { throw IllegalStateException("kerak emas") }, newRenderer = { r }),
        sink,
    )

    @Test
    fun allPagesBecomeNamedPngFiles() {
        val r = FakeRenderer(listOf(a4, a4, a4))
        val res = run(r, PdfToImagesParams())
        assertEquals(listOf("doc-sahifa-1.png", "doc-sahifa-2.png", "doc-sahifa-3.png"), res.files.map { it.name })
        assertTrue(res.files.all { it.length() > 0 })
        assertEquals("3 ta rasm", res.note)
        assertTrue(r.closed)
    }

    @Test
    fun pixelSizeFollowsDpi() {
        val r = FakeRenderer(listOf(a4))
        run(r, PdfToImagesParams(dpi = 150))
        run(r, PdfToImagesParams(dpi = 72))
        run(r, PdfToImagesParams(dpi = 300))
        // 612 x 792 pt: 150 dpi → 1275 x 1650, 72 dpi → 612 x 792, 300 dpi → 2550 x 3300
        assertEquals(listOf(Triple(0, 1275, 1650), Triple(0, 612, 792), Triple(0, 2550, 3300)), r.requests)
    }

    @Test
    fun hugePageIsScaledDownToPixelLimit() {
        val r = FakeRenderer(listOf(PageSize(3000f, 3000f), a4))
        val res = run(r, PdfToImagesParams(dpi = 150))
        val (_, w, h) = r.requests[0]
        assertTrue("$w x $h", w.toLong() * h <= PdfToImagesOp.MAX_PIXELS)
        assertTrue("$w x $h", w.toLong() * h > PdfToImagesOp.MAX_PIXELS * 9 / 10)
        assertEquals(w.toDouble(), h.toDouble(), 2.0) // kvadrat sahifa kvadrat qoladi
        // oddiy sahifa kiçraymaydi
        assertEquals(Triple(1, 1275, 1650), r.requests[1])
        assertTrue(res.note!!.contains("kiçraytirildi"))
    }

    @Test
    fun normalPagesDoNotMentionShrinking() {
        val res = run(FakeRenderer(listOf(a4)), PdfToImagesParams())
        assertFalse(res.note!!.contains("kiçraytirildi"))
    }

    @Test
    fun onlyChosenPagesAreRenderedAndNamedByPageNumber() {
        val r = FakeRenderer(listOf(a4, a4, a4, a4, a4))
        val res = run(r, PdfToImagesParams(ranges = listOf(1..2, 4..4), format = RasterFormat.Jpg))
        assertEquals(listOf("doc-sahifa-2.jpg", "doc-sahifa-3.jpg", "doc-sahifa-5.jpg"), res.files.map { it.name })
        assertEquals(listOf(1, 2, 4), r.requests.map { it.first })
        assertEquals("3 ta rasm", res.note)
    }

    @Test
    fun repeatedPageIsRenderedOnce() {
        val r = FakeRenderer(listOf(a4, a4))
        val res = run(r, PdfToImagesParams(ranges = listOf(0..1, 1..1)))
        assertEquals(2, res.files.size)
        assertEquals(2, r.requests.size)
    }

    @Test
    fun everyBitmapIsRecycled() {
        val r = FakeRenderer(listOf(a4, a4, a4))
        run(r, PdfToImagesParams())
        assertEquals(3, r.bitmaps.size)
        assertTrue(r.bitmaps.all { it.isRecycled })
    }

    @Test
    fun cancelStopsEarlyAndStillClosesRenderer() {
        val r = FakeRenderer(listOf(a4, a4, a4, a4, a4))
        try {
            run(r, PdfToImagesParams(), Sink(stopAfter = 3))
            fail("Cancelled kutilgan edi")
        } catch (e: OpFail) {
            assertTrue(e === OpFail.Cancelled)
        }
        // step(0) + 2 ta sahifa: uçinçi çaqiruvdan keyin to'xtaydi
        assertEquals(2, r.requests.size)
        assertTrue(r.closed)
        assertTrue(r.bitmaps.all { it.isRecycled })
    }

    @Test
    fun progressReportsEveryPage() {
        val sink = Sink()
        run(FakeRenderer(listOf(a4, a4, a4)), PdfToImagesParams(), sink)
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3, 3 to 3), sink.steps)
    }

    @Test
    fun passwordErrorsAreMapped() {
        val need = FakeRenderer(emptyList(), RuntimeException("Password required or incorrect password."))
        try {
            run(need, PdfToImagesParams(), label = "sir.pdf")
            fail("NeedPassword kutilgan edi")
        } catch (e: OpFail.NeedPassword) {
            assertEquals("sir.pdf", e.label)
        }
        assertTrue(need.closed)

        val wrong = FakeRenderer(emptyList(), RuntimeException("incorrect password"))
        try {
            run(wrong, PdfToImagesParams(), password = "xato")
            fail("WrongPassword kutilgan edi")
        } catch (e: OpFail.WrongPassword) {
            // kutilgan
        }
        assertEquals("xato", wrong.openedWith)
    }

    @Test
    fun otherOpenFailureIsBroken() {
        val r = FakeRenderer(emptyList(), RuntimeException("format error"))
        try {
            run(r, PdfToImagesParams(), label = "bad.pdf")
            fail("Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertEquals("bad.pdf", e.label)
        }
        assertTrue(r.closed)
    }

    @Test
    fun rangeBeyondDocumentIsBadInput() {
        val r = FakeRenderer(listOf(a4, a4))
        try {
            run(r, PdfToImagesParams(ranges = listOf(0..2)))
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertTrue(e.message!!.contains("2 sahifa"))
        }
        assertTrue(r.requests.isEmpty())
        assertTrue(r.closed)
    }

    @Test
    fun pixelSizeNeverReturnsZero() {
        val (w, h, _) = PdfToImagesOp.pixelSize(0.1f, 0.1f, 72)
        assertEquals(1, w)
        assertEquals(1, h)
    }
}
