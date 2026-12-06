package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.Highlight
import uz.pdfkorgich.ilova.engine.NPt
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PdfEditor
import uz.pdfkorgich.ilova.engine.Stroke
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfEditorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun blank(pages: Int, rotation: Int = 0): File {
        val f = tmp.newFile("src.pdf")
        PDDocument().use { d ->
            repeat(pages) {
                val p = PDPage(PDRectangle(600f, 800f))
                p.rotation = rotation
                d.addPage(p)
            }
            d.save(f)
        }
        return f
    }

    @Test
    fun highlightBecomesRealAnnotationWithAppearance() {
        val src = blank(1)
        val dst = tmp.newFile("dst.pdf")
        val h = Highlight(0, listOf(NRect(0.1f, 0.2f, 0.5f, 0.25f)), 0xFFFFEB3B.toInt())
        PdfEditor.applyEdits(src, dst, null, listOf(h), emptyList())

        PDDocument.load(dst).use { d ->
            val anns = d.getPage(0).annotations
            assertEquals(1, anns.size)
            assertEquals("Highlight", anns[0].subtype)
            // PDF koordinatasi: x 60..300, y yuqoridan 160..200 → pastdan 640..600
            // aniq joy quadPoints'da: yuqori-çap, yuqori-o'ng, past-çap, past-o'ng
            val q = (anns[0] as PDAnnotationTextMarkup).quadPoints
            assertEquals(8, q.size)
            val expected = floatArrayOf(60f, 640f, 300f, 640f, 60f, 600f, 300f, 600f)
            for (i in expected.indices) assertEquals("quad[$i] = ${q.toList()}", expected[i], q[i], 0.5f)
            // PdfBox körinişni tuzganda to'rtburçakni çiziq qalinligiça kengaytiradi: u belgini o'z içiga olişi kerak
            val r = anns[0].rectangle
            assertTrue("rect=$r", r.lowerLeftX <= 60f && r.upperRightX >= 300f)
            assertTrue("rect=$r", r.lowerLeftY <= 600f && r.upperRightY >= 640f)
            assertNotNull("körinişi (appearance) yöq", anns[0].appearance)
        }
    }

    @Test
    fun strokeIsAppendedToPageContent() {
        val src = blank(1)
        val dst = tmp.newFile("dst.pdf")
        val s = Stroke(0, listOf(NPt(0.1f, 0.1f), NPt(0.5f, 0.5f)), 0xFFD32F2F.toInt(), 0.004f)
        PdfEditor.applyEdits(src, dst, null, emptyList(), listOf(s))

        PDDocument.load(dst).use { d ->
            val text = d.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
            val lines = text.lines().map { it.trim() }
            assertTrue("çiziq buyrug'i yöq: $text", lines.any { it.endsWith(" l") })
            assertTrue("stroke buyrug'i yöq: $text", lines.contains("S"))
            // boşi (60, 720), oxiri (300, 400)
            assertTrue(text, lines.any { it.startsWith("60") && it.endsWith(" m") })
        }
    }

    @Test
    fun rotatedPageStrokeUsesUserSpace() {
        val src = blank(1, rotation = 90)
        val dst = tmp.newFile("dst.pdf")
        // köringan çap-yuqori nuqta, 90° da asl çap-past burçak: (0, 0)
        val s = Stroke(0, listOf(NPt(0f, 0f), NPt(1f, 0f)), 0xFF000000.toInt(), 0.004f)
        PdfEditor.applyEdits(src, dst, null, emptyList(), listOf(s))
        PDDocument.load(dst).use { d ->
            val text = d.getPage(0).contents.readBytes().toString(Charsets.ISO_8859_1)
            assertTrue(text, text.lines().any { it.trim() == "0 0 m" })
            assertTrue(text, text.lines().any { it.trim() == "0 800 l" })
        }
    }

    @Test
    fun rotatePageAddsNinety() {
        val src = blank(2)
        val dst = tmp.newFile("dst.pdf")
        PdfEditor.rotatePage(src, dst, null, 1, 90)
        PDDocument.load(dst).use { d ->
            assertEquals(0, d.getPage(0).rotation)
            assertEquals(90, d.getPage(1).rotation)
        }
    }

    @Test
    fun deletePageRemovesIt() {
        val src = blank(3)
        val dst = tmp.newFile("dst.pdf")
        PdfEditor.deletePage(src, dst, null, 1)
        PDDocument.load(dst).use { d -> assertEquals(2, d.numberOfPages) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun cannotDeleteTheOnlyPage() {
        val src = blank(1)
        PdfEditor.deletePage(src, tmp.newFile("dst.pdf"), null, 0)
    }
}
