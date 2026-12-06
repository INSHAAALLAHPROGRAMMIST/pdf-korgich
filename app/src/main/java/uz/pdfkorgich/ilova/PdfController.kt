package uz.pdfkorgich.ilova

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.legere.pdfiumandroid.PdfPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pdfkorgich.ilova.engine.CropSel
import uz.pdfkorgich.ilova.engine.Highlight
import uz.pdfkorgich.ilova.engine.ImageHit
import uz.pdfkorgich.ilova.engine.LinkHit
import uz.pdfkorgich.ilova.engine.PdfImages
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.PdfEditor
import uz.pdfkorgich.ilova.engine.PdfEngine
import uz.pdfkorgich.ilova.engine.SearchHit
import uz.pdfkorgich.ilova.engine.Selection
import uz.pdfkorgich.ilova.engine.Stroke
import uz.pdfkorgich.ilova.engine.TocItem
import uz.pdfkorgich.ilova.engine.Tool
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PdfController(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication<Application>()
    private val engine = PdfEngine(app)

    // Pdfium bilan hamma işlar bitta oqimda: ketma-ket va to'qnaşuvsiz
    private val engineThread = Executors.newSingleThreadExecutor { r ->
        Thread(r, "pdf-engine").apply { isDaemon = true }
    }
    private val ed = engineThread.asCoroutineDispatcher()

    private val workDir = File(app.cacheDir, "work").apply { mkdirs() }
    private val work = File(workDir, "work.pdf")
    private val tmp = File(workDir, "tmp.pdf")
    private val shareDir = File(app.cacheDir, "share").apply { mkdirs() }

    // ---- hujjat holati
    var name by mutableStateOf("")
        private set
    var pageCount by mutableIntStateOf(0)
        private set
    var sizes by mutableStateOf<List<PageSize>>(emptyList())
        private set
    var revision by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var needPassword by mutableStateOf(false)
        private set
    var dirty by mutableStateOf(false)
        private set
    var toc by mutableStateOf<List<TocItem>>(emptyList())
        private set
    private var password: String? = null

    // ---- körinişi
    var zoom by mutableFloatStateOf(1f)
        private set
    var invert by mutableStateOf(false)
    var jumpTo by mutableStateOf<Int?>(null)

    // ---- vositalar va tahrir
    var tool by mutableStateOf(Tool.Select)
    var penColor by mutableIntStateOf(0xFFD32F2F.toInt())
    val highlights = mutableStateListOf<Highlight>()
    val strokes = mutableStateListOf<Stroke>()
    /** (tur, nechta): 'H' belgi, 'S' çizma. Bir tanlanma bir nechta sahifada belgi qö'şsa ham bitta qadam. */
    private val undoStack = ArrayDeque<Pair<Char, Int>>()
    val editCount: Int get() = highlights.size + strokes.size

    var selection by mutableStateOf<Selection?>(null)
        private set
    var crop by mutableStateOf<CropSel?>(null)

    // ---- qidiruv
    var searchOpen by mutableStateOf(false)
        private set
    var searching by mutableStateOf(false)
        private set
    var hits by mutableStateOf<List<SearchHit>>(emptyList())
        private set
    var hitIndex by mutableIntStateOf(-1)
        private set

    private var anchor: IntRange? = null
    private var anchorPage = -1
    private var selJob: Job? = null
    private var searchJob: Job? = null
    private val linkCache = HashMap<Int, List<LinkHit>>()
    private var imageFinder: PdfImages? = null
    private val imageCache = HashMap<Int, List<ImageHit>>()

    private val bitmaps = object : LruCache<String, Bitmap>(
        min(Runtime.getRuntime().maxMemory() / 4, 256L * 1024 * 1024).toInt(),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    init {
        // eski ulaşiş rasmlari
        shareDir.listFiles()?.forEach { it.delete() }
    }

    val isOpen: Boolean get() = pageCount > 0

    // ================================================================ oçiş

    fun openUri(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                val label = withContext(Dispatchers.IO) { copyToWork(uri) }
                name = label
                resetForNewDocument()
                tryLoad(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Faylni oçib bölmadi"
            } finally {
                busy = false
            }
        }
    }

    private fun copyToWork(uri: Uri): String {
        val resolver = ctx.contentResolver
        val input = resolver.openInputStream(uri) ?: error("Fayl oçilmadi")
        input.use { src -> tmp.outputStream().use { out -> src.copyTo(out, 64 * 1024) } }
        runCatching { engine.close() }
        if (!tmp.renameTo(work)) {
            tmp.copyTo(work, overwrite = true)
            tmp.delete()
        }
        var label: String? = null
        if (uri.scheme == "content") {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) label = c.getString(0)
                }
            }
        }
        return label ?: uri.lastPathSegment?.substringAfterLast('/') ?: "hujjat.pdf"
    }

    private fun resetForNewDocument() {
        selection = null
        crop = null
        anchor = null
        highlights.clear()
        strokes.clear()
        undoStack.clear()
        closeSearch()
        zoom = 1f
        tool = Tool.Select
        dirty = false
        toc = emptyList()
        pageCount = 0
        sizes = emptyList()
        password = null
        needPassword = false
    }

    fun submitPassword(pw: String) {
        viewModelScope.launch {
            busy = true
            try {
                needPassword = false
                tryLoad(pw)
            } finally {
                busy = false
            }
        }
    }

    fun cancelPassword() {
        needPassword = false
    }

    private suspend fun tryLoad(pw: String?) {
        try {
            withContext(ed) { engine.open(work, pw) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is PdfPasswordException || e.message?.contains("password", ignoreCase = true) == true) {
                needPassword = true
            } else {
                message = "Bu fayl PDF emas yoki buzilgan"
            }
            return
        }
        password = pw
        afterLoad()
    }

    /** Fayl (yoki özgartirilgan nusxa) yangidan oçilgandan keyin. */
    private suspend fun afterLoad() {
        pageCount = engine.pageCount
        sizes = engine.sizes
        revision++
        bitmaps.evictAll()
        linkCache.clear()
        imageCache.clear()
        imageFinder?.close()
        imageFinder = null
        selection = null
        crop = null
        anchor = null
        toc = withContext(ed) { engine.toc() }
    }

    private suspend fun reload() {
        withContext(ed) { engine.open(work, password) }
        afterLoad()
    }

    // ================================================================ renderlaş

    fun cachedBitmap(page: Int, w: Int): Bitmap? = bitmaps.get("$revision:$page:$w")

    suspend fun renderPage(page: Int, w: Int, h: Int): Bitmap? {
        val key = "$revision:$page:$w"
        bitmaps.get(key)?.let { return it }
        // juda katta bitmap xotirani to'ldirmasin: ~12 mln piksel
        var rw = w
        var rh = h
        val px = rw.toLong() * rh
        if (px > 12_000_000L) {
            val k = Math.sqrt(12_000_000.0 / px)
            rw = max(1, (rw * k).roundToInt())
            rh = max(1, (rh * k).roundToInt())
        }
        val bmp = try {
            withContext(ed) { engine.render(page, rw, rh) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return null
        }
        bitmaps.put(key, bmp)
        return bmp
    }

    /** Allaqaçon yuklangan havolalar (yuklanmagan sahifa uçun böş). */
    fun cachedLinks(page: Int): List<LinkHit> = linkCache[page].orEmpty()

    suspend fun links(page: Int): List<LinkHit> {
        linkCache[page]?.let { return it }
        val l = try {
            withContext(ed) { engine.links(page) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            emptyList()
        }
        linkCache[page] = l
        return l
    }

    fun changeZoom(z: Float) {
        zoom = z.coerceIn(1f, 4f)
    }

    // ================================================================ havolalar

    fun openLink(l: LinkHit) {
        val target = l.uri
        if (target != null) {
            var s = target.trim()
            if (!s.contains(':') && s.startsWith("www.", ignoreCase = true)) s = "https://$s"
            val u = Uri.parse(s)
            val scheme = u.scheme?.lowercase()
            if (scheme !in setOf("http", "https", "mailto", "tel")) {
                message = "Bu havola turi qö'llanmaydi"
                return
            }
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                message = "Havolani oçadigan ilova topilmadi"
            }
        } else if (l.page != null && l.page in 0 until pageCount) {
            jumpTo = l.page
        }
    }

    // ================================================================ matn tanlaş

    /** (u, v) nuqtadagi eng yuqoridagi rasm yoki null. Hujjat birinçi marta so'ralganda yuklanadi (bir necha soniya). */
    private suspend fun imageAt(page: Int, u: Float, v: Float): ImageHit? {
        val list = imageCache[page] ?: run {
            busy = true
            try {
                val finder = imageFinder ?: PdfImages(work, password).also { imageFinder = it }
                val found = try {
                    withContext(Dispatchers.IO) { finder.find(page) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    emptyList()
                }
                imageCache[page] = found
                found
            } finally {
                busy = false
            }
        }
        // oxirgi çizilgan — eng yuqorida
        return list.lastOrNull { u in it.rect.l..it.rect.r && v in it.rect.t..it.rect.b }
    }

    fun startSelect(page: Int, u: Float, v: Float) {
        selJob?.cancel()
        crop = null
        selJob = viewModelScope.launch {
            val r = try {
                withContext(ed) {
                    val i = engine.charAt(page, u, v)
                    if (i < 0) null else engine.wordAt(page, i)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
            if (r == null) {
                anchor = null
                selection = null
                // Matn yöq: bosilgan joyda rasm bormi (Sumatra'dagi «Copy Image» kabi)?
                val img = imageAt(page, u, v)
                if (img != null) crop = CropSel(page, img.rect, img.pxWidth)
            } else {
                anchor = r
                anchorPage = page
                selection = Selection(page, r.first, page, r.last)
            }
        }
    }

    /** Sürişda: barmoq [page] sahifaning (u, v) nuqtasida. Sahifa boşlanç so'zdan oldin yoki keyin bölişi mümkin. */
    fun extendSelect(page: Int, u: Float, v: Float) {
        val a = anchor ?: return
        val ap = anchorPage
        selJob?.cancel()
        selJob = viewModelScope.launch {
            val i = try {
                withContext(ed) { engine.charAtOrEdge(page, u, v) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                -1
            }
            if (i >= 0) {
                selection = when {
                    page < ap || (page == ap && i < a.first) -> Selection(page, i, ap, a.last)
                    page > ap || i > a.last -> Selection(ap, a.first, page, i)
                    else -> Selection(ap, a.first, ap, a.last)
                }
            }
        }
    }

    private fun rangeOnPage(s: Selection, page: Int, n: Int): Pair<Int, Int> {
        val from = (if (page == s.startPage) s.startIdx else 0).coerceIn(0, n - 1)
        val to = (if (page == s.endPage) s.endIdx else n - 1).coerceIn(0, n - 1)
        return Pair(from, to)
    }

    private suspend fun rectsFor(s: Selection, page: Int): List<NRect> {
        if (page !in s.pages) return emptyList()
        return try {
            withContext(ed) {
                val n = engine.charCount(page)
                if (n <= 0) emptyList() else {
                    val (from, to) = rangeOnPage(s, page, n)
                    engine.rects(page, from, to)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            emptyList()
        }
    }

    /** Joriy tanlanmaning [page] sahifadagi to'rtburçaklari (sahifa körinişi çizadi). */
    suspend fun selectionRects(page: Int): List<NRect> {
        val s = selection ?: return emptyList()
        return rectsFor(s, page)
    }

    /** Sahifalardagi matn "\n" bilan ulanadi. Sahifa raqami va sarlavhalar tegilmaydi: nimaki PDF'da bölsa, şu qoladi. */
    private suspend fun selectionText(s: Selection): String = withContext(ed) {
        val sb = StringBuilder()
        for (p in s.pages) {
            val n = engine.charCount(p)
            if (n <= 0) continue
            val (from, to) = rangeOnPage(s, p, n)
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(engine.textRange(p, from, to))
        }
        sb.toString()
    }

    fun selectAllOnPage() {
        val s = selection ?: return
        val page = s.startPage
        viewModelScope.launch {
            val n = withContext(ed) { engine.charCount(page) }
            if (n > 0) {
                anchor = 0..(n - 1)
                anchorPage = page
                selection = Selection(page, 0, page, n - 1)
            }
        }
    }

    fun clearSelection() {
        selJob?.cancel()
        selection = null
        anchor = null
        crop = null
    }

    fun copySelection() {
        val s = selection ?: return
        viewModelScope.launch {
            try {
                val text = selectionText(s)
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PDF", text))
                message = "Matn nusxalandi (${text.length} belgi)"
                clearSelection()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Matn juda katta, nusxalab bölmadi"
            }
        }
    }

    fun shareSelection() {
        val s = selection ?: return
        viewModelScope.launch {
            try {
                val text = selectionText(s)
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                ctx.startActivity(Intent.createChooser(i, "Ulaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Matn juda katta, ulaşib bölmadi"
            }
        }
    }

    // ================================================================ tahrir

    fun highlightSelection() {
        val s = selection ?: return
        viewModelScope.launch {
            var added = 0
            for (p in s.pages) {
                val rs = rectsFor(s, p)
                if (rs.isNotEmpty()) {
                    highlights += Highlight(p, rs, 0xFFFFEB3B.toInt())
                    added++
                }
            }
            // bir tanlanma = bitta "ortga" qadami (hatto bir necha sahifada bölsa ham)
            if (added > 0) {
                undoStack.addLast('H' to added)
                dirty = true
            }
            clearSelection()
        }
    }

    fun addStroke(s: Stroke) {
        strokes += s
        undoStack.addLast('S' to 1)
        dirty = true
    }

    fun undo() {
        val (kind, n) = undoStack.removeLastOrNull() ?: return
        repeat(n) {
            when (kind) {
                'H' -> highlights.removeLastOrNull()
                'S' -> strokes.removeLastOrNull()
            }
        }
    }

    /** Kutilayotgan belgi va çizmalarni fayl nusxasiga yozadi va qayta oçadi. */
    private suspend fun commitEdits() {
        if (highlights.isEmpty() && strokes.isEmpty()) return
        val hs = highlights.toList()
        val ss = strokes.toList()
        transformWork { PdfEditor.applyEdits(work, tmp, password, hs, ss) }
        highlights.clear()
        strokes.clear()
        undoStack.clear()
    }

    private suspend fun transformWork(op: () -> Unit) {
        withContext(Dispatchers.IO) { op() }
        withContext(ed) { engine.close() }
        withContext(Dispatchers.IO) {
            if (!tmp.renameTo(work)) {
                tmp.copyTo(work, overwrite = true)
                tmp.delete()
            }
        }
        reload()
    }

    private fun pageOp(op: () -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                commitEdits()
                transformWork(op)
                dirty = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = e.message ?: "Amal bajarilmadi"
                runCatching { if (!engine.isOpen) reload() }
            } finally {
                busy = false
            }
        }
    }

    fun rotatePage(index: Int) = pageOp { PdfEditor.rotatePage(work, tmp, password, index, 90) }

    fun deletePage(index: Int) = pageOp { PdfEditor.deletePage(work, tmp, password, index) }

    fun saveTo(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                commitEdits()
                withContext(Dispatchers.IO) {
                    val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Yozib bölmadi")
                    out.use { o -> work.inputStream().use { it.copyTo(o, 64 * 1024) } }
                }
                dirty = false
                message = "Saqlandi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Saqlab bölmadi: ${e.message ?: ""}".trim()
            } finally {
                busy = false
            }
        }
    }

    fun suggestedSaveName(): String {
        val base = name.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "hujjat" }
        return "$base-tahrir.pdf"
    }

    // ================================================================ rasm nusxasi

    private suspend fun renderCropFile(sel: CropSel): File = withContext(ed) {
        val r: NRect = sel.rect
        // Rasm bölsa, asl piksel o'lçamida (ko'pi bilan 5000 px en); qo'lda tanlangan soha uçun ~1600 px
        val targetW = (sel.srcPxWidth ?: 1600).coerceIn(300, 5000)
        val s = engine.sizes[sel.page]
        var fullW = (targetW / max(r.width, 0.02f)).roundToInt().coerceIn(1200, 12000)
        // xotira: nusxa bitmap'i ~24 mln pikseldan oşmasin
        val area = (r.width * fullW).toDouble() * (r.height * fullW * s.h / s.w)
        if (area > 24_000_000.0) fullW = (fullW * Math.sqrt(24_000_000.0 / area)).roundToInt().coerceAtLeast(300)
        val fullH = (fullW * s.h / s.w).roundToInt().coerceAtLeast(1)
        val rect = Rect(
            (r.l * fullW).roundToInt().coerceIn(0, fullW - 1),
            (r.t * fullH).roundToInt().coerceIn(0, fullH - 1),
            (r.r * fullW).roundToInt().coerceIn(1, fullW),
            (r.b * fullH).roundToInt().coerceIn(1, fullH),
        )
        if (rect.width() < 1 || rect.height() < 1) error("Soha juda kiçik")
        val bmp = engine.render(sel.page, fullW, fullH, rect)
        val f = File(shareDir, "rasm_${System.currentTimeMillis()}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        f
    }

    private fun uriFor(f: File): Uri =
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)

    fun copyCropImage() {
        val sel = crop ?: return
        viewModelScope.launch {
            try {
                val f = renderCropFile(sel)
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newUri(ctx.contentResolver, "Rasm", uriFor(f)))
                message = "Rasm nusxalandi"
                crop = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Rasmni nusxalab bölmadi"
            }
        }
    }

    fun shareCropImage() {
        val sel = crop ?: return
        viewModelScope.launch {
            try {
                val f = renderCropFile(sel)
                val i = Intent(Intent.ACTION_SEND)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uriFor(f))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(
                    Intent.createChooser(i, "Ulaş")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
                crop = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Rasmni ulaşib bölmadi"
            }
        }
    }

    // ================================================================ qidiruv

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchJob?.cancel()
        searchOpen = false
        searching = false
        hits = emptyList()
        hitIndex = -1
    }

    fun search(query: String) {
        searchJob?.cancel()
        val q = query.trim()
        if (q.isEmpty()) {
            hits = emptyList()
            hitIndex = -1
            return
        }
        searchJob = viewModelScope.launch {
            searching = true
            try {
                val job = coroutineContext[Job]!!
                val res = withContext(ed) { engine.search(q) { job.isActive } }
                hits = res
                hitIndex = if (res.isEmpty()) -1 else 0
                if (res.isEmpty()) message = "Topilmadi" else jumpTo = res[0].page
            } finally {
                searching = false
            }
        }
    }

    fun nextHit(delta: Int) {
        if (hits.isEmpty()) return
        hitIndex = ((hitIndex + delta) % hits.size + hits.size) % hits.size
        jumpTo = hits[hitIndex].page
    }

    override fun onCleared() {
        runCatching { imageFinder?.close() }
        runCatching { engine.close() }
        engineThread.shutdown()
    }
}
