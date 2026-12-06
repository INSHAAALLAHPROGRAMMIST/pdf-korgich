package uz.pdfkorgich.ilova.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File

/** JPG/PNG rasmni bir sahifali PDF'ga aylantiradi: şundan keyin OCR va boşqa hamma narsa PDF kabi işlaydi. */
object ImagePdf {

    /** Fayl boşidagi belgilar (magic bytes) bo'yiça: JPEG yoki PNG. */
    fun isImage(file: File): Boolean {
        val h = ByteArray(8)
        val n = file.inputStream().use { it.read(h) }
        if (n < 4) return false
        val jpeg = h[0] == 0xFF.toByte() && h[1] == 0xD8.toByte()
        val png = h[0] == 0x89.toByte() && h[1] == 'P'.code.toByte() && h[2] == 'N'.code.toByte() && h[3] == 'G'.code.toByte()
        return jpeg || png
    }

    /** Rasm 150 dpi deb olinadi: A4 hujjat surati ~1240x1754 px bölsa, sahifa ham A4 bölib çiqadi. */
    fun convert(src: File, dst: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        var sample = 1
        // ~30 mln pikseldan oşmasin (xotira)
        while ((bounds.outWidth.toLong() / sample) * (bounds.outHeight / sample) > 30_000_000L) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(src.path, opts) ?: error("Rasmni oqib bölmadi")

        val angle = exifAngle(src)
        var bmp = decoded
        if (angle != 0) {
            val m = Matrix().apply { postRotate(angle.toFloat()) }
            bmp = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
            if (bmp !== decoded) decoded.recycle()
        }
        if (bmp.hasAlpha()) {
            // shaffof PNG: oq fonga qo'yiladi (JPEG shaffoflikni bilmaydi)
            val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply {
                drawColor(Color.WHITE)
                drawBitmap(bmp, 0f, 0f, null)
            }
            bmp.recycle()
            bmp = flat
        }

        val scale = 72f / 150f * sample.coerceAtLeast(1) // sample kichraytirgan bölsa, sahifa o'lçami saqlansin
        val wPt = bmp.width * scale
        val hPt = bmp.height * scale
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle(wPt, hPt))
            doc.addPage(page)
            val img = JPEGFactory.createFromImage(doc, bmp, 0.92f)
            PDPageContentStream(doc, page).use { it.drawImage(img, 0f, 0f, wPt, hPt) }
            doc.save(dst)
        }
        bmp.recycle()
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
}
