package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uz.pdfkorgich.ilova.engine.ops.ScanDetect
import uz.pdfkorgich.ilova.engine.ops.ScanPoint

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScanDetectTest {

    private fun pt(x: Float, y: Float) = ScanPoint(x, y)

    /** [quad] (0..1, soat strelkasi bö'yiça) ichini [paper], qolganini [bg] ranglar bilan to'ldiradi. */
    private fun quadBitmap(w: Int, h: Int, quad: List<ScanPoint>, paper: Int, bg: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = quad.map { it.x * w to it.y * h }
        for (y in 0 until h) for (x in 0 until w) {
            val cx = x + 0.5f
            val cy = y + 0.5f
            var inside = true
            for (i in 0 until 4) {
                val (ax, ay) = px[i]
                val (bx, by) = px[(i + 1) % 4]
                val cr = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
                if (cr < 0f) inside = false
            }
            bmp.setPixel(x, y, if (inside) paper else bg)
        }
        return bmp
    }

    private val skew = listOf(pt(0.2f, 0.15f), pt(0.8f, 0.2f), pt(0.75f, 0.85f), pt(0.25f, 0.8f))

    private fun assertCorners(expected: List<ScanPoint>, got: List<ScanPoint>?, tol: Float = 0.04f) {
        assertNotNull("burçaklar topilmadi", got)
        assertEquals(4, got!!.size)
        for (i in 0 until 4) {
            assertEquals("$i-burçak x", expected[i].x, got[i].x, tol)
            assertEquals("$i-burçak y", expected[i].y, got[i].y, tol)
        }
    }

    @Test
    fun findsBrightPaperOnDarkBackground() {
        val bmp = quadBitmap(300, 400, skew, Color.rgb(240, 240, 235), Color.rgb(20, 20, 20))
        try {
            assertCorners(skew, ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun findsDarkPaperOnBrightBackground() {
        val bmp = quadBitmap(300, 400, skew, Color.rgb(40, 40, 60), Color.rgb(235, 235, 235))
        try {
            assertCorners(skew, ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun smallImageWithoutScalingAlsoWorks() {
        val bmp = quadBitmap(160, 120, skew, Color.WHITE, Color.BLACK)
        try {
            assertCorners(skew, ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun uniformImageGivesNull() {
        val bmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(200, 200, 200))
        try {
            assertNull(ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun smallSpotGivesNull() {
        val bmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.BLACK)
        for (y in 20 until 40) for (x in 20 until 40) bmp.setPixel(x, y, Color.WHITE)
        try {
            assertNull(ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun tooSmallPaperGivesNull() {
        val tiny = listOf(pt(0.45f, 0.45f), pt(0.6f, 0.45f), pt(0.6f, 0.6f), pt(0.45f, 0.6f))
        val bmp = quadBitmap(200, 200, tiny, Color.WHITE, Color.BLACK)
        try {
            assertNull(ScanDetect.detectCorners(bmp))
        } finally {
            bmp.recycle()
        }
    }
}
