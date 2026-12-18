package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import io.legere.pdfiumandroid.PdfPasswordException
import java.io.File
import java.io.IOException

/** Tuzatişda sozlama yöq. */
object RepairParams

/**
 * Tuzatiş: buzilgan bölişi mumkin bölgan PDF'ni ketma-ket usullar bilan tiklaydi (birinçisi ishlaguncha):
 * 1) PdfBox oçib (xref'ni özi qayta tiklay oladi), hamma sahifa o'qilsa hujjatni qayta saqlaydi;
 * 2) sahifa-sahifa: o'qilgan sahifalar yangi hujjatga köçiriladi, o'qilmaganlari tashlab yuboriladi;
 * 3) Pdfium bilan sahifalar rasmga aylantiriladi (matn yö'qoladi);
 * 4) hiç biri ishlamasa [OpFail.Broken]. Asl fayl özgarmaydi.
 */
object RepairOp : PdfOp<RepairParams> {

    /** 3-usulda rasm aniqligi (dpi). */
    const val DPI = 150

    private const val CHECK = "Natijani köz bilan tekşiring."

    override fun run(
        inputs: List<OpFile>,
        params: RepairParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Tuzatiş uçun bitta PDF kerak")
        outDir.mkdirs()
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "tuzatilgan", "pdf"))

        val doc = openOrNull(input, ctx)
        if (doc != null) {
            doc.use {
                val note = viaPdfBox(it, dst, ctx, progress)
                if (note != null) return OpOutput(listOf(dst), note)
            }
        }
        progress.check()

        val note = viaImages(input, dst, ctx, progress)
        if (note != null) return OpOutput(listOf(dst), note)
        dst.delete()
        throw OpFail.Broken(input.label)
    }

    /** PdfBox oçolmasa `null`; parol xatolari [OpFail] sifatida tashlanadi. */
    private fun openOrNull(input: OpFile, ctx: OpContext): PDDocument? = try {
        OpFiles.open(input, ctx.tmpDir)
    } catch (e: OpFail.Broken) {
        null
    } catch (e: OpFail) {
        throw e
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    // ------------------------------------------------------------------ 1- va 2-usul

    private fun viaPdfBox(doc: PDDocument, dst: File, ctx: OpContext, progress: ProgressSink): String? {
        val total = try {
            doc.numberOfPages
        } catch (e: Exception) {
            0
        }
        if (total <= 0) return null

        progress.step(0, total)
        val good = ArrayList<Int>()
        for (i in 0 until total) {
            progress.check()
            if (pageReadable(doc, i)) good.add(i)
            progress.step(i + 1, total)
        }
        if (good.isEmpty()) return null

        if (good.size == total) {
            val ok = saveChecked(dst, total, ctx) { OpFiles.save(doc, dst) }
            if (ok) return "PdfBox bilan qayta yiğildi: $total sahifa saqlandi. $CHECK"
        }

        val ok = saveChecked(dst, good.size, ctx) {
            PDDocument(MemoryUsageSetting.setupTempFileOnly().setTempDir(ctx.tmpDir)).use { nd ->
                for (i in good) {
                    progress.check()
                    nd.importPage(doc.getPage(i))
                }
                OpFiles.save(nd, dst)
            }
        }
        if (!ok) return null
        val lost = total - good.size
        val lostText = if (lost > 0) ", $lost sahifa tiklanmadi" else ""
        return "Sahifa-sahifa tiklandi: ${good.size} sahifa saqlandi$lostText. $CHECK"
    }

    /** Sahifa daraxtdan olinadi va içidagi kontent oqimi to'liq o'qiladi. */
    private fun pageReadable(doc: PDDocument, index: Int): Boolean = try {
        val page = doc.getPage(index)
        page.contents?.use { s ->
            val buf = ByteArray(16 * 1024)
            while (s.read(buf) >= 0) { /* faqat o'qib körish */ }
        }
        true
    } catch (e: Exception) {
        false
    } catch (e: OutOfMemoryError) {
        false
    }

    /** [write] ni bajaradi va natijani qayta oçib sahifalar soni [expected] ga tengligini tekşiradi. Bekor qilişni o'tkazadi. */
    private fun saveChecked(dst: File, expected: Int, ctx: OpContext, write: () -> Unit): Boolean {
        val ok = try {
            write()
            OpFiles.loadDoc(dst, null, ctx.tmpDir).use { it.numberOfPages == expected }
        } catch (e: OpFail) {
            dst.delete()
            throw e
        } catch (e: Exception) {
            false
        } catch (e: OutOfMemoryError) {
            false
        }
        if (!ok) dst.delete()
        return ok
    }

    // ------------------------------------------------------------------ 3-usul

    private fun viaImages(input: OpFile, dst: File, ctx: OpContext, progress: ProgressSink): String? {
        val renderer = try {
            ctx.newRenderer()
        } catch (e: OpFail.Unsupported) {
            return null
        }
        try {
            try {
                renderer.open(input.file, input.password)
            } catch (e: OpFail) {
                throw e
            } catch (e: Throwable) {
                val pw = e is PdfPasswordException || e.message?.contains("password", ignoreCase = true) == true
                if (!pw) return null
                throw if (input.password.isNullOrEmpty()) OpFail.NeedPassword(input.label) else OpFail.WrongPassword(input.label)
            }
            val total = try {
                renderer.pageCount()
            } catch (e: Exception) {
                0
            }
            if (total <= 0) return null

            progress.step(0, total)
            var saved = 0
            try {
                PDDocument(MemoryUsageSetting.setupTempFileOnly().setTempDir(ctx.tmpDir)).use { nd ->
                    for (i in 0 until total) {
                        progress.check()
                        if (addImagePage(nd, renderer, i)) saved++
                        progress.step(i + 1, total)
                    }
                    if (saved == 0) return null
                    OpFiles.save(nd, dst)
                }
            } catch (e: IOException) {
                dst.delete()
                return null
            }
            val lost = total - saved
            val lostText = if (lost > 0) " ($lost sahifa tiklanmadi)" else ""
            return "Sahifalar rasm bölib saqlandi, matn yöq: $saved sahifa$lostText. $CHECK"
        } finally {
            runCatching { renderer.close() }
        }
    }

    /** Sahifani [DPI] da JPEG qilib [nd] ga qö'şadi; bajarilmasa `false`. Bitmap doim `recycle()` qilinadi. */
    private fun addImagePage(nd: PDDocument, renderer: PageRenderer, index: Int): Boolean {
        var bmp: Bitmap? = null
        return try {
            val size = renderer.size(index)
            if (size.w <= 0f || size.h <= 0f) return false
            val (pw, ph, _) = PdfToImagesOp.pixelSize(size.w, size.h, DPI)
            val rendered = renderer.render(index, pw, ph)
            bmp = rendered
            val page = PDPage(PDRectangle(size.w, size.h))
            val img = JPEGFactory.createFromImage(nd, rendered, 0.85f)
            PDPageContentStream(nd, page).use { it.drawImage(img, 0f, 0f, size.w, size.h) }
            nd.addPage(page)
            true
        } catch (e: OpFail) {
            throw e
        } catch (e: Exception) {
            false
        } catch (e: OutOfMemoryError) {
            false
        } finally {
            bmp?.recycle()
        }
    }
}
