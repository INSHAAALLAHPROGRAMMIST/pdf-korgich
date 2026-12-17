package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import io.legere.pdfiumandroid.PdfPasswordException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Rasm formati. [ext] — fayl kengaytmasi. */
enum class RasterFormat(val ext: String) {
    Png("png"),
    Jpg("jpg"),
}

/**
 * [ranges] — 0 dan sanalgan oraliqlar; `null` — hamma sahifa. [dpi] — aniqlik (72 / 150 / 300).
 * [jpgQuality] faqat JPG'da ishlatiladi.
 */
data class PdfToImagesParams(
    val ranges: List<IntRange>? = null,
    val dpi: Int = 150,
    val format: RasterFormat = RasterFormat.Png,
    val jpgQuality: Int = 90,
)

/** «PDF'dan rasm»: har sahifa alohida rasm fayl. Fayllarni ZIP qilişni [ToolsController] bajaradi. */
object PdfToImagesOp : PdfOp<PdfToImagesParams> {

    /** Bitta bitmap şundan köp pikselli bölmasin (ARGB_8888 da ~48 MB). */
    const val MAX_PIXELS = 12_000_000L

    /** Sahifa [wPt] x [hPt] punkt bölsa, [dpi] da piksel o'lçami; [MAX_PIXELS] dan oşsa masştab kamaytiriladi. */
    internal fun pixelSize(wPt: Float, hPt: Float, dpi: Int): Triple<Int, Int, Boolean> {
        val k = dpi / 72.0
        var w = wPt * k
        var h = hPt * k
        var shrunk = false
        val px = w * h
        if (px > MAX_PIXELS) {
            val s = sqrt(MAX_PIXELS / px)
            w *= s
            h *= s
            shrunk = true
        }
        return Triple(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1), shrunk)
    }

    override fun run(
        inputs: List<OpFile>,
        params: PdfToImagesParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (inputs.size != 1) throw OpFail.BadInput("Bitta PDF tanlang")
        if (params.dpi < 1) throw OpFail.BadInput("Aniqlik töğri emas")
        val input = inputs[0]
        outDir.mkdirs()

        val renderer = ctx.newRenderer()
        try {
            try {
                renderer.open(input.file, input.password)
            } catch (e: OpFail) {
                throw e
            } catch (e: Throwable) {
                val pw = e is PdfPasswordException || e.message?.contains("password", ignoreCase = true) == true
                throw when {
                    pw && input.password.isNullOrEmpty() -> OpFail.NeedPassword(input.label)
                    pw -> OpFail.WrongPassword(input.label)
                    else -> OpFail.Broken(input.label)
                }
            }

            val total = renderer.pageCount()
            val pages: List<Int> = if (params.ranges == null) {
                (0 until total).toList()
            } else {
                for (r in params.ranges) {
                    if (r.isEmpty() || r.first < 0 || r.last >= total) {
                        throw OpFail.BadInput("«${PageRanges.label(r)}»: hujjatda $total sahifa bor")
                    }
                }
                params.ranges.flatMap { it.toList() }.distinct()
            }
            if (pages.isEmpty()) throw OpFail.BadInput("Sahifa oraliğini kiriting. Masalan: 1-3, 7")

            val format = if (params.format == RasterFormat.Png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (params.format == RasterFormat.Png) 100 else params.jpgQuality.coerceIn(1, 100)

            val files = ArrayList<File>()
            var shrunkAny = false
            progress.step(0, pages.size)
            for ((n, index) in pages.withIndex()) {
                val size = renderer.size(index)
                val (w, h, shrunk) = pixelSize(size.w, size.h, params.dpi)
                if (shrunk) shrunkAny = true

                val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "sahifa-${index + 1}", params.format.ext))
                val bmp = renderer.render(index, w, h)
                try {
                    val ok = FileOutputStream(dst).use { bmp.compress(format, quality, it) }
                    if (!ok) throw IOException("Rasmni yozib bölmadi")
                } finally {
                    bmp.recycle()
                }
                files.add(dst)
                progress.step(n + 1, pages.size)
                progress.check()
            }

            val note = "${files.size} ta rasm" + if (shrunkAny) ". Katta sahifalar kiçraytirildi" else ""
            return OpOutput(files, note)
        } finally {
            runCatching { renderer.close() }
        }
    }
}
