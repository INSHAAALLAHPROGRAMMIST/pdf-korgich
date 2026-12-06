package uz.pdfkorgich.ilova.engine

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.leptonica.android.AdaptiveMap
import com.googlecode.leptonica.android.Binarize
import com.googlecode.leptonica.android.Convert
import com.googlecode.leptonica.android.Pix
import com.googlecode.leptonica.android.ReadFile
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * Tesseract (offlayn OCR). Til modellari ilova resurslarida (assets/tessdata), birinçi marta ishlatilganda
 * ilovaning ichki papkasiga ko'çiriladi. Hamma chaqiruvlar bitta fon oqimidan qilinadi.
 */
class OcrEngine(private val context: Context) {

    data class Lang(val code: String, val label: String)

    private val known = listOf(
        Lang("uzb", "O'zbek (lotin)"),
        Lang("uzb_cyrl", "Ўзбек (кирилл)"),
        Lang("rus", "Rus"),
        Lang("eng", "Ingliz"),
    )

    /** Yiğmada modeli bor tillar. */
    fun available(): List<Lang> {
        val have = runCatching { context.assets.list("tessdata")?.toSet() }.getOrNull().orEmpty()
        return known.filter { "${it.code}.traineddata" in have }
    }

    private fun prepareData(codes: List<String>): File {
        val root = File(context.filesDir, "tesseract")
        val dir = File(root, "tessdata").apply { mkdirs() }
        for (code in codes) {
            val f = File(dir, "$code.traineddata")
            if (f.length() == 0L) {
                val tmp = File(dir, "$code.part")
                context.assets.open("tessdata/$code.traineddata").use { i -> tmp.outputStream().use { i.copyTo(it, 64 * 1024) } }
                if (!tmp.renameTo(f)) error("Til modelini ko'çirib bölmadi")
            }
        }
        return root
    }

    fun open(codes: List<String>): Session = Session(prepareData(codes), codes)

    class Session(root: File, codes: List<String>) : AutoCloseable {
        private val api = TessBaseAPI()

        init {
            if (!api.init(root.path, codes.joinToString("+"))) {
                api.recycle()
                error("OCR ni ishga tuşirib bölmadi")
            }
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        }

        /** Oxirgi tanişda ishonçsizligi uçun tashlangan so'zlar soni (diagnostika). */
        var dropped = 0
            private set

        /**
         * [bmp] dagi so'zlar: quti köringan sahifaga nisbatan 0..1 da. Ishonçi past so'zlar tashlanadi.
         * [strong] — kuçli soya rejimi: soyadan keyin mahalliy kontrast tekislanadi va moslaşuvçan qora-oq qilinadi.
         */
        fun recognize(bmp: Bitmap, strong: Boolean = false): List<OcrWord> {
            // Soya va notekis yoritilişni tekislaş: Tesseract butun suratga bitta yorug'lik çegarasi qö'yadi,
            // şuning uçun soya tuşgan joydagi harflar yö'qolardi. Tekislaş bölmasa, surat özgarmay beriladi.
            val flat = flatten(bmp, strong)
            try {
                if (flat != null) api.setImage(flat) else api.setImage(bmp)
                return readWords(bmp)
            } finally {
                flat?.recycle()
            }
        }

        private fun flatten(bmp: Bitmap, strong: Boolean): Pix? = try {
            val src = ReadFile.readBitmap(bmp)
            if (src == null) {
                null
            } else {
                val gray = Convert.convertTo8(src)
                if (gray !== src) src.recycle()
                val norm = AdaptiveMap.backgroundNormMorph(gray)
                val flat = if (norm == null) {
                    gray
                } else {
                    if (norm !== gray) gray.recycle()
                    norm
                }
                if (strong) strongen(flat) else flat
            }
        } catch (e: Throwable) {
            null
        }

        /** Soya ichidagi qora matn uçun: mahalliy kontrast tekislaş, keyin moslaşuvçan qora-oq. Xato bölsa, tekislangan rasm qoladi. */
        private fun strongen(flat: Pix): Pix = try {
            val contrast = AdaptiveMap.pixContrastNorm(flat)
            if (contrast == null) {
                flat
            } else {
                flat.recycle()
                val bin = Binarize.otsuAdaptiveThreshold(contrast)
                if (bin == null) {
                    contrast
                } else {
                    contrast.recycle()
                    bin
                }
            }
        } catch (e: Throwable) {
            flat
        }

        private fun readWords(bmp: Bitmap): List<OcrWord> {
            dropped = 0
            api.getUTF8Text() // tanişni şu boşlaydi
            val iter = api.getResultIterator() ?: return emptyList()
            val bw = bmp.width.toFloat().coerceAtLeast(1f)
            val bh = bmp.height.toFloat().coerceAtLeast(1f)
            val out = ArrayList<OcrWord>()
            try {
                iter.begin()
                do {
                    val text = iter.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
                    val conf = iter.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    val r = iter.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    val eol = iter.isAtFinalElement(
                        TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE,
                        TessBaseAPI.PageIteratorLevel.RIL_WORD,
                    )
                    // faqat belgilardan iborat «so'z» (-, =, |) odatda shovqin: tashlanadi, lekin hisobga olinmaydi
                    val noise = text.none { it.isLetterOrDigit() }
                    // 1–2 belgili so'zlar (M, WB, ры) soya va çegaralardagi shovqin bölishi ko'p: ularga yuqoriroq ishonç kerak
                    val minConf = if (text.count { it.isLetterOrDigit() } <= 2) MIN_CONFIDENCE_SHORT else MIN_CONFIDENCE
                    if (!noise && conf < minConf) dropped++
                    if (text.isNotEmpty() && !noise && conf >= minConf && r != null && r.width() > 0 && r.height() > 0) {
                        val rect = NRect(
                            (r.left / bw).coerceIn(0f, 1f),
                            (r.top / bh).coerceIn(0f, 1f),
                            (r.right / bw).coerceIn(0f, 1f),
                            (r.bottom / bh).coerceIn(0f, 1f),
                        )
                        out += OcrWord(text, rect, eol)
                    } else if (eol && out.isNotEmpty()) {
                        // tashlangan so'z satr oxiri bölgan: satr chegarasi yöqolmasin
                        out[out.lastIndex] = out.last().copy(endOfLine = true)
                    }
                } while (iter.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            } finally {
                iter.delete()
            }
            return out
        }

        override fun close() {
            api.recycle()
        }
    }

    companion object {
        private const val MIN_CONFIDENCE = 20f
        private const val MIN_CONFIDENCE_SHORT = 50f
    }
}
