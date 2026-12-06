package uz.pdfkorgich.ilova.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.googlecode.leptonica.android.AdaptiveMap
import com.googlecode.leptonica.android.Convert
import com.googlecode.leptonica.android.ReadFile
import com.googlecode.leptonica.android.WriteFile
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Sahifa tasvirini tozalaş usuli. */
enum class CleanMode(val label: String) {
    Off("öçiq"),
    Gray("kulrang"),
    Bw("qora-oq"),
}

/**
 * Surat (skan) sahifasini tozalaydi: soya va notekis yoritilişni tekislaydi (fon oqarib, matn qoraradi), keyin
 * kulrang yoki qora-oq qiladi. Leptonica (OCR bilan birga keladi) ishlatiladi. Xato bölsa, asl bitmap qaytariladi.
 */
object PageClean {

    /** Yangi bitmap qaytaradi; xato yoki [CleanMode.Off] bölsa, [bmp] özi (o'chirilmaydi). */
    fun process(bmp: Bitmap, mode: CleanMode): Bitmap {
        if (mode == CleanMode.Off) return bmp
        return try {
            run(bmp, mode)
        } catch (e: Throwable) {
            bmp
        }
    }

    private fun run(bmp: Bitmap, mode: CleanMode): Bitmap {
        val src = ReadFile.readBitmap(bmp) ?: return bmp
        val gray = Convert.convertTo8(src)
        if (gray !== src) src.recycle()
        // fon ~200 ga tekislanadi (soya yö'qoladi): qora-oq uçun asos. Tekislaş oynasi suratning o'lçamiga mos:
        // katta oyna (standart 16) soya çegarasida qora band va qalin harflar qoldiradi. ~uzun tomonning 0.9 %.
        val reduction = (max(bmp.width, bmp.height) / 330f).roundToInt().coerceIn(3, 12)
        val flat = try {
            val n = AdaptiveMap.backgroundNormMorph(gray, reduction, 3, 200)
            if (n !== gray) gray.recycle()
            n
        } catch (e: Throwable) {
            gray
        }
        val flatBmp = WriteFile.writeBitmap(flat)
        flat.recycle()
        if (flatBmp == null) return bmp

        // fon (200) oqqa, matn qoraroq. Qora-oq: kuçli kontrast, çegara ~150
        val (s, t) = if (mode == CleanMode.Bw) 4f to -472f else 1.35f to -15f
        val cm = ColorMatrix(
            floatArrayOf(
                s, 0f, 0f, 0f, t,
                0f, s, 0f, 0f, t,
                0f, 0f, s, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val out = Bitmap.createBitmap(flatBmp.width, flatBmp.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(flatBmp, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        flatBmp.recycle()
        return out
    }

    /**
     * [pages] dagi (sahifa raqami → tozalangan rasm fayli) bo'yiça sahifalarni almashtiradi: sahifa endi faqat shu rasm.
     * Sahifa o'lçami körinadigan ko'rinişdagidek saqlanadi (aylantirilgan sahifa to'g'ri turadi).
     */
    fun replacePages(src: File, dst: File, password: String?, pages: Map<Int, File>, mode: CleanMode) {
        val doc = if (password.isNullOrEmpty()) PDDocument.load(src) else PDDocument.load(src, password)
        doc.use { d ->
            for ((idx, f) in pages) {
                if (idx !in 0 until d.numberOfPages) continue
                val old = d.getPage(idx)
                val box = PdfEditor.boxOf(old)
                val w = Geometry.displayedWidth(box)
                val h = if (((box.rotation % 360) + 360) % 360 % 180 == 90) box.width else box.height
                val bmp = BitmapFactory.decodeFile(f.path) ?: continue
                try {
                    val page = PDPage(PDRectangle(w, h))
                    val img = if (mode == CleanMode.Bw) {
                        LosslessFactory.createFromImage(d, bmp)
                    } else {
                        JPEGFactory.createFromImage(d, bmp, 0.85f)
                    }
                    PDPageContentStream(d, page).use { it.drawImage(img, 0f, 0f, w, h) }
                    d.pages.insertBefore(page, old)
                    d.pages.remove(old)
                } finally {
                    bmp.recycle()
                }
            }
            d.save(dst)
        }
    }
}
