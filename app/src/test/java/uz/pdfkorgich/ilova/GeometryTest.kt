package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.pdfkorgich.ilova.engine.Geometry
import uz.pdfkorgich.ilova.engine.PageBox

/**
 * Javoblar qöl bilan, qog'oz varaqni burib çiqarilgan (kodni nusxalamay):
 * 600x800 varaq, PDF'da koordinata boşi — çap-past burçak, y yuqoriga.
 */
class GeometryTest {
    private fun box(rot: Int, left: Float = 0f, bottom: Float = 0f) = PageBox(left, bottom, 600f, 800f, rot)

    private fun check(rot: Int, u: Float, v: Float, x: Float, y: Float) {
        val p = Geometry.toUser(box(rot), u, v)
        assertEquals("x (rot=$rot u=$u v=$v)", x, p.x, 0.01f)
        assertEquals("y (rot=$rot u=$u v=$v)", y, p.y, 0.01f)
    }

    @Test
    fun rotation0() {
        check(0, 0f, 0f, 0f, 800f) // köringan çap-yuqori = PDF'ning çap-yuqorisi
        check(0, 1f, 1f, 600f, 0f)
        check(0, 0.5f, 0.25f, 300f, 600f)
    }

    @Test
    fun rotation90() {
        // soat strelkasi bölib 90°: asl çap-yuqori burçak o'ng-yuqoriga ötadi
        check(90, 1f, 0f, 0f, 800f)
        check(90, 0f, 0f, 0f, 0f) // köringan çap-yuqori = asl çap-past
        check(90, 0f, 1f, 600f, 0f)
        check(90, 1f, 1f, 600f, 800f)
    }

    @Test
    fun rotation180() {
        check(180, 0f, 0f, 600f, 0f)
        check(180, 1f, 1f, 0f, 800f)
    }

    @Test
    fun rotation270() {
        // asl o'ng-yuqori burçak köringan çap-yuqoriga ötadi
        check(270, 0f, 0f, 600f, 800f)
        check(270, 1f, 0f, 600f, 0f)
        check(270, 0f, 1f, 0f, 800f)
    }

    @Test
    fun negativeAndLargeRotationAreNormalised() {
        check(-90, 1f, 0f, 600f, 0f) // -90° == 270°
        check(450, 1f, 0f, 0f, 800f) // 450° == 90°
    }

    @Test
    fun cropBoxOffsetIsAdded() {
        val p = Geometry.toUser(box(0, left = 10f, bottom = 20f), 0f, 1f)
        assertEquals(10f, p.x, 0.01f)
        assertEquals(20f, p.y, 0.01f)
    }

    @Test
    fun fromUserKnownPoints() {
        // PDF'ning çap-past burçagi (0,0): rot0 da köringan çap-past (u=0, v=1)
        val p0 = Geometry.fromUser(box(0), 0f, 0f)
        assertEquals(0f, p0.x, 0.001f)
        assertEquals(1f, p0.y, 0.001f)
        // rot90: asl çap-past burçak köringan çap-yuqoriga ötadi
        val p90 = Geometry.fromUser(box(90), 0f, 0f)
        assertEquals(0f, p90.x, 0.001f)
        assertEquals(0f, p90.y, 0.001f)
        // rot180: asl çap-past burçak köringan o'ng-yuqoriga
        val p180 = Geometry.fromUser(box(180), 0f, 0f)
        assertEquals(1f, p180.x, 0.001f)
        assertEquals(0f, p180.y, 0.001f)
        // rot270: asl çap-past burçak köringan o'ng-pastga
        val p270 = Geometry.fromUser(box(270), 0f, 0f)
        assertEquals(1f, p270.x, 0.001f)
        assertEquals(1f, p270.y, 0.001f)
    }

    @Test
    fun fromUserInvertsToUser() {
        for (rot in listOf(0, 90, 180, 270)) {
            val b = box(rot, left = 12f, bottom = 7f)
            for ((u, v) in listOf(0.1f to 0.9f, 0.5f to 0.5f, 0.77f to 0.03f)) {
                val user = Geometry.toUser(b, u, v)
                val back = Geometry.fromUser(b, user.x, user.y)
                assertEquals("u rot=$rot", u, back.x, 0.0001f)
                assertEquals("v rot=$rot", v, back.y, 0.0001f)
            }
        }
    }

    @Test
    fun displayedWidthSwapsFor90And270() {
        assertEquals(600f, Geometry.displayedWidth(box(0)), 0f)
        assertEquals(800f, Geometry.displayedWidth(box(90)), 0f)
        assertEquals(600f, Geometry.displayedWidth(box(180)), 0f)
        assertEquals(800f, Geometry.displayedWidth(box(270)), 0f)
    }
}
