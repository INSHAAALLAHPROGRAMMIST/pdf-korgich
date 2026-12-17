package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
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
import uz.pdfkorgich.ilova.engine.ops.CropOp
import uz.pdfkorgich.ilova.engine.ops.CropParams
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CropOpTest {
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

    private fun pdf(name: String, vararg pages: PDPage): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            pages.forEach { d.addPage(it) }
            d.save(f)
        }
        return f
    }

    private fun page(media: PDRectangle, rotation: Int = 0, crop: PDRectangle? = null): PDPage {
        val p = PDPage(media)
        p.rotation = rotation
        if (crop != null) p.cropBox = crop
        return p
    }

    private fun crop(src: File, params: CropParams): File {
        val out = tmp.newFolder()
        val res = CropOp.run(listOf(OpFile(src, "kitob.pdf")), params, out, ctx(), sink)
        assertEquals(1, res.files.size)
        assertEquals("kitob-qirqilgan.pdf", res.files[0].name)
        return res.files[0]
    }

    private fun boxes(f: File): List<FloatArray> = PDDocument.load(f).use { d ->
        (0 until d.numberOfPages).map {
            val b = d.getPage(it).cropBox
            floatArrayOf(b.lowerLeftX, b.lowerLeftY, b.upperRightX, b.upperRightY)
        }
    }

    private fun assertBox(expected: FloatArray, actual: FloatArray) = assertArrayEquals(expected, actual, 0.05f)

    @Test
    fun plainPage() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        // x: 0.1*600=60 .. 0.6*600=360; y (pastdan): (1-0.75)*800=200 .. (1-0.25)*800=600
        val out = crop(src, CropParams(NRect(0.1f, 0.25f, 0.6f, 0.75f)))
        assertBox(floatArrayOf(60f, 200f, 360f, 600f), boxes(out)[0])
    }

    @Test
    fun rotatedNinetyPage() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f), rotation = 90))
        // 90°: köringan o'ng yo'nalish = asl yuqori (y), köringan past = asl o'ng (x)
        // y: 0.25*800=200 .. 0.75*800=600; x: 0.1*600=60 .. 0.5*600=300
        val out = crop(src, CropParams(NRect(0.25f, 0.1f, 0.75f, 0.5f)))
        assertBox(floatArrayOf(60f, 200f, 300f, 600f), boxes(out)[0])
    }

    @Test
    fun rotated270PageWithOffsetMediaBox() {
        val media = PDRectangle(10f, 20f, 600f, 800f)
        val src = pdf("a.pdf", page(media, rotation = 270))
        // 270°: köringan çap = asl o'ng, köringan yuqori = asl çap
        // x: 10 + (1-0.9)*600=70 .. 10 + (1-0.3)*600=430; y: 20 + (1-0.6)*800=340 .. 20 + (1-0.2)*800=660
        val out = crop(src, CropParams(NRect(0.2f, 0.3f, 0.6f, 0.9f)))
        assertBox(floatArrayOf(70f, 340f, 430f, 660f), boxes(out)[0])
    }

    @Test
    fun existingCropBoxIsTheReference() {
        val media = PDRectangle(600f, 800f)
        val src = pdf("a.pdf", page(media, crop = PDRectangle(50f, 100f, 500f, 600f))) // 50..550, 100..700
        // x: 50 + 0.2*500=150 .. 50 + 0.8*500=450; y: 100 + (1-1.0)*600=100 .. 100 + (1-0.5)*600=400
        val out = crop(src, CropParams(NRect(0.2f, 0.5f, 0.8f, 1.0f)))
        val b = boxes(out)[0]
        assertBox(floatArrayOf(150f, 100f, 450f, 400f), b)
        // cropBox ⊆ mediaBox
        assertTrue(b[0] >= 0f && b[1] >= 0f && b[2] <= 600f && b[3] <= 800f)
    }

    @Test
    fun wholeRectKeepsCropInsideMediaBox() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        val out = crop(src, CropParams(NRect(-0.2f, -0.1f, 1.3f, 1.2f)))
        assertBox(floatArrayOf(0f, 0f, 600f, 800f), boxes(out)[0])
    }

    @Test
    fun pageSubsetLeavesOthersAlone() {
        val src = pdf(
            "a.pdf",
            page(PDRectangle(600f, 800f)),
            page(PDRectangle(600f, 800f)),
            page(PDRectangle(400f, 400f)),
        )
        val out = crop(src, CropParams(NRect(0.5f, 0.5f, 1f, 1f), pages = listOf(2, 0, 2)))
        val b = boxes(out)
        assertBox(floatArrayOf(300f, 0f, 600f, 400f), b[0])
        assertBox(floatArrayOf(0f, 0f, 600f, 800f), b[1])
        assertBox(floatArrayOf(200f, 0f, 400f, 200f), b[2])
    }

    @Test
    fun nullPagesMeansAllPagesWithRelativeRect() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)), page(PDRectangle(400f, 400f)))
        val out = crop(src, CropParams(NRect(0f, 0f, 0.5f, 0.5f)))
        val b = boxes(out)
        assertBox(floatArrayOf(0f, 400f, 300f, 800f), b[0])
        assertBox(floatArrayOf(0f, 200f, 200f, 400f), b[1])
    }

    @Test
    fun sourceFileIsNotModified() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        val before = src.readBytes()
        crop(src, CropParams(NRect(0.1f, 0.1f, 0.9f, 0.9f)))
        assertTrue(before.contentEquals(src.readBytes()))
    }

    @Test
    fun tooSmallRectFails() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        try {
            crop(src, CropParams(NRect(0.1f, 0.1f, 0.11f, 0.9f))) // eni 6 pt
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertFalse(e.message.isNullOrBlank())
        }
    }

    @Test
    fun pageOutOfRangeAndEmptyListFail() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        for (bad in listOf(listOf(1), listOf(-1), emptyList())) {
            try {
                crop(src, CropParams(NRect(0.1f, 0.1f, 0.9f, 0.9f), pages = bad))
                fail("OpFail.BadInput kutilgan edi: $bad")
            } catch (e: OpFail.BadInput) {
                // kutilgan
            }
        }
    }

    @Test
    fun needsExactlyOneInput() {
        val src = pdf("a.pdf", page(PDRectangle(600f, 800f)))
        val f = OpFile(src, "kitob.pdf")
        try {
            CropOp.run(listOf(f, f), CropParams(NRect(0f, 0f, 1f, 1f)), tmp.newFolder(), ctx(), sink)
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
