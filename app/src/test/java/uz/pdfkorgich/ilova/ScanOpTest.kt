package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.ScanMode
import uz.pdfkorgich.ilova.engine.ops.ScanOp
import uz.pdfkorgich.ilova.engine.ops.ScanPage
import uz.pdfkorgich.ilova.engine.ops.ScanParams
import uz.pdfkorgich.ilova.engine.ops.ScanPoint
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScanOpTest {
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

    private fun pt(x: Float, y: Float) = ScanPoint(x, y)

    /** Çap yarmi qizil, öng yarmi ko'k rasm (yuqori sifatli JPEG). Kodlanmasa test o'tkaziladi. */
    private fun halfImage(name: String, w: Int = 200, h: Int = 100): File {
        val f = File(tmp.root, name)
        val bmp = halfBitmap(w, h)
        try {
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        } catch (e: Throwable) {
            assumeTrue("Robolectric rasm kodlay olmadi: $e", false)
        } finally {
            bmp.recycle()
        }
        assumeTrue(f.length() > 100)
        return f
    }

    private fun halfBitmap(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) {
            bmp.setPixel(x, y, if (x < w / 2) Color.rgb(220, 20, 20) else Color.rgb(20, 20, 220))
        }
        return bmp
    }

    // ------------------------------------------------------------------ sof geometriya

    @Test
    fun ordersCornersRegardlessOfInputOrder() {
        val tl = pt(0.1f, 0.1f)
        val tr = pt(0.9f, 0.15f)
        val br = pt(0.85f, 0.9f)
        val bl = pt(0.12f, 0.8f)
        val expected = listOf(tl, tr, br, bl)
        assertEquals(expected, ScanOp.orderCorners(listOf(tl, tr, br, bl)))
        assertEquals(expected, ScanOp.orderCorners(listOf(br, bl, tl, tr)))
        assertEquals(expected, ScanOp.orderCorners(listOf(bl, tr, tl, br)))
        assertEquals(expected, ScanOp.orderCorners(listOf(tr, tl, bl, br)))
    }

    @Test
    fun validQuadAcceptsConvexAndRejectsDegenerate() {
        assertTrue(ScanOp.isValidQuad(ScanOp.DEFAULT_CORNERS))
        assertTrue(ScanOp.isValidQuad(ScanOp.FULL_CORNERS))
        // kesişgan («bantik») tartib
        assertFalse(ScanOp.isValidQuad(listOf(pt(0.1f, 0.1f), pt(0.9f, 0.9f), pt(0.9f, 0.1f), pt(0.1f, 0.9f))))
        // bitta çiziqda
        assertFalse(ScanOp.isValidQuad(listOf(pt(0.1f, 0.5f), pt(0.4f, 0.5f), pt(0.7f, 0.5f), pt(0.9f, 0.5f))))
        // juda kiçik
        assertFalse(ScanOp.isValidQuad(listOf(pt(0.5f, 0.5f), pt(0.55f, 0.5f), pt(0.55f, 0.55f), pt(0.5f, 0.55f))))
        // 3 nuqta
        assertFalse(ScanOp.isValidQuad(listOf(pt(0f, 0f), pt(1f, 0f), pt(1f, 1f))))
    }

    @Test
    fun crossedCornersBecomeValidAfterOrdering() {
        val crossed = listOf(pt(0.1f, 0.1f), pt(0.9f, 0.9f), pt(0.9f, 0.1f), pt(0.1f, 0.9f))
        assertTrue(ScanOp.isValidQuad(ScanOp.orderCorners(crossed)))
    }

    @Test
    fun clampKeepsPointsInsideUnitSquare() {
        val c = ScanOp.clamp01(pt(-0.2f, 1.7f))
        assertEquals(0f, c.x, 0f)
        assertEquals(1f, c.y, 0f)
    }

    @Test
    fun outputSizeAveragesOppositeSides() {
        // yuqori tomon 100, pastki tomon (0,200)-(120,220): en — ikkalasining o'rtachasi; bo'y — çap va öng o'rtachasi
        val px = listOf(pt(0f, 0f), pt(100f, 0f), pt(120f, 220f), pt(0f, 200f))
        val (w, h) = ScanOp.outputSize(px)
        val expectedW = ((100.0 + Math.hypot(120.0, 20.0)) / 2.0).let { Math.round(it).toInt() }
        val expectedH = ((200.0 + Math.hypot(20.0, 220.0)) / 2.0).let { Math.round(it).toInt() }
        assertEquals(expectedW, w)
        assertEquals(expectedH, h)
    }

    @Test
    fun outputSizeIsCappedBySideAndPixels() {
        val big = listOf(pt(0f, 0f), pt(6000f, 0f), pt(6000f, 8000f), pt(0f, 8000f))
        val (w, h) = ScanOp.outputSize(big)
        assertTrue(w <= ScanOp.MAX_SIDE && h <= ScanOp.MAX_SIDE)
        assertTrue(w.toLong() * h <= ScanOp.MAX_PIXELS + 2L * ScanOp.MAX_SIDE)
        // nisbat saqlanadi (3:4)
        assertTrue(abs(w.toFloat() / h - 0.75f) < 0.01f)
        // uzun tomon: 2480 dan oşmaydi, ammo 6 mln piksel birinçi bölib qoladi
        val wide = listOf(pt(0f, 0f), pt(5000f, 0f), pt(5000f, 3000f), pt(0f, 3000f))
        val (ww, wh) = ScanOp.outputSize(wide)
        assertTrue(ww <= ScanOp.MAX_SIDE)
        assertTrue(ww > wh)
    }

    @Test
    fun outputSizeIsNotUpscaled() {
        val small = listOf(pt(0f, 0f), pt(50f, 0f), pt(50f, 30f), pt(0f, 30f))
        assertEquals(50 to 30, ScanOp.outputSize(small))
    }

    @Test
    fun outputSizeRejectsCollapsedQuad() {
        val flat = listOf(pt(0f, 0f), pt(0.2f, 0f), pt(0.2f, 0.2f), pt(0f, 0.2f))
        try {
            ScanOp.outputSize(flat)
            fail("juda kiçik to'rtburçak qabul qilindi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }

    @Test
    fun pageSizeKeepsRatioWithA4LongSide() {
        val (w, h) = ScanOp.pageSizePt(1000, 2000)
        assertEquals(ScanOp.PAGE_LONG_PT, h, 0.01f)
        assertEquals(ScanOp.PAGE_LONG_PT / 2f, w, 0.01f)
        val (lw, lh) = ScanOp.pageSizePt(3000, 1500)
        assertEquals(ScanOp.PAGE_LONG_PT, lw, 0.01f)
        assertEquals(ScanOp.PAGE_LONG_PT / 2f, lh, 0.01f)
    }

    @Test
    fun otsuSeparatesTwoPeaks() {
        val hist = IntArray(256)
        hist[30] = 500
        hist[220] = 500
        val t = ScanOp.otsu(hist)
        assertTrue("çegara $t", t in 30 until 220)
        // bir xil rang: xato bermaydi
        assertEquals(128, ScanOp.otsu(IntArray(256)))
        val white = IntArray(256).also { it[255] = 1000 }
        assertTrue(ScanOp.otsu(white) in 0..255)
    }

    // ------------------------------------------------------------------ rasm bilan

    @Test
    fun correctCropsAndKeepsSidesInColorMode() {
        val src = halfBitmap(200, 100)
        try {
            // butun rasm
            val full = ScanOp.correct(src, ScanOp.FULL_CORNERS, ScanMode.Color)
            try {
                assertEquals(200, full.width)
                assertEquals(100, full.height)
                val l = full.getPixel(full.width / 4, full.height / 2)
                val r = full.getPixel(3 * full.width / 4, full.height / 2)
                assertTrue("çap yarmi qizil", Color.red(l) > Color.blue(l))
                assertTrue("öng yarmi ko'k", Color.blue(r) > Color.red(r))
            } finally {
                full.recycle()
            }
            // faqat çap yarmi: hammasi qizil
            val leftHalf = listOf(pt(0.05f, 0f), pt(0.45f, 0f), pt(0.45f, 1f), pt(0.05f, 1f))
            val part = ScanOp.correct(src, leftHalf, ScanMode.Color)
            try {
                assertTrue(part.width in 70..90)
                val mid = part.getPixel(part.width / 2, part.height / 2)
                assertTrue(Color.red(mid) > Color.blue(mid))
            } finally {
                part.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    @Test
    fun grayModeRemovesColor() {
        val src = halfBitmap(120, 60)
        try {
            val out = ScanOp.correct(src, ScanOp.FULL_CORNERS, ScanMode.Gray)
            try {
                val p = out.getPixel(out.width / 4, out.height / 2)
                assertTrue(abs(Color.red(p) - Color.green(p)) < 12)
                assertTrue(abs(Color.green(p) - Color.blue(p)) < 12)
            } finally {
                out.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    @Test
    fun blackWhiteModeGivesOnlyTwoLevels() {
        val src = halfBitmap(120, 60)
        try {
            val out = ScanOp.correct(src, ScanOp.FULL_CORNERS, ScanMode.BlackWhite)
            try {
                for (x in listOf(out.width / 4, 3 * out.width / 4)) {
                    val p = out.getPixel(x, out.height / 2)
                    assertTrue("faqat qora yoki oq: ${Integer.toHexString(p)}", p == Color.BLACK || p == Color.WHITE)
                }
            } finally {
                out.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    // ------------------------------------------------------------------ e2e

    @Test
    fun producesOnePdfPagePerScanPage() {
        val a = halfImage("a.jpg", 200, 100)
        val b = halfImage("b.jpg", 100, 200)
        val params = ScanParams(
            pages = listOf(
                ScanPage(0, ScanOp.DEFAULT_CORNERS),
                ScanPage(1, ScanOp.FULL_CORNERS),
                ScanPage(0, listOf(pt(0.05f, 0f), pt(0.45f, 0f), pt(0.45f, 1f), pt(0.05f, 1f))),
            ),
            mode = ScanMode.Gray,
        )
        val out = tmp.newFolder()
        val res = ScanOp.run(listOf(OpFile(a, "a.jpg"), OpFile(b, "b.jpg")), params, out, ctx(), sink)
        assertEquals(1, res.files.size)
        val pdf = res.files[0]
        assertEquals("skaner.pdf", pdf.name)
        PDDocument.load(pdf).use { d ->
            assertEquals(3, d.numberOfPages)
            val p0: PDPage = d.getPage(0)
            // sahifa nisbati rasm nisbatiga yaqin; uzun tomon ~A4
            val w0 = p0.mediaBox.width
            val h0 = p0.mediaBox.height
            assertTrue(w0 > h0)
            assertEquals(ScanOp.PAGE_LONG_PT, w0, 1f)
            val p1 = d.getPage(1)
            assertTrue(p1.mediaBox.height > p1.mediaBox.width)
            assertEquals(ScanOp.PAGE_LONG_PT, p1.mediaBox.height, 1f)
            assertNotNull(p1.resources)
        }
    }

    @Test
    fun secondRunDoesNotOverwriteExistingFile() {
        val a = halfImage("a.jpg")
        val params = ScanParams(listOf(ScanPage(0, ScanOp.FULL_CORNERS)), ScanMode.Color)
        val out = tmp.newFolder()
        val r1 = ScanOp.run(listOf(OpFile(a, "a.jpg")), params, out, ctx(), sink)
        val r2 = ScanOp.run(listOf(OpFile(a, "a.jpg")), params, out, ctx(), sink)
        assertEquals("skaner.pdf", r1.files[0].name)
        assertEquals("skaner (2).pdf", r2.files[0].name)
    }

    @Test
    fun pdfInputIsRejected() {
        val pdf = File(tmp.root, "x.pdf")
        PDDocument().use { d ->
            d.addPage(PDPage())
            d.save(pdf)
        }
        val params = ScanParams(listOf(ScanPage(0, ScanOp.FULL_CORNERS)), ScanMode.Color)
        try {
            ScanOp.run(listOf(OpFile(pdf, "x.pdf")), params, tmp.newFolder(), ctx(), sink)
            fail("PDF kirişi qabul qilindi")
        } catch (e: OpFail.BadInput) {
            assertTrue(e.message!!.contains("x.pdf"))
        }
    }

    @Test
    fun badCornersAndEmptyPagesAreRejected() {
        val a = halfImage("a.jpg")
        val files = listOf(OpFile(a, "a.jpg"))
        try {
            ScanOp.run(files, ScanParams(emptyList(), ScanMode.Color), tmp.newFolder(), ctx(), sink)
            fail("bo'sh sahifalar qabul qilindi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
        val tiny = listOf(pt(0.5f, 0.5f), pt(0.51f, 0.5f), pt(0.51f, 0.51f), pt(0.5f, 0.51f))
        try {
            ScanOp.run(files, ScanParams(listOf(ScanPage(0, tiny)), ScanMode.Color), tmp.newFolder(), ctx(), sink)
            fail("kiçik to'rtburçak qabul qilindi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
        try {
            ScanOp.run(files, ScanParams(listOf(ScanPage(5, ScanOp.FULL_CORNERS)), ScanMode.Color), tmp.newFolder(), ctx(), sink)
            fail("noto'g'ri rasm tartibi qabul qilindi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
