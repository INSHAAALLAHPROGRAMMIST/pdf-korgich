package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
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
import uz.pdfkorgich.ilova.engine.ops.CompressLevel
import uz.pdfkorgich.ilova.engine.ops.CompressOp
import uz.pdfkorgich.ilova.engine.ops.CompressParams
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CompressOpTest {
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

    private fun compress(src: File, level: CompressLevel, label: String = "kitob.pdf") =
        CompressOp.run(listOf(OpFile(src, label)), CompressParams(level), tmp.newFolder(), ctx(), sink)

    /** Shovqinli (siqilmaydigan) JPEG rasm + matn: [pages] sahifa, har birida bitta rasm. Rasm yaratilmasa — test o'tkaziladi. */
    private fun imagePdf(name: String, pages: Int = 2): File {
        val f = File(tmp.root, name)
        val rnd = Random(7)
        val side = 1400
        val px = IntArray(side * side) { 0xFF000000.toInt() or rnd.nextInt(0x1000000) }
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, side, 0, 0, side, side)
        bmp.setHasAlpha(false)
        try {
            PDDocument().use { d ->
                val img = JPEGFactory.createFromImage(d, bmp, 0.95f)
                for (i in 1..pages) {
                    val p = PDPage(PDRectangle(300f, 300f))
                    d.addPage(p)
                    PDPageContentStream(d, p).use { cs ->
                        cs.drawImage(img, 0f, 0f, 300f, 300f)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 14f)
                        cs.newLineAtOffset(20f, 20f)
                        cs.showText("Salom$i")
                        cs.endText()
                    }
                }
                d.save(f)
            }
        } catch (e: Throwable) {
            assumeTrue("Robolectric rasm kodlay olmadi: $e", false)
        } finally {
            bmp.recycle()
        }
        assumeTrue(f.length() > 20_000)
        return f
    }

    private fun textPdf(name: String): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            val p = PDPage(PDRectangle(300f, 300f))
            d.addPage(p)
            PDPageContentStream(d, p).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(20f, 200f)
                cs.showText("Faqat matn")
                cs.endText()
            }
            d.save(f)
        }
        return f
    }

    private fun text(f: File, page: Int): String = PDDocument.load(f).use { d ->
        PDFTextStripper().apply { startPage = page; endPage = page }.getText(d).replace(Regex("\\s+"), "")
    }

    private fun pageCount(f: File): Int = PDDocument.load(f).use { it.numberOfPages }

    @Test
    fun strongShrinksImagePdfAndKeepsPagesAndText() {
        val src = imagePdf("a.pdf")
        val res = compress(src, CompressLevel.Strong)
        val out = res.files.single()
        assertEquals("kitob-siqilgan.pdf", out.name)
        assertTrue("${out.length()} < ${src.length()} bölişi kerak; why=${CompressOp.lastWhy} note=${res.note}", out.length() < src.length())
        assertEquals(2, pageCount(out))
        assertEquals("Salom1", text(out, 1))
        assertEquals("Salom2", text(out, 2))
        assertTrue(res.note!!.contains("→") && res.note!!.contains("−"))
    }

    @Test
    fun mediumShrinksToo() {
        val src = imagePdf("b.pdf", pages = 1)
        val out = compress(src, CompressLevel.Medium).files.single()
        assertTrue(out.length() < src.length())
        assertEquals("Salom1", text(out, 1))
    }

    @Test
    fun sharedImageIsRecodedOnce() {
        // ikki sahifada bitta rasm: natija ikki nusxa bölmasligi kerak (asldan kiçik qoladi)
        val src = imagePdf("c.pdf", pages = 3)
        val out = compress(src, CompressLevel.Strong).files.single()
        assertEquals(3, pageCount(out))
        assertTrue(out.length() < src.length() / 2)
    }

    @Test
    fun lightKeepsPagesAndText() {
        val src = imagePdf("d.pdf")
        val res = compress(src, CompressLevel.Light)
        val out = res.files.single()
        assertEquals(2, pageCount(out))
        assertEquals("Salom1", text(out, 1))
        // Yengil rasmga tegmaydi: hajm sezilarli kamaymaydi
        assertTrue(out.length() > src.length() / 2)
    }

    @Test
    fun pdfWithoutImagesResavesWithoutError() {
        val src = textPdf("e.pdf")
        for (level in CompressLevel.entries) {
            val res = compress(src, level)
            val out = res.files.single()
            assertEquals(1, pageCount(out))
            assertEquals("Faqatmatn", text(out, 1))
            assertTrue(out.length() <= src.length() || res.note!!.startsWith("Fayl allaqaçon ixçam"))
        }
    }

    @Test
    fun notSmallerGivesOriginalAndNote() {
        val src = textPdf("f.pdf")
        // ataylab kiçik fayl: qayta saqlaş asldan kiçik bölmaydi (yoki teng) — asl nusxa beriladi
        val res = compress(src, CompressLevel.Light)
        val out = res.files.single()
        if (res.note!!.startsWith("Fayl allaqaçon ixçam")) {
            assertEquals(src.length(), out.length())
            assertTrue(out.readBytes().contentEquals(src.readBytes()))
        } else {
            assertTrue(out.length() < src.length())
        }
    }

    @Test
    fun sizeNoteFormat() {
        assertEquals("1,0 MB → 512 KB (−50%)", CompressOp.sizeNote(1024L * 1024L, 512L * 1024L))
        assertEquals("100 B → 50 B (−50%)", CompressOp.sizeNote(100, 50))
        assertEquals("100 B → 110 B (+10%)", CompressOp.sizeNote(100, 110))
    }

    @Test
    fun needsExactlyOneFile() {
        val a = textPdf("g1.pdf")
        val b = textPdf("g2.pdf")
        for (list in listOf(emptyList<OpFile>(), listOf(OpFile(a, "a.pdf"), OpFile(b, "b.pdf")))) {
            try {
                CompressOp.run(list, CompressParams(), tmp.newFolder(), ctx(), sink)
                fail("OpFail.BadInput kutilgan edi")
            } catch (e: OpFail.BadInput) {
                // kutilgan
            }
        }
    }

    @Test
    fun brokenFileFails() {
        val bad = File(tmp.root, "bad.pdf").apply { writeText("bu PDF emas") }
        try {
            compress(bad, CompressLevel.Medium, "bad.pdf")
            fail("OpFail.Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertTrue(e.message!!.contains("bad.pdf"))
        }
    }

    @Test
    fun cancelledStops() {
        val src = textPdf("h.pdf")
        val cancelling = object : ProgressSink {
            override fun step(done: Int, total: Int) {}
            override val cancelled: Boolean get() = true
        }
        try {
            CompressOp.run(listOf(OpFile(src, "h.pdf")), CompressParams(CompressLevel.Medium), tmp.newFolder(), ctx(), cancelling)
            fail("OpFail.Cancelled kutilgan edi")
        } catch (e: OpFail.Cancelled) {
            // kutilgan
        }
    }
}
