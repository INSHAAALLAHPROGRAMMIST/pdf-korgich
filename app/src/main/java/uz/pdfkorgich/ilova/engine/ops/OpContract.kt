package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap
import uz.pdfkorgich.ilova.engine.PageSize
import java.io.File
import java.io.InputStream

/** Asbobga beriladigan kiriş fayl: ichki nusxa, foydalanuvçiga körsatiladigan nom va (bölsa) parol. */
data class OpFile(val file: File, val label: String, val password: String? = null)

/** Sahifani rasmga aylantiruvçi (Pdfium). JVM testlarida soxta nusxa beriladi. */
interface PageRenderer {
    fun open(file: File, password: String?)
    fun pageCount(): Int
    fun size(index: Int): PageSize

    /** [width] x [height] piksel o'lçamda oq fonli bitmap. Çaqiruvçi uni `recycle()` qiladi. */
    fun render(index: Int, width: Int, height: Int): Bitmap
    fun close()
}

/** Asbob içidan kerak bölishi mumkin bölgan umumiy narsalar. */
class OpContext(
    /** Vaqtinçalik fayllar uçun papka (PdfBox shu yerga yozadi). */
    val tmpDir: File,
    /** Noto Sans (kirill va ö ğ ş ç bor): matn çizadigan hamma asbob şuni ishlatadi. */
    val font: () -> InputStream,
    /** Yangi (bö'ş) renderer. Har çaqiruv alohida hujjat uçun; ishlatib bölgach `close()` qilinadi. */
    val newRenderer: () -> PageRenderer = { throw OpFail.Unsupported("Sahifani rasmga aylantirib bölmaydi") },
)

interface ProgressSink {
    fun step(done: Int, total: Int)
    val cancelled: Boolean
}

/** Bekor qilingan bölsa [OpFail.Cancelled] tashlaydi. Har sahifa yoki fayldan keyin çaqiriladi. */
fun ProgressSink.check() {
    if (cancelled) throw OpFail.Cancelled
}

/** Asbob xatolari. Xabarlar foydalanuvçiga körsatişga yaroqli bölişi kerak (xom istisno matni emas). */
sealed class OpFail(message: String) : Exception(message) {
    /** [label] — parol kerak bölgan fayl nomi. */
    class NeedPassword(val label: String) : OpFail("«$label» parolli. Parolni kiriting.")

    class WrongPassword(val label: String) : OpFail("«$label»: parol töğri kelmadi")

    class Unsupported(message: String) : OpFail(message)

    class TooBig(message: String) : OpFail(message)

    class Broken(val label: String) : OpFail("«$label» oçilmadi. Fayl buzilgan bölişi mumkin.")

    /** Foydalanuvçi kiritgan qiymat töğri emas (masalan, sahifa oraliği). */
    class BadInput(message: String) : OpFail(message)

    /** Natija tekşiruvdan ötmadi (masalan, qoraytirilgan sahifada matn qolgan): fayl berilmaydi. */
    class Unsafe(message: String) : OpFail(message)

    object Cancelled : OpFail("Töxtatildi")
}

/** [files] — tayyor fayllar (birinçisi asosiy), [note] — natija ekranida körsatiladigan qisqa izoh. */
data class OpOutput(val files: List<File>, val note: String? = null)

/**
 * Bitta asbob. Qoidalar: asl fayllarga yozilmaydi; natija faqat [outDir] ga yoziladi; ketma-ket sahifa/fayl
 * orasida [ProgressSink.check] çaqiriladi; çaqiruv `Dispatchers.IO` da bölishi kutiladi.
 */
interface PdfOp<P> {
    fun run(inputs: List<OpFile>, params: P, outDir: File, ctx: OpContext, progress: ProgressSink): OpOutput
}
