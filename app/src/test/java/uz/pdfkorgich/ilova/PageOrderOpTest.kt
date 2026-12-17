package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertArrayEquals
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
import uz.pdfkorgich.ilova.engine.Highlight
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PdfEditor
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageItem
import uz.pdfkorgich.ilova.engine.ops.PageOrderOp
import uz.pdfkorgich.ilova.engine.ops.PageOrderParams
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PageOrderOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private object QuietSink : ProgressSink {
        override fun step(done: Int, total: Int) {}
        override val cancelled: Boolean get() = false
    }

    private val labels = listOf("ALFA", "BETA", "GAMMA")

    /** Har sahifada özgaça matn: [labels] tartibida. [rotations] — asl aylantirişlar. */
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

    private fun run(src: File, items: List<PageItem>, label: String = "kitob.pdf"): File {
        val out = tmp.newFolder()
        val work = tmp.newFolder()
        val res = PageOrderOp.run(
            listOf(OpFile(src, label)),
            PageOrderParams(items),
            out,
            OpContext(tmpDir = work, font = { ByteArrayInputStream(ByteArray(0)) }),
            QuietSink,
        )
        return res.files.single()
    }

    private fun texts(f: File): List<String> = PDDocument.load(f).use { d ->
        (1..d.numberOfPages).map { n ->
            val s = PDFTextStripper()
            s.startPage = n
            s.endPage = n
            s.getText(d).replace(Regex("\\s+"), "")  // aylantirilgan sahifada harflar qatorlarga bölinadi
        }
    }

    private fun rotations(f: File): List<Int> = PDDocument.load(f).use { d ->
        (0 until d.numberOfPages).map { d.getPage(it).rotation }
    }

    private fun expectBadInput(block: () -> Unit) {
        try {
            block()
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertTrue(e.message!!.isNotBlank())
        }
    }

    @Test
    fun reordersPages() {
        val out = run(sample(), listOf(PageItem(2), PageItem(0), PageItem(1)))
        assertEquals(listOf("GAMMA", "ALFA", "BETA"), texts(out))
    }

    @Test
    fun outputNameAndSourceUntouched() {
        val src = sample()
        val before = src.readBytes()
        val out = run(src, listOf(PageItem(1), PageItem(0), PageItem(2)), label = "kitob.pdf")
        assertEquals("kitob-tartib.pdf", out.name)
        assertTrue(out.absolutePath != src.absolutePath)
        assertArrayEquals(before, src.readBytes())
        assertEquals(labels, texts(src))
    }

    @Test
    fun rotationAddsToOriginalRotation() {
        // asl aylantirişlar: 90, 0, 270
        val src = sample(listOf(90, 0, 270))
        val out = run(src, listOf(PageItem(0, 90), PageItem(1, 270), PageItem(2, 180)))
        assertEquals(listOf("ALFA", "BETA", "GAMMA"), texts(out))
        // (90+90)=180, (0+270)=270, (270+180)=450 → 90
        assertEquals(listOf(180, 270, 90), rotations(out))
    }

    @Test
    fun unlistedPagesAreRemoved() {
        val out = run(sample(), listOf(PageItem(2), PageItem(0)))
        assertEquals(listOf("GAMMA", "ALFA"), texts(out))
    }

    @Test
    fun duplicateKeepsBothCopiesWithOwnRotation() {
        val src = sample(listOf(0, 90, 0))
        val out = run(src, listOf(PageItem(1, 0), PageItem(0, 0), PageItem(1, 90), PageItem(1, 180)))
        assertEquals(listOf("BETA", "ALFA", "BETA", "BETA"), texts(out))
        // BETA asli 90: 90, 180, 270 bölishi kerak; ALFA 0
        assertEquals(listOf(90, 0, 180, 270), rotations(out))
    }

    @Test
    fun annotationSurvivesReorder() {
        val plain = sample()
        val withMark = tmp.newFile()
        val h = Highlight(1, listOf(NRect(0.1f, 0.2f, 0.5f, 0.25f)), 0xFFFFEB3B.toInt())
        PdfEditor.applyEdits(plain, withMark, null, listOf(h), emptyList())

        val out = run(withMark, listOf(PageItem(1), PageItem(0), PageItem(2)))
        assertEquals(listOf("BETA", "ALFA", "GAMMA"), texts(out))
        PDDocument.load(out).use { d ->
            val first = d.getPage(0).annotations
            assertEquals(1, first.size)
            assertEquals("Highlight", first[0].subtype)
            assertEquals(0, d.getPage(1).annotations.size)
            assertEquals(0, d.getPage(2).annotations.size)
        }
    }

    @Test
    fun inheritedMediaBoxIsKept() {
        val src = tmp.newFile()
        PDDocument().use { d ->
            labels.forEach { _ -> d.addPage(PDPage(PDRectangle(300f, 400f))) }
            // MediaBox faqat ildiz tugunda (meros): sahifalarda yöq
            d.documentCatalog.pages.cosObject.setItem(COSName.MEDIA_BOX, PDRectangle(300f, 400f))
            for (i in 0 until d.numberOfPages) d.getPage(i).cosObject.removeItem(COSName.MEDIA_BOX)
            d.save(src)
        }
        val out = run(src, listOf(PageItem(2), PageItem(0), PageItem(0)))
        PDDocument.load(out).use { d ->
            assertEquals(3, d.numberOfPages)
            for (i in 0 until 3) {
                assertEquals(300f, d.getPage(i).mediaBox.width, 0.01f)
                assertEquals(400f, d.getPage(i).mediaBox.height, 0.01f)
            }
        }
    }

    @Test
    fun emptyResultIsRejected() {
        expectBadInput { run(sample(), emptyList()) }
    }

    @Test
    fun outOfRangeSourceIsRejected() {
        expectBadInput { run(sample(), listOf(PageItem(0), PageItem(3))) }
        expectBadInput { run(sample(), listOf(PageItem(-1))) }
    }

    @Test
    fun oddRotationIsRejected() {
        expectBadInput { run(sample(), listOf(PageItem(0, 45))) }
    }

    @Test
    fun needsExactlyOneInput() {
        val a = sample()
        val b = sample()
        try {
            PageOrderOp.run(
                listOf(OpFile(a, "a.pdf"), OpFile(b, "b.pdf")),
                PageOrderParams(listOf(PageItem(0))),
                tmp.newFolder(),
                OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) }),
                QuietSink,
            )
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
