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
        marginPage = -1 // hujjat özgarsa, çetlar qayta hisoblanadi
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

    private var marginPage = -1
    private var marginL = 0f
    private var marginR = 0f

    /** Sahifadagi matn blokining çap va o'ng çeti (2% va 98% pertsentil: tasodifiy chiqib turgan belgilar hisobga olinmaydi). */
    private fun margins(index: Int, tp: PdfTextPage): Pair<Float, Float> {
        if (marginPage != index) {
            val lefts = ArrayList<Float>()
            val rights = ArrayList<Float>()
            for (i in 0 until tp.textPageCountChars()) {
                if (tp.textPageGetUnicode(i).isWhitespace()) continue
                val r = tp.textPageGetCharBox(i) ?: continue
                lefts += min(r.left, r.right)
                rights += max(r.left, r.right)
            }
            lefts.sort()
            rights.sort()
            marginL = if (lefts.isEmpty()) 0f else lefts[(lefts.size * 0.02f).toInt()]
            marginR = if (rights.isEmpty()) 1f else rights[((rights.size - 1) * 0.98f).toInt()]
            marginPage = index
        }
        return Pair(marginL, marginR)
    }

    /**
     * [a]..[b] (har qanday tartibda) belgilar oralig'idagi matn. Qator o'tişlari: gap davom etsa — probel,
     * haqiqiy qator/abzas oxirida (qator hoşiyagaçha yetmagan yoki oralig'i katta) — Enter. ([joinLines])
     */
    fun textRange(index: Int, a: Int, b: Int): String = withText(index) { _, tp ->
        val start = min(a, b)
        val count = abs(b - a) + 1
        val raw = (tp.textPageGetText(start, count) ?: "").trimEnd('\u0000')
        val boxes = ArrayList<FloatArray?>(raw.length)
        for (i in raw.indices) {
            val box = if (raw[i].isWhitespace()) null else tp.textPageGetCharBox(start + i)
            boxes += box?.let { floatArrayOf(min(it.left, it.right), min(it.top, it.bottom), max(it.left, it.right), max(it.top, it.bottom)) }
        }
        val (l, r) = margins(index, tp)
        joinLines(raw, boxes, l, r).replace("\r\n", "\n")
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
 * Matndagi satr o'tişlarini tartibga soladi. [boxes] — har belgining qutisi [chap, past, o'ng, yuqori] (PDF fazosi,
 * y yuqoriga) yoki bo'şliq belgisida null; [left]/[right] — sahifadagi matn bloki çetlari.
 *
 * Ikki qo'şni belgi turli qatorda bölsa (va keyingisi oldingining o'ngida emas), orasidagi bo'şliq şu bilan almaştiriladi:
 * - qator oralig'i katta (bö'ş qator, sarlavha) yoki oldingi qator hoşiyagaçha yetmagan (abzas/qator oxiri) — Enter;
 * - aks holda: keyingi qator kiçik harf bilan boşlansa (gap davom etadi) — probel; defis bilan tugasa — hech narsa (so'z yopişadi);
 *   bosh harf yoki belgi bilan boşlansa — Enter (ro'yxat, fayl yo'li, jadval qatori).
 */
internal fun joinLines(text: String, boxes: List<FloatArray?>, left: Float, right: Float): String {
    val width = max(right - left, 1f)

    fun newLine(a: FloatArray, b: FloatArray): Boolean {
        val h = min(a[3] - a[1], b[3] - b[1])
        if (h <= 0f) return false
        val jump = abs((a[1] + a[3]) / 2f - (b[1] + b[3]) / 2f)
        // yangi qator: pastga (yoki yuqoriga) sakraydi va oldingining o'ngida davom etmaydi (ustki/pastki indeks emas)
        return jump > 0.6f * h && b[0] <= a[0] + 0.5f * (a[2] - a[0])
    }

    fun separator(a: FloatArray, b: FloatArray, prevChar: Char, nextChar: Char): String {
        val lineH = max(a[3] - a[1], b[3] - b[1])
        val gap = abs((a[1] + a[3]) / 2f - (b[1] + b[3]) / 2f)
        if (gap > 1.6f * lineH) return "\n"
        if (a[2] < right - 0.12f * width) return "\n"
        // qator hoşiyagaçha yetgan: faqat keyingi qator kiçik harf bilan davom etsa, gap davomi deb ulanadi.
        // (Fayl yo'llari, ro'yxat va jadval qatorlari ham hoşiyaga yaqin tugaydi: ular bosh harf yoki belgi bilan boshlanadi.)
        if (prevChar == '-' || prevChar == '\u2010' || prevChar == '\u00AD') return if (nextChar.isLetter()) "" else "\n"
        return if (nextChar.isLowerCase()) " " else "\n"
    }

    val sb = StringBuilder()
    var prev = -1
    var i = 0
    val n = text.length
    while (i < n) {
        val c = text[i]
        if (c.isWhitespace()) {
            var j = i
            while (j < n && text[j].isWhitespace()) j++
            val a = if (prev >= 0) boxes.getOrNull(prev) else null
            val b = if (j < n) boxes.getOrNull(j) else null
            if (a != null && b != null && newLine(a, b)) sb.append(separator(a, b, text[prev], text[j])) else sb.append(text, i, j)
            i = j
            continue
        }
        if (prev >= 0 && prev == i - 1) {
            val a = boxes.getOrNull(prev)
            val b = boxes.getOrNull(i)
            if (a != null && b != null && newLine(a, b)) sb.append(separator(a, b, text[prev], c))
        }
        sb.append(c)
        prev = i
        i++
    }
    return sb.toString()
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
