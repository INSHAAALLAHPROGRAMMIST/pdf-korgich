package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import uz.pdfkorgich.ilova.engine.ImagePdf
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Rasm üstidagi nuqta: [x], [y] — rasmning eni va bo'yiga nisbatan (0..1), yuqori-çapdan boşlab. */
data class ScanPoint(val x: Float, val y: Float)

/** Tuzatilgan sahifaning rangi. */
enum class ScanMode(val title: String) {
    Color("Rangli"),
    Gray("Kulrang"),
    BlackWhite("Oq-qora"),
}

/**
 * Bitta sahifa: [imageIndex] — kiriş rasmlar röyxatidagi o'rni (0 dan), [corners] — 4 ta burçak (0..1 nisbiy).
 * Tartibi hal qilmaydi: asbob burçaklarni özi (yuqori-çap, yuqori-öng, pastki-öng, pastki-çap) tartibiga keltiradi.
 */
data class ScanPage(val imageIndex: Int, val corners: List<ScanPoint>)

data class ScanParams(val pages: List<ScanPage>, val mode: ScanMode)

/**
 * Skaner: har rasm uçun qö'lda belgilangan 4 burçak bö'yiça perspektiv tuzatiladi (`Matrix.setPolyToPoly`), tanlangan
 * rejim (rangli, kulrang, oq-qora) qö'llanadi va hamma sahifa bitta «skaner.pdf» ga yoziladi (JPEG, sifat 85).
 *
 * Sahifa ölçami: tuzatilgan rasm nisbati saqlanadi, uzun tomoni A4 ning uzun tomoniga (842 pt) tenglanadi.
 * Rasmning EXIF burilişi hisobga olinadi. Kirişda PDF bölsa — [OpFail.BadInput]. Bir vaqtda bitta sahifa bitmapi
 * (va uning manba rasmi) xotirada turadi.
 */
object ScanOp : PdfOp<ScanParams> {

    /** Tuzatilgan rasmning eng uzun tomoni (piksel): A4 ~300 dpi. */
    const val MAX_SIDE = 2480

    /** Tuzatilgan rasmning eng ko'pi bilan pikseli. */
    const val MAX_PIXELS = 6_000_000

    /** Manba rasm şunçadan kattaroq bölsa, o'qilganda kiçraytiriladi (xotira). */
    const val SOURCE_MAX_PIXELS = 16_000_000L

    /** Sahifaning uzun tomoni (pt): A4 ning 842 pt i. */
    const val PAGE_LONG_PT = 842f

    private const val JPEG_QUALITY = 0.85f

    /** Burçaklar boşlang'iç holati: rasmning 90% i. */
    val DEFAULT_CORNERS: List<ScanPoint> = listOf(
        ScanPoint(0.05f, 0.05f),
        ScanPoint(0.95f, 0.05f),
        ScanPoint(0.95f, 0.95f),
        ScanPoint(0.05f, 0.95f),
    )

    /** Butun rasm. */
    val FULL_CORNERS: List<ScanPoint> = listOf(
        ScanPoint(0f, 0f),
        ScanPoint(1f, 0f),
        ScanPoint(1f, 1f),
        ScanPoint(0f, 1f),
    )

    override fun run(
        inputs: List<OpFile>,
        params: ScanParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (params.pages.isEmpty()) throw OpFail.BadInput("Skaner uçun rasm tanlang")
        if (inputs.isEmpty()) throw OpFail.BadInput("Skaner uçun rasm tanlang")
        for (f in inputs) {
            val image = try {
                ImagePdf.isImage(f.file)
            } catch (e: Exception) {
                throw OpFail.Broken(f.label)
            }
            if (!image) throw OpFail.BadInput("«${f.label}» rasm emas. Skaner faqat JPG va PNG rasm bilan işlaydi")
        }
        for (p in params.pages) {
            if (p.imageIndex !in inputs.indices) throw OpFail.BadInput("Rasm tartibi töğri emas")
            if (p.corners.size != 4) throw OpFail.BadInput("Har rasmda 4 ta burçak bölişi kerak")
            if (!isValidQuad(orderCorners(p.corners))) {
                throw OpFail.BadInput("«${inputs[p.imageIndex].label}»: burçaklar töğri to'rtburçak hosil qilmaydi")
            }
        }
        outDir.mkdirs()

        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName("skaner", "", "pdf"))
        val total = params.pages.size
        progress.step(0, total)
        PDDocument().use { doc ->
            params.pages.forEachIndexed { i, page ->
                progress.check()
                val input = inputs[page.imageIndex]
                val src = decode(input.file, SOURCE_MAX_PIXELS) ?: throw OpFail.Broken(input.label)
                try {
                    val out = try {
                        correct(src, page.corners, params.mode)
                    } finally {
                        src.recycle()
                    }
                    try {
                        val (wPt, hPt) = pageSizePt(out.width, out.height)
                        val pdPage = PDPage(PDRectangle(wPt, hPt))
                        doc.addPage(pdPage)
                        val img = JPEGFactory.createFromImage(doc, out, JPEG_QUALITY)
                        PDPageContentStream(doc, pdPage).use { it.drawImage(img, 0f, 0f, wPt, hPt) }
                    } finally {
                        out.recycle()
                    }
                } catch (e: OutOfMemoryError) {
                    throw OpFail.TooBig("Rasm xotiraga sig'madi: «${input.label}»")
                }
                progress.step(i + 1, total)
            }
            progress.check()
            OpFiles.save(doc, dst)
        }
        return OpOutput(listOf(dst), "$total sahifa, ${params.mode.title.lowercase()}")
    }

    // ------------------------------------------------------------------ rasm bilan işlaş

    /**
     * [file] rasmini EXIF burilişi bilan o'qiydi; pikseli [maxPixels] dan oşsa, 2 ning darajasida kiçraytiriladi.
     * Oçilmasa yoki xotira yetmasa `null`. Natijani çaqiruvçi `recycle()` qiladi.
     */
    fun decode(file: File, maxPixels: Long): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight.toLong() / sample) > maxPixels) sample *= 2
        val decoded = try {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: OutOfMemoryError) {
            null
        } ?: return null
        val angle = exifAngle(file)
        if (angle == 0) return decoded
        val m = Matrix().apply { postRotate(angle.toFloat()) }
        val rotated = try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        } catch (e: OutOfMemoryError) {
            decoded.recycle()
            return null
        }
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun exifAngle(f: File): Int = try {
        when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: Exception) {
        0
    }

    /**
     * [src] ning [corners] (0..1) bilan çegaralangan to'rtburçagini to'g'ri to'rtburçakka aylantiradi va [mode] ni
     * qö'llaydi. [src] ga tegilmaydi; natijani çaqiruvçi `recycle()` qiladi.
     */
    internal fun correct(src: Bitmap, corners: List<ScanPoint>, mode: ScanMode): Bitmap {
        if (corners.size != 4) throw OpFail.BadInput("Har rasmda 4 ta burçak bölişi kerak")
        val ordered = orderCorners(corners.map { clamp01(it) })
        if (!isValidQuad(ordered)) throw OpFail.BadInput("Burçaklar töğri to'rtburçak hosil qilmaydi")
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val px = ordered.map { ScanPoint(it.x * sw, it.y * sh) }
        val (ow, oh) = outputSize(px)

        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val from = floatArrayOf(px[0].x, px[0].y, px[1].x, px[1].y, px[2].x, px[2].y, px[3].x, px[3].y)
        val to = floatArrayOf(0f, 0f, ow.toFloat(), 0f, ow.toFloat(), oh.toFloat(), 0f, oh.toFloat())
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(from, 0, to, 0, 4)) {
            out.recycle()
            throw OpFail.BadInput("Burçaklar töğri to'rtburçak hosil qilmaydi")
        }
        val paint = Paint().apply {
            isFilterBitmap = true
            if (mode == ScanMode.Gray || mode == ScanMode.BlackWhite) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
        }
        canvas.drawBitmap(src, matrix, paint)
        if (mode == ScanMode.BlackWhite) binarize(out)
        return out
    }

    /** Bitmapni Otsu çegarasi bilan qora-oqqa aylantiradi (qator-qator, qö'shimça xotirasiz). */
    internal fun binarize(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        val row = IntArray(w)
        val hist = IntArray(256)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (p in row) hist[luma(p)]++
        }
        val t = otsu(hist)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) row[x] = if (luma(row[x]) <= t) Color.BLACK else Color.WHITE
            bmp.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    private fun luma(p: Int): Int {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }

    // ------------------------------------------------------------------ sof geometriya

    internal fun clamp01(p: ScanPoint): ScanPoint = ScanPoint(p.x.coerceIn(0f, 1f), p.y.coerceIn(0f, 1f))

    /**
     * Burçaklarni (yuqori-çap, yuqori-öng, pastki-öng, pastki-çap) tartibiga keltiradi: markaz atrofida burçak bö'yiça
     * soat strelkasi tartibida (ekranda), boşi — x+y eng kiçik nuqta. Foydalanuvçi tutqiçlarni almaştirib qöysa ham
     * tartib töğrilanadi.
     */
    internal fun orderCorners(c: List<ScanPoint>): List<ScanPoint> {
        if (c.size != 4) return c
        val cx = c.sumOf { it.x.toDouble() } / 4.0
        val cy = c.sumOf { it.y.toDouble() } / 4.0
        // y pastga qarab ösadi: o'sib boruvçi burçak = ekranda soat strelkasi bö'yiça
        val byAngle = c.sortedBy { atan2(it.y - cy, it.x - cx) }
        val start = byAngle.indices.minByOrNull { byAngle[it].x + byAngle[it].y } ?: 0
        return List(4) { byAngle[(start + it) % 4] }
    }

    /** Cross product (b-a) x (c-b). */
    private fun cross(a: ScanPoint, b: ScanPoint, c: ScanPoint): Float =
        (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)

    /** Yuzi (shoelace, nisbiy birlikda). */
    internal fun area(c: List<ScanPoint>): Float {
        var s = 0f
        for (i in c.indices) {
            val a = c[i]
            val b = c[(i + 1) % c.size]
            s += a.x * b.y - b.x * a.y
        }
        return abs(s) / 2f
    }

    /**
     * To'rtburçak töğrimi: 4 ta nuqta, qavariq (kesişmagan, çiziq bölmagan) va yuzi rasmning ~1% idan kam emas.
     * Nuqtalar tartib bilan (aylana bö'yiça) berilishi kerak.
     */
    internal fun isValidQuad(c: List<ScanPoint>): Boolean {
        if (c.size != 4) return false
        var pos = 0
        var neg = 0
        for (i in 0 until 4) {
            val k = cross(c[i], c[(i + 1) % 4], c[(i + 2) % 4])
            if (k > 1e-6f) pos++ else if (k < -1e-6f) neg++ else return false
        }
        if (pos != 4 && neg != 4) return false
        return area(c) >= 0.01f
    }

    /**
     * Tuzatilgan rasm ölçami: eni — yuqori va pastki tomon o'rtachasi, bö'yi — çap va öng tomon o'rtachasi.
     * [px] — piksel koordinatalarida (yuqori-çap, yuqori-öng, pastki-öng, pastki-çap). Uzun tomoni [maxSide] dan va
     * yuzi [maxPixels] dan oşmaydi (kiçraytiriladi, kattalaştirilmaydi).
     */
    internal fun outputSize(px: List<ScanPoint>, maxSide: Int = MAX_SIDE, maxPixels: Int = MAX_PIXELS): Pair<Int, Int> {
        fun d(a: ScanPoint, b: ScanPoint): Float = hypot(a.x - b.x, a.y - b.y)
        val w = (d(px[0], px[1]) + d(px[3], px[2])) / 2f
        val h = (d(px[0], px[3]) + d(px[1], px[2])) / 2f
        if (w < 1f || h < 1f) throw OpFail.BadInput("Burçaklar juda yaqin")
        var scale = 1f
        scale = minOf(scale, maxSide / max(w, h))
        scale = minOf(scale, sqrt(maxPixels.toFloat() / (w * h)))
        val ow = (w * scale).roundToInt().coerceIn(1, maxSide)
        val oh = (h * scale).roundToInt().coerceIn(1, maxSide)
        return ow to oh
    }

    /** Sahifa ölçami (pt): nisbat saqlanadi, uzun tomoni [PAGE_LONG_PT]. */
    internal fun pageSizePt(wPx: Int, hPx: Int): Pair<Float, Float> {
        val long = max(wPx, hPx).coerceAtLeast(1).toFloat()
        val k = PAGE_LONG_PT / long
        return (wPx * k).coerceAtLeast(1f) to (hPx * k).coerceAtLeast(1f)
    }

    /** Otsu çegarasi: [hist] (256 ta quti) dan sinflararo farqni eng ko'paytiradigan yorqinlik. */
    internal fun otsu(hist: IntArray): Int {
        val total = hist.sumOf { it.toLong() }
        if (total == 0L) return 128
        var sumAll = 0L
        for (i in hist.indices) sumAll += i.toLong() * hist[i]
        var wB = 0L
        var sumB = 0L
        var best = -1.0
        var thr = 128
        for (i in hist.indices) {
            wB += hist[i]
            if (wB == 0L) continue
            val wF = total - wB
            if (wF == 0L) break
            sumB += i.toLong() * hist[i]
            val mB = sumB.toDouble() / wB
            val mF = (sumAll - sumB).toDouble() / wF
            val v = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (v > best) {
                best = v
                thr = i
            }
        }
        return thr
    }
}
