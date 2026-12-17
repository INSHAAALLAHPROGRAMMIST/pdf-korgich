package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import java.io.IOException
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Siqiş darajasi. [dpi] — rasmning eng katta ruxsat etilgan aniqligi; [quality] — JPEG sifati (0..1).
 * «Yengil» da rasmga tegilmaydi: faqat tuzilma qayta saqlanadi.
 */
enum class CompressLevel(val dpi: Int, val quality: Float) {
    Light(0, 0f),
    Medium(150, 0.75f),
    Strong(110, 0.55f),
}

data class CompressParams(val level: CompressLevel = CompressLevel.Medium)

/**
 * Siqiş: bitta PDF. «Yengil» — PdfBox bilan qayta saqlaş (ishlatilmagan obyektlar tushadi). «Örta» va «Kuçli» —
 * qöşimça ravişda sahifalardagi rasmlar (XObject Form içidagilari ham, bir rasm bir marta) kiçraytirilib JPEG qilib
 * qayta kodlanadi. Maskali/SMaskli, JBIG2/JPX/CCITT, 1-bitli, Decode massivli va allaqaçon kiçik rasmlarga tegilmaydi;
 * yangi rasm eskisidan kattalaşsa, eskisi qoladi. Natija asldan katta bölsa, asl nusxa beriladi.
 */
object CompressOp : PdfOp<CompressParams> {

    /** Bundan kiçik (siqilgan bayt) rasmni qayta kodlamaymiz. */
    internal const val MIN_BYTES = 20 * 1024L

    /** Bundan kiçik rasm (piksel) nişon yoki çiziq deb hisoblanadi. */
    internal const val MIN_PIXELS = 10_000L

    /** Dekodlaşda xotira yetmasligi uçun yuqori çegara (ARGB_8888 da ~140 MB). */
    internal const val MAX_PIXELS = 36_000_000L

    /** Sinov uçun: oxirgi rasm nima uçun tegilmagani. */
    @Volatile
    internal var lastWhy: String = ""

    private val SKIP_FILTERS = setOf("JBIG2Decode", "JPXDecode", "CCITTFaxDecode", "CCF")

    override fun run(
        inputs: List<OpFile>,
        params: CompressParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Siqiş uçun bitta PDF kerak")
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "siqilgan", "pdf"))
        var recoded = 0
        try {
            OpFiles.open(input, ctx.tmpDir).use { doc ->
                val total = doc.numberOfPages
                progress.step(0, total)
                if (params.level != CompressLevel.Light) {
                    recoded = recodeImages(doc, params.level, progress)
                }
                progress.check()
                OpFiles.save(doc, dst)
            }
        } catch (e: OutOfMemoryError) {
            dst.delete()
            throw OpFail.TooBig("Xotira yetmadi")
        }
        progress.check()

        val before = input.file.length()
        val after = dst.length()
        if (after >= before && input.password.isNullOrEmpty()) {
            // Kiçraymadi: asl nusxani beramiz
            input.file.copyTo(dst, overwrite = true)
            return OpOutput(listOf(dst), "Fayl allaqaçon ixçam: kiçraymadi. Asl nusxa berildi.")
        }
        var note = sizeNote(before, after)
        if (params.level != CompressLevel.Light && recoded == 0) note += " Faylda siqiladigan rasm yöq."
        return OpOutput(listOf(dst), note)
    }

    /** «31,4 MB → 6,2 MB (−80%)». */
    internal fun sizeNote(before: Long, after: Long): String {
        val pct = if (before > 0) ((after - before) * 100.0 / before).roundToInt() else 0
        val sign = if (pct <= 0) "−${-pct}%" else "+$pct%"
        return "${sizeText(before)} → ${sizeText(after)} ($sign)"
    }

    internal fun sizeText(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} KB"
        else -> String.format(java.util.Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0)).replace('.', ',') + " MB"
    }

    // ------------------------------------------------------------------ rasmlarni qayta kodlaş

    /** Qayta kodlangan rasmlar soni. */
    private fun recodeImages(doc: PDDocument, level: CompressLevel, progress: ProgressSink): Int {
        val total = doc.numberOfPages
        // Sahifada çizilgan haqiqiy ölçam emas: eng katta sahifa eni (inç) × dpi — soddalashtirilgan çegara
        var maxWidthIn = 1f
        for (i in 0 until total) {
            val page = doc.getPage(i)
            val box = page.cropBox
            val rot = ((page.rotation % 180) + 180) % 180
            val wPt = if (rot == 90) box.height else box.width
            maxWidthIn = max(maxWidthIn, wPt / 72f)
        }
        val targetWidthPx = ceil(maxWidthIn * level.dpi).toInt().coerceAtLeast(64)

        val state = State(doc, level.quality, targetWidthPx, progress)
        for (i in 0 until total) {
            progress.check()
            val res = doc.getPage(i).resources
            if (res != null) state.walk(res)
            progress.step(i + 1, total)
        }
        return state.recoded
    }

    private class State(
        val doc: PDDocument,
        val quality: Float,
        val targetWidthPx: Int,
        val progress: ProgressSink,
    ) {
        var recoded = 0

        /** Ko'rilgan resurs lug'atlari (aylanmaning oldini oladi). */
        private val seenResources = IdentityHashMap<COSBase, Boolean>()

        /** Rasm oqimi → almaştiruvçi (`null` — tegmaslik). Bir rasm bir marta qayta kodlanadi. */
        private val done = IdentityHashMap<COSBase, PDImageXObject?>()

        fun walk(res: PDResources) {
            if (seenResources.put(res.cosObject, true) != null) return
            val names = res.xObjectNames.toList()
            for (name in names) {
                progress.check()
                val xo = try {
                    res.getXObject(name)
                } catch (e: IOException) {
                    null
                } ?: continue
                when (xo) {
                    is PDImageXObject -> {
                        val key: COSBase = xo.cosObject
                        val repl = if (done.containsKey(key)) {
                            done[key]
                        } else {
                            val r = recode(xo)
                            done[key] = r
                            if (r != null) recoded++
                            r
                        }
                        if (repl != null) res.put(name, repl)
                    }
                    is PDFormXObject -> xo.resources?.let { walk(it) }
                    else -> Unit
                }
            }
        }

        /** Almaştiruvçi rasm yoki `null` (tegilmaydi / foyda yöq / xato). */
        private fun recode(image: PDImageXObject): PDImageXObject? {
            var src: Bitmap? = null
            var out: Bitmap? = null
            try {
                val stream = image.cosObject
                if (!eligible(image, stream)) { lastWhy = "eligible=false"; return null }
                val w = image.width
                val h = image.height
                val oldBytes = rawSize(stream)
                if (oldBytes in 0 until MIN_BYTES) { lastWhy = "oldBytes=$oldBytes"; return null }

                val scale = min(1.0, targetWidthPx.toDouble() / w)
                val nw = max(1, (w * scale).roundToInt())
                val nh = max(1, (h * scale).roundToInt())

                src = image.image ?: return null
                // Kiçraytiriş va oq fonga yoyiş bir qadamda (JPEG shaffoflikni bilmaydi)
                out = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
                out.setHasAlpha(false)
                val canvas = Canvas(out)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(
                    src,
                    Rect(0, 0, src.width, src.height),
                    Rect(0, 0, nw, nh),
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
                src.recycle()
                src = null

                val fresh = JPEGFactory.createFromImage(doc, out, quality)
                // Bitmap shaffof deb çiqsa, JPEGFactory keraksiz SMask qö'şib qöyishi mumkin
                fresh.cosObject.removeItem(COSName.SMASK)
                val newBytes = rawSize(fresh.cosObject)
                if (newBytes < 0 || (oldBytes >= 0 && newBytes >= oldBytes)) { lastWhy = "old=$oldBytes new=$newBytes"; return null }
                return fresh
            } catch (e: IOException) {
                lastWhy = "IO $e"; return null
            } catch (e: RuntimeException) {
                lastWhy = "RT $e"; return null
            } catch (e: OutOfMemoryError) {
                return null
            } finally {
                src?.recycle()
                out?.recycle()
            }
        }

        private fun eligible(image: PDImageXObject, stream: COSStream): Boolean {
            if (image.isStencil) return false
            if (stream.getDictionaryObject(COSName.SMASK) != null) return false
            if (stream.getDictionaryObject(COSName.MASK) != null) return false
            if (stream.getDictionaryObject(COSName.DECODE) != null) return false
            if (filterNames(stream).any { it in SKIP_FILTERS }) return false
            if (image.bitsPerComponent == 1) return false
            val px = image.width.toLong() * image.height.toLong()
            return px in MIN_PIXELS..MAX_PIXELS
        }

        /** Oqim sıqilgan (kodlangan) bayt hajmi; bilib bölmasa -1. */
        private fun rawSize(stream: COSStream): Long = try {
            var n = 0L
            val buf = ByteArray(16 * 1024)
            stream.createRawInputStream().use { s ->
                while (true) {
                    val r = s.read(buf)
                    if (r < 0) break
                    n += r
                }
            }
            n
        } catch (e: IOException) {
            -1L
        }

        private fun filterNames(stream: COSStream): List<String> {
            val f = stream.getDictionaryObject(COSName.FILTER)
            return when (f) {
                is COSName -> listOf(f.name)
                is COSArray -> (0 until f.size()).mapNotNull { (f.getObject(it) as? COSName)?.name }
                else -> emptyList()
            }
        }
    }
}
