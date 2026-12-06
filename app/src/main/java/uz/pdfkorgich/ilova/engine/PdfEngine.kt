package uz.pdfkorgich.ilova.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfDocument.Bookmark
import io.legere.pdfiumandroid.PdfPage
import io.legere.pdfiumandroid.PdfTextPage
import io.legere.pdfiumandroid.PdfiumCore
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pdfium üstidagi yupqa qobiq. Hamma chaqiruvlar BIR oqimdan (controller'ning engine dispatcher'idan) qilinadi.
 * Matn sahifasi keşlanadi: matn tanlaşda barmoq har harakatda sahifani qayta oçmaslik uçun.
 */
class PdfEngine(context: Context) {
    private val core = PdfiumCore(context)
    private var doc: PdfDocument? = null
    private var pfd: ParcelFileDescriptor? = null

    var sizes: List<PageSize> = emptyList()
        private set

    private var textIndex = -1
    private var textPage: PdfPage? = null
    private var textTp: PdfTextPage? = null

    /** Parol kerak bölsa yoki fayl buzuq bölsa istisno tashlaydi. */
    @Synchronized
    fun open(file: File, password: String?) {
        close()
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val d = core.newDocument(fd, password)
            val n = d.getPageCount()
            // 72 dpi: piksel = punkt (1/72 dyuym)
            sizes = List(n) { i ->
                val s = runCatching { d.openPage(i).use { it.getPageSize(72) } }.getOrNull()
                if (s != null && s.width > 0 && s.height > 0) PageSize(s.width.toFloat(), s.height.toFloat())
                else PageSize(612f, 792f)
            }
            doc = d
            pfd = fd
        } catch (e: Throwable) {
            runCatching { fd.close() }
            throw e
        }
    }

    @Synchronized
    fun close() {
        closeText()
        runCatching { doc?.close() }
        runCatching { pfd?.close() }
        doc = null
        pfd = null
        sizes = emptyList()
    }

    val pageCount: Int get() = sizes.size

    @get:Synchronized
    val isOpen: Boolean get() = doc != null

    private fun closeText() {
        runCatching { textTp?.close() }
        runCatching { textPage?.close() }
        textTp = null
        textPage = null
        textIndex = -1
    }

    @Synchronized
    private fun <T> withText(index: Int, block: (PdfPage, PdfTextPage) -> T): T {
        val d = doc ?: error("Hujjat yopilgan")
        if (textIndex != index) {
            closeText()
            val p = d.openPage(index)
            textPage = p
            textTp = p.openTextPage()
            textIndex = index
        }
        return block(textPage!!, textTp!!)
    }

    // ---------------------------------------------------------------- renderlaş

    /** [w]x[h] — butun sahifaning piksel o'lçami; [crop] berilsa, faqat şu bö'lak qaytariladi. */
    @Synchronized
    fun render(index: Int, w: Int, h: Int, crop: Rect? = null): Bitmap {
        val d = doc ?: error("Hujjat yopilgan")
        val bw = crop?.width() ?: w
        val bh = crop?.height() ?: h
        val bmp = Bitmap.createBitmap(max(bw, 1), max(bh, 1), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val page = d.openPage(index)
        page.use {
            it.renderPageBitmap(
                bmp,
                -(crop?.left ?: 0),
                -(crop?.top ?: 0),
                w,
                h,
                renderAnnot = true,
                canvasColor = Color.WHITE,
            )
        }
        return bmp
    }

    // ---------------------------------------------------------------- matn

    private fun norm(index: Int, page: PdfPage, r: RectF): NRect {
        val s = sizes[index]
        val bigW = 10000
        val bigH = (bigW * s.h / s.w).roundToInt().coerceAtLeast(1)
        val d = page.mapRectToDevice(0, 0, bigW, bigH, 0, r)
        return NRect(
            min(d.left, d.right) / bigW.toFloat(),
            min(d.top, d.bottom) / bigH.toFloat(),
            max(d.left, d.right) / bigW.toFloat(),
            max(d.top, d.bottom) / bigH.toFloat(),
        )
    }

    /** (u, v) nuqtadagi belgi indeksi yoki -1. */
    fun charAt(index: Int, u: Float, v: Float): Int = withText(index) { p, tp ->
        val s = sizes[index]
        val bigW = 10000
        val bigH = (bigW * s.h / s.w).roundToInt().coerceAtLeast(1)
        val pt = p.mapDeviceCoordsToPage(0, 0, bigW, bigH, 0, (u * bigW).toInt(), (v * bigH).toInt())
        // bardoş: barmoq aniq harfga tegmasa ham eng yaqin so'zni olaman (katta sahifada — kattaroq, ~2% en)
        val tol = max(12.0, s.w * 0.02)
        tp.textPageGetCharIndexAtPos(pt.x.toDouble(), pt.y.toDouble(), tol, tol)
    }

    private fun isWordChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '\'' || c == 'ʻ' || c == 'ʼ' || c == '’' || c == '-'

    /** [idx] belgisi turgan so'zning chegaralari (yoki faqat bitta belgi). */
    fun wordAt(index: Int, idx: Int): IntRange = withText(index) { _, tp ->
        val n = tp.textPageCountChars()
        if (idx !in 0 until n || !isWordChar(tp.textPageGetUnicode(idx))) return@withText idx..idx
        var a = idx
        var b = idx
        while (a > 0 && isWordChar(tp.textPageGetUnicode(a - 1))) a--
        while (b < n - 1 && isWordChar(tp.textPageGetUnicode(b + 1))) b++
        a..b
    }

    fun charCount(index: Int): Int = withText(index) { _, tp -> tp.textPageCountChars() }

    /**
     * (u, v) nuqtadagi belgi indeksi. Matn yöq bölsa, sahifaning eng yuqori yoki eng past çetida (7%)
     * bölganda sahifaning boşi/oxiri qaytariladi: sahifalar aro sürişda sarlavha va raqam joyidan
     * ötganda tanlanma uzilmasligi uçun. Boşqa bö'ş joyda -1.
     */
    fun charAtOrEdge(index: Int, u: Float, v: Float): Int {
        val i = charAt(index, u, v)
        if (i >= 0) return i
        val n = charCount(index)
        if (n <= 0) return -1
        return when {
            v < 0.07f -> 0
            v > 0.93f -> n - 1
            else -> -1
        }
    }

    /** [a]..[b] (har qanday tartibda) belgilar oralig'idagi to'rtburçaklar. */
    fun rects(index: Int, a: Int, b: Int): List<NRect> = withText(index) { p, tp ->
        val start = min(a, b)
        val count = abs(b - a) + 1
        val n = tp.textPageCountRects(start, count)
        (0 until n).mapNotNull { i -> tp.textPageGetRect(i)?.let { norm(index, p, it) } }
    }

    /** [a]..[b] (har qanday tartibda) belgilar oralig'idagi matn. */
    fun textRange(index: Int, a: Int, b: Int): String = withText(index) { _, tp ->
        val start = min(a, b)
        val count = abs(b - a) + 1
        (tp.textPageGetText(start, count) ?: "")
            .trimEnd('\u0000')
            .replace("\r\n", "\n")
    }

    fun pageText(index: Int): String = withText(index) { _, tp ->
        val n = tp.textPageCountChars()
        if (n <= 0) "" else (tp.textPageGetText(0, n) ?: "").trimEnd('\u0000')
    }

    // ---------------------------------------------------------------- havolalar

    fun links(index: Int): List<LinkHit> = withText(index) { p, tp ->
        val out = mutableListOf<LinkHit>()
        for (l in p.getPageLinks()) {
            if (l.uri.isNullOrBlank() && l.destPageIdx == null) continue
            out += LinkHit(norm(index, p, l.bounds), l.uri?.takeIf { it.isNotBlank() }, l.destPageIdx)
        }
        // Matn ichidagi oddiy "https://..." yozuvlari (havola annotatsiyasi bölmasa ham)
        runCatching {
            tp.loadWebLink().use { wl ->
                for (i in 0 until wl.countWebLinks()) {
                    val url = wl.getURL(i, 2048)?.trimEnd('\u0000')?.takeIf { it.isNotBlank() } ?: continue
                    for (j in 0 until wl.countRects(i)) {
                        out += LinkHit(norm(index, p, wl.getRect(i, j)), url, null)
                    }
                }
            }
        }
        out
    }

    // ---------------------------------------------------------------- mundarija va qidiruv

    @Synchronized
    fun toc(): List<TocItem> {
        val d = doc ?: return emptyList()
        val out = mutableListOf<TocItem>()
        fun walk(list: List<Bookmark>, depth: Int) {
            for (b in list) {
                out += TocItem(b.title.orEmpty().trim(), b.pageIdx.toInt(), depth)
                walk(b.children, depth + 1)
            }
        }
        runCatching { walk(d.getTableOfContents(), 0) }
        return out
    }

    fun search(query: String, limit: Int = 1000, active: () -> Boolean): List<SearchHit> {
        if (query.isBlank()) return emptyList()
        val q = normalizeApostrophes(query)
        val hits = mutableListOf<SearchHit>()
        for (p in 0 until pageCount) {
            if (!active() || hits.size >= limit) break
            // belgi-ma-belgi almaştiriladi, şuning uçun indekslar pdfium belgilari bilan mos qoladi
            val text = normalizeApostrophes(runCatching { pageText(p) }.getOrDefault(""))
            var from = 0
            while (hits.size < limit) {
                val i = text.indexOf(q, from, ignoreCase = true)
                if (i < 0) break
                val rects = runCatching { rects(p, i, i + q.length - 1) }.getOrDefault(emptyList())
                hits += SearchHit(p, i, q.length, rects)
                from = i + max(1, q.length)
            }
        }
        return hits
    }
}

/**
 * O'zbek lotinida o' va g' dagi belgilar PDF'larda turlicha yoziladi: ' ʻ ʼ ‘ ’ ´ `. Qidiriş uçun hammasini
 * oddiy apostrofga keltiradi. Uzunlik özgarmaydi (har belgi bitta belgiga almaşadi).
 */
fun normalizeApostrophes(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) {
        sb.append(
            when (ch) {
                'ʻ', 'ʼ', 'ʹ', '‘', '’', '‛', '´', '`', 'ˈ' -> '\''
                else -> ch
            },
        )
    }
    return sb.toString()
}
