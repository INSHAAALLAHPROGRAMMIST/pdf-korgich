package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.PdfImages
import java.io.ByteArrayInputStream
import java.io.File

/**
 * 600x800 sahifada rasm qo'yilgan joy qö'lda hisoblangan: x 100..300, y (pastdan) 200..300.
 * Köringan sahifada: u = 100/600..300/600, v = 1 - 300/800 .. 1 - 200/800.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfImagesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun pdfWithImages(rotation: Int, vararg rects: FloatArray): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            val page = PDPage(PDRectangle(600f, 800f))
            page.rotation = rotation
            d.addPage(page)
            val raw = ByteArray(2 * 2 * 3) { (it * 20).toByte() }
            val img = PDImageXObject(d, ByteArrayInputStream(raw), null, 2, 2, 8, PDDeviceRGB.INSTANCE)
            PDPageContentStream(d, page).use { cs ->
                for (r in rects) cs.drawImage(img, r[0], r[1], r[2], r[3])
            }
            d.save(f)
        }
        return f
    }

    @Test
    fun findsImagePositionOnUprightPage() {
        val f = pdfWithImages(0, floatArrayOf(100f, 200f, 200f, 100f))
        PdfImages(f, null).use { finder ->
            val hits = finder.find(0)
            assertEquals(1, hits.size)
            val r = hits[0].rect
            assertEquals(100f / 600f, r.l, 0.002f)
            assertEquals(300f / 600f, r.r, 0.002f)
            assertEquals(1f - 300f / 800f, r.t, 0.002f)
            assertEquals(1f - 200f / 800f, r.b, 0.002f)
            assertEquals(2, hits[0].pxWidth)
            assertEquals(2, hits[0].pxHeight)
        }
    }

    @Test
    fun findsImagePositionOnRotatedPage() {
        // /Rotate 90: u = y/H, v = x/W
        val f = pdfWithImages(90, floatArrayOf(100f, 200f, 200f, 100f))
        PdfImages(f, null).use { finder ->
            val r = finder.find(0).single().rect
            assertEquals(200f / 800f, r.l, 0.002f)
            assertEquals(300f / 800f, r.r, 0.002f)
            assertEquals(100f / 600f, r.t, 0.002f)
            assertEquals(300f / 600f, r.b, 0.002f)
        }
    }

    @Test
    fun ignoresTinyImagesAndKeepsDrawOrder() {
        val f = pdfWithImages(
            0,
            floatArrayOf(10f, 10f, 3f, 3f), // 0.5% — nişon, tashlanadi
            floatArrayOf(0f, 0f, 600f, 400f),
            floatArrayOf(300f, 100f, 100f, 100f),
        )
        PdfImages(f, null).use { finder ->
            val hits = finder.find(0)
            assertEquals(2, hits.size)
            // oxirgi çizilgani oxirida: bosilgan joyda eng yuqoridagi tanlanadi
            assertTrue(hits[1].rect.width < hits[0].rect.width)
        }
    }

    @Test
    fun pageWithoutImagesGivesEmptyList() {
        val f = tmp.newFile()
        PDDocument().use { d ->
            d.addPage(PDPage(PDRectangle(600f, 800f)))
            d.save(f)
        }
        PdfImages(f, null).use { assertTrue(it.find(0).isEmpty()) }
    }
}
