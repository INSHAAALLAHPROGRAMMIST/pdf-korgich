package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.util.Matrix
import uz.pdfkorgich.ilova.engine.Geometry
import uz.pdfkorgich.ilova.engine.PageBox
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Sahifadagi 9 joy: tepa/o'rta/past × çap/markaz/öng (3×3 to'r). [row] 0 — tepa, [col] 0 — çap. */
enum class MarkSpot(val row: Int, val col: Int, val title: String) {
    TopLeft(0, 0, "Yuqori çap"),
    TopCenter(0, 1, "Yuqori markaz"),
    TopRight(0, 2, "Yuqori öng"),
    MiddleLeft(1, 0, "Örta çap"),
    MiddleCenter(1, 1, "Örta markaz"),
    MiddleRight(1, 2, "Örta öng"),
    BottomLeft(2, 0, "Past çap"),
    BottomCenter(2, 1, "Past markaz"),
    BottomRight(2, 2, "Past öng"),
}

/** Belgi (raqam, suv belgisi) rangi: RGB 0..255. */
enum class MarkColor(val r: Int, val g: Int, val b: Int, val title: String) {
    Black(0, 0, 0, "Qora"),
    Gray(110, 110, 110, "Kulrang"),
    Red(200, 40, 40, "Qizil"),
    Blue(30, 80, 200, "Kök"),
}

/** [PageNumbersOp] va [WatermarkOp] uçun umumiy yordamçilar: köringan sahifa o'lçami, matn matritsasi, matn tozalaş. */
internal object MarkSupport {

    /** Bosh harf balandligi (şrift o'lçamiga nisbatan): Noto Sans uçun ~0.714. */
    const val CAP = 0.72f

    /** Köringan (aylantirilgan) sahifa eni va boyi, PDF birligida. */
    fun displayed(box: PageBox): Pair<Float, Float> {
        val turned = ((box.rotation % 360) + 360) % 360 % 180 == 90
        return if (turned) Pair(box.height, box.width) else Pair(box.width, box.height)
    }

    /**
     * Matn matritsasi: asos çizig'ining boşi köringan sahifada çapdan [xDisp], tepadan [yDisp] (PDF birligida)
     * nuqtada; matn köringan sahifada [angleDeg] gradusga (soat strelkasiga qarşi) burilgan.
     * /Rotate va cropBox hisobga olinadi ([Geometry.toUser]).
     */
    fun matrixAt(box: PageBox, xDisp: Float, yDisp: Float, angleDeg: Float): Matrix {
        val (dw, dh) = displayed(box)
        val u = xDisp / dw
        val v = yDisp / dh
        val o = Geometry.toUser(box, u, v)
        val r1 = Geometry.toUser(box, u + 0.01f, v)
        val p1 = Geometry.toUser(box, u, v - 0.01f)
        val (rx, ry) = unit(r1.x - o.x, r1.y - o.y)
        val (px, py) = unit(p1.x - o.x, p1.y - o.y)
        val th = Math.toRadians(angleDeg.toDouble())
        val c = cos(th).toFloat()
        val s = sin(th).toFloat()
        // matn o'qi: köringan "öng" va "yuqori" yönalişlarning aralaşmasi
        val ax = c * rx + s * px
        val ay = c * ry + s * py
        val bx = -s * rx + c * px
        val by = -s * ry + c * py
        return Matrix(ax, ay, bx, by, o.x, o.y)
    }

    private fun unit(x: Float, y: Float): Pair<Float, Float> {
        val len = sqrt(x * x + y * y)
        return if (len < 1e-6f) Pair(1f, 0f) else Pair(x / len, y / len)
    }

    /** [size] pt da [text] ning eni (PDF birligida). */
    fun width(font: PDFont, text: String, size: Float): Float = font.getStringWidth(text) / 1000f * size

    private val APOSTROPHES = intArrayOf(0x2BB, 0x2BC, 0x2B9, 0x2018, 0x2019, 0x201B, 0xB4, 0x60, 0x2C8)

    /**
     * Matnni bir qatorga keltiradi: bo'şliq va qator uzilişlari bitta probel bölib qoladi, şriftda yöq belgi «?» ga,
     * apostrofga o'xşaşlari «'» ga almaşadi (aks holda PdfBox istisno beradi).
     */
    fun clean(font: PDFont, raw: String): String {
        val sb = StringBuilder()
        var pendingSpace = false
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            i += Character.charCount(cp)
            if (Character.isWhitespace(cp) || Character.isISOControl(cp)) {
                pendingSpace = sb.isNotEmpty()
                continue
            }
            if (pendingSpace) {
                sb.append(' ')
                pendingSpace = false
            }
            val s = String(Character.toChars(cp))
            sb.append(
                when {
                    canEncode(font, s) -> s
                    cp in APOSTROPHES && canEncode(font, "'") -> "'"
                    else -> "?"
                },
            )
        }
        return sb.toString()
    }

    private fun canEncode(font: PDFont, s: String): Boolean =
        try {
            font.encode(s)
            true
        } catch (e: Exception) {
            false
        }

    /** Bo'ş qoldirilsa hamma sahifa; aks holda tartiblangan, takrorsiz sahifalar (0 dan). Xato — [OpFail.BadInput]. */
    fun selectPages(text: String, total: Int): List<Int> {
        if (text.isBlank()) return (0 until total).toList()
        return when (val r = PageRanges.parse(text, total)) {
            is PageRanges.Result.Ok -> r.pages.distinct().sorted()
            is PageRanges.Result.Error -> throw OpFail.BadInput(r.message)
        }
    }
}
