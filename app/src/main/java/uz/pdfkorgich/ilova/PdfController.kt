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
import uz.pdfkorgich.ilova.engine.CellRef
import uz.pdfkorgich.ilova.engine.CleanMode
import uz.pdfkorgich.ilova.engine.CropSel
import uz.pdfkorgich.ilova.engine.UzScript
import uz.pdfkorgich.ilova.engine.FileKind
import uz.pdfkorgich.ilova.engine.TableDoc
import uz.pdfkorgich.ilova.engine.TableReader
import uz.pdfkorgich.ilova.engine.TextPdf
import uz.pdfkorgich.ilova.engine.HandlePos
import uz.pdfkorgich.ilova.engine.Highlight
import uz.pdfkorgich.ilova.engine.ImageHit
import uz.pdfkorgich.ilova.engine.ImagePdf
import uz.pdfkorgich.ilova.engine.MarkdownPdf
import uz.pdfkorgich.ilova.engine.LinkHit
import uz.pdfkorgich.ilova.engine.OcrEngine
import uz.pdfkorgich.ilova.engine.OcrLayer
import uz.pdfkorgich.ilova.engine.OcrWord
import uz.pdfkorgich.ilova.engine.PageClean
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
    private val tableFile = File(workDir, "table.bin")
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

    /** Toza körinişi (faqat körsatişda, fayl özgarmaydi): soyani tekislab, kulrang yoki qora-oq qiladi. */
    var clean by mutableStateOf(CleanMode.Off)
        private set

    fun cycleClean() {
        clean = when (clean) {
            CleanMode.Off -> CleanMode.Gray
            CleanMode.Gray -> CleanMode.Bw
            CleanMode.Bw -> CleanMode.Off
        }
    }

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

    /** PDF (yoki PDF'ga aylantirilgan rasm/matn) oçiq. */
    val isOpen: Boolean get() = pageCount > 0

    // ---- jadval (CSV, XLSX, ODS): faqat öqiş, PDF dvigatelisiz
    var table by mutableStateOf<TableDoc?>(null)
        private set
    var tableSheet by mutableIntStateOf(0)
    var tableCell by mutableStateOf<CellRef?>(null)
    var tableHits by mutableStateOf<List<CellRef>>(emptyList())
        private set
    var tableHitIndex by mutableIntStateOf(-1)
        private set

    val hasDocument: Boolean get() = isOpen || table != null

    fun copyCell(ref: CellRef) {
        val text = table?.sheets?.getOrNull(ref.sheet)?.cell(ref.row, ref.col) ?: return
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Katak", text))
            message = "${ref.label} nusxalandi"
        } catch (e: Throwable) {
            message = "Matn juda katta, nusxalab bölmadi"
        }
    }

    private fun showHit(index: Int) {
        val ref = tableHits.getOrNull(index) ?: return
        tableHitIndex = index
        tableSheet = ref.sheet
        tableCell = ref
    }

    // ================================================================ oçiş

    // ---- oçilganlar tarixi
    private val recentStore = RecentStore(app)
    var recents by mutableStateOf(recentStore.list())
        private set
    private var currentUri: Uri? = null

    fun thumbFile(r: Recent): File = recentStore.thumbFile(r.id)

    fun removeRecent(r: Recent) {
        recents = recentStore.remove(r.id)
    }

    /** Birinçi sahifaning kiçik rasmi bilan tarixga yozadi. Xatosi tarixdan boşqa hech narsani buzmaydi. */
    private suspend fun recordRecent(source: File = work) {
        val uri = currentUri ?: return
        try {
            val id = recentStore.idFor(uri)
            val target = withContext(Dispatchers.IO) { recentStore.reopenTarget(uri, source) }
            val thumb = if (table != null) null else withContext(ed) {
                val s = engine.sizes.firstOrNull() ?: return@withContext null
                val w = 320
                engine.render(0, w, (w * s.h / s.w).roundToInt().coerceIn(1, 900))
            }
            if (thumb != null) {
                withContext(Dispatchers.IO) { recentStore.saveThumb(id, thumb) }
                thumb.recycle()
            }
            recents = recentStore.add(Recent(id, target, name, System.currentTimeMillis()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // tarix ixtiyoriy: xato bölsa, indamay o'tkazib yuboriladi
        }
    }

    /** Hujjatni yopib, oçilganlar röyxatiga qaytadi. */
    fun closeDocument(force: Boolean = false) {
        if (dirty && !force) {
            message = "Saqlanmagan özgarişlar bor: avval «Saqlaş»"
            return
        }
        viewModelScope.launch {
            withContext(ed) { engine.close() }
            resetForNewDocument()
            stopPresent()
            currentUri = null
            bitmaps.evictAll()
        }
    }

    fun openUri(uri: Uri, displayName: String? = null) {
        viewModelScope.launch {
            busy = true
            try {
                val loaded = withContext(Dispatchers.IO) { copyToWork(uri, displayName) }
                val doc = loaded.table
                if (doc != null) withContext(ed) { engine.close() }
                name = loaded.label
                currentUri = uri
                resetForNewDocument()
                if (doc != null) {
                    stopPresent()
                    bitmaps.evictAll()
                    table = doc
                    if (doc.sheets.any { it.truncated }) message = "Jadval juda katta: bir qismi körsatildi"
                    recordRecent(tableFile)
                } else {
                    tryLoad(null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Unsupported) {
                message = e.message
            } catch (e: Throwable) {
                message = "Faylni oçib bölmadi"
                // oçilmaydigan fayl tarixda qolmasin
                recents.firstOrNull { it.uri == uri.toString() }?.let { recents = recentStore.remove(it.id) }
            } finally {
                busy = false
            }
        }
    }

    private class Loaded(val label: String, val table: TableDoc?)

    /** Qöllab-quvvatlanmaydigan format: xabari foydalanuvçiga körsatiladi. */
    private class Unsupported(message: String) : Exception(message)

    /**
     * Faylni ichki papkaga ko'çiradi. Jadval bölsa öqib beradi (oçiq PDF'ga tegmaydi); rasm va matn PDF'ga
     * aylantirilib, PDF bilan bir xil [work] fayliga qö'yiladi.
     */
    private fun copyToWork(uri: Uri, displayName: String?): Loaded {
        val resolver = ctx.contentResolver
        val input = resolver.openInputStream(uri) ?: error("Fayl oçilmadi")
        input.use { src -> tmp.outputStream().use { out -> src.copyTo(out, 64 * 1024) } }
        var found: String? = null
        if (uri.scheme == "content") {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) found = c.getString(0)
                }
            }
        }
        val label = displayName ?: found ?: uri.lastPathSegment?.substringAfterLast('/') ?: "hujjat.pdf"
        val mime = if (uri.scheme == "content") runCatching { resolver.getType(uri) }.getOrNull() else null

        val kind = FileKind.detect(tmp, label, mime)
        when (kind) {
            FileKind.Office -> throw Unsupported("Word va PowerPoint fayllari oçilmaydi: WPS kabi ilovada oçing")
            FileKind.Legacy -> throw Unsupported("Eski (.xls, .doc) yoki parolli Office fayli oçilmaydi")
            FileKind.Csv, FileKind.Tsv, FileKind.Xlsx, FileKind.Ods -> {
                val doc = TableReader.read(tmp, kind)
                tmp.copyTo(tableFile, overwrite = true)
                tmp.delete()
                return Loaded(label, doc)
            }
            FileKind.Image, FileKind.Text, FileKind.Markdown -> {
                // PDF'ga aylantiriladi: keyin tanlaş, qidiriş, belgi (rasmda OCR ham) PDF kabi işlaydi
                val conv = File(workDir, "conv.pdf")
                if (kind == FileKind.Image) {
                    ImagePdf.convert(tmp, conv)
                } else if (kind == FileKind.Markdown) {
                    MarkdownPdf.convert(tmp, conv) { ctx.assets.open("fonts/NotoSans-Regular.ttf") }
                } else {
                    TextPdf.convert(tmp, conv) { ctx.assets.open("fonts/NotoSans-Regular.ttf") }
                }
                tmp.delete()
                if (!conv.renameTo(tmp)) {
                    conv.copyTo(tmp, overwrite = true)
                    conv.delete()
                }
            }
            FileKind.Pdf, FileKind.Unknown -> Unit
        }
        runCatching { engine.close() }
        if (!tmp.renameTo(work)) {
            tmp.copyTo(work, overwrite = true)
            tmp.delete()
        }
        return Loaded(label, null)
    }

    private fun resetForNewDocument() {
        selection = null
        crop = null
        anchor = null
        table = null
        tableSheet = 0
        tableCell = null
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
        passwordError = false
        closeAfterSave = false
    }

    fun submitPassword(pw: String) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                // dialog oçiq qoladi (yozilgan parol yöqolmasin): tryLoad özi yopadi yoki xato körsatadi
                passwordError = false
                tryLoad(pw)
            } finally {
                busy = false
            }
        }
    }

    fun cancelPassword() {
        needPassword = false
        passwordError = false
    }

    /** Oxirgi kiritilgan parol noto'ğri çiqdi: dialogda xato körsatiladi. */
    var passwordError by mutableStateOf(false)
        private set

    private suspend fun tryLoad(pw: String?) {
        try {
            withContext(ed) { engine.open(work, pw) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is PdfPasswordException || e.message?.contains("password", ignoreCase = true) == true) {
                needPassword = true
                // birinçi so'rov (parolsiz) xato emas; parol kiritilib, yana qabul qilinmasa, xato
                if (pw != null) passwordError = true
            } else {
                needPassword = false
                passwordError = false
                message = "Bu fayl PDF emas yoki buzilgan"
            }
            return
        }
        needPassword = false
        passwordError = false
        password = pw
        afterLoad()
        recordRecent()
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

    fun cachedBitmap(page: Int, w: Int): Bitmap? = bitmaps.get("$revision:${clean.ordinal}:$page:$w")

    suspend fun renderPage(page: Int, w: Int, h: Int): Bitmap? {
        val mode = clean
        val key = "$revision:${mode.ordinal}:$page:$w"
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
        val raw = try {
            withContext(ed) { engine.render(page, rw, rh) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return null
        }
        val bmp = if (mode == CleanMode.Off) {
            raw
        } else {
            // Leptonica ishi PDF dvigateli oqimini band qilmasin
            val cleaned = withContext(Dispatchers.Default) { PageClean.process(raw, mode) }
            if (cleaned !== raw) raw.recycle()
            cleaned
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
        zoom = z.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /** «Butun sahifa»: hujjat körinişi şu sahifani ekranga to'liq sig'diradi (DocumentView özi hisoblaydi). */
    var fitPageRequest by mutableStateOf<Int?>(null)

    companion object {
        /** 1 dan kiçik masştab: gorizontal telefonda va planşetda butun sahifa körinişi uçun. */
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 4f

        /** Bundan uzun matn Intent içida emas, .txt fayl qilib yuboriladi. */
        private const val MAX_SHARE_TEXT = 100_000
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
                message = "Bu havola turi qöllanmaydi"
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
                // matn sahifasini oçib bölmadi: jim o'tkazib yubormay, sababini körsatamiz (aks holda "rasm tanlandi" bölib qoladi)
                android.util.Log.w("pdfkorgich", "Matn sahifasi oçilmadi", e)
                message = "Matnni oqib bölmadi"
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

    // ---- tanlanma uçlaridagi tutqiçlar
    private var handleFixed: Pair<Int, Int>? = null

    /** Tutqiç joylari: tanlanmaning birinçi belgisining çap-past nuqtasi va so'nggi belgisining o'ng-past nuqtasi. */
    suspend fun selectionHandles(): Pair<HandlePos?, HandlePos?> {
        val s = selection ?: return Pair(null, null)
        return try {
            withContext(ed) {
                val a = engine.rects(s.startPage, s.startIdx, s.startIdx).firstOrNull()
                val b = engine.rects(s.endPage, s.endIdx, s.endIdx).lastOrNull()
                Pair(
                    a?.let { HandlePos(s.startPage, it.l, it.b) },
                    b?.let { HandlePos(s.endPage, it.r, it.b) },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Pair(null, null)
        }
    }

    /** Tutqiç tortişi boşlandi: [start] — boşidagi tutqiç; qarama-qarshi uç qotib turadi. */
    fun beginHandleDrag(start: Boolean) {
        val s = selection ?: return
        handleFixed = if (start) Pair(s.endPage, s.endIdx) else Pair(s.startPage, s.startIdx)
    }

    fun dragHandle(page: Int, u: Float, v: Float) {
        val fixed = handleFixed ?: return
        selJob?.cancel()
        selJob = viewModelScope.launch {
            val i = try {
                withContext(ed) { engine.charAtOrEdge(page, u, v) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                -1
            }
            if (i < 0) return@launch
            val movingFirst = page < fixed.first || (page == fixed.first && i <= fixed.second)
            selection = if (movingFirst) Selection(page, i, fixed.first, fixed.second)
            else Selection(fixed.first, fixed.second, page, i)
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

    // ================================================================ butun fayl va sahifa matnini ulaşiş

    /**
     * Oçiq PDF'ni boşqa ilovaga yuboradi. Hali saqlanmagan belgi va çizmalar nusxaga yoziladi;
     * hujjatning özi va «Ortga» tarixi özgarmaydi.
     */
    fun shareDocument() {
        if (!isOpen || busy || ocrProgress != null || cleanProgress != null) return
        val hs = highlights.toList()
        val ss = strokes.toList()
        viewModelScope.launch {
            busy = true
            try {
                val f = withContext(Dispatchers.IO) {
                    val out = File(shareDir, shareName("pdf"))
                    if (hs.isEmpty() && ss.isEmpty()) {
                        work.copyTo(out, overwrite = true)
                    } else {
                        PdfEditor.applyEdits(work, out, password, hs, ss)
                    }
                    out
                }
                shareFile(f, "application/pdf")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Faylni ulaşib bölmadi"
            } finally {
                busy = false
            }
        }
    }

    /** [from]..[to] sahifalar matnini yuboradi (masalan, Sinov ilovasida savol tuziş uçun). Sahifalar 0 dan. */
    /** [toNew] bölsa, matn yangi alifboga ö'giriladi (kirill va eski lotin). Faylning özi va OCR qatlami özgarmaydi. */
    fun shareText(from: Int, to: Int, toNew: Boolean = false) {
        if (!isOpen || busy) return
        val pages = from.coerceIn(0, pageCount - 1)..to.coerceIn(0, pageCount - 1)
        viewModelScope.launch {
            busy = true
            try {
                val text = withContext(ed) {
                    val sb = StringBuilder()
                    for (p in pages) {
                        val n = engine.charCount(p)
                        if (n <= 0) continue
                        val page = engine.textRange(p, 0, n - 1).trim()
                        if (page.isEmpty()) continue
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(page)
                    }
                    val raw = sb.toString()
                    if (toNew) UzScript.toNew(raw, oldLatin = !UzScript.looksNewUzbek(raw)) else raw
                }
                if (text.isBlank()) {
                    message = "Matn topilmadi. Skaner qilingan bölsa, avval «Matnni tani (OCR)»"
                } else if (text.length <= MAX_SHARE_TEXT) {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    ctx.startActivity(Intent.createChooser(i, "Ulaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    // Android uzun matnni ilovalar orasida uzata olmaydi: fayl qilib yuboriladi
                    val f = withContext(Dispatchers.IO) {
                        File(shareDir, shareName("txt")).apply { writeText(text) }
                    }
                    shareFile(f, "text/plain")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Matnni ulaşib bölmadi"
            } finally {
                busy = false
            }
        }
    }

    private fun shareName(extension: String): String {
        val base = name.substringBeforeLast('.', name)
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(60)
            .ifBlank { "hujjat" }
        return "$base.$extension"
    }

    private fun shareFile(f: File, type: String) {
        val uri = uriFor(f)
        val i = Intent(Intent.ACTION_SEND)
            .setType(type)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Ba'zi ilovalar ruxsatni faqat clipData orqali oladi
        i.clipData = ClipData.newRawUri(f.name, uri)
        ctx.startActivity(
            Intent.createChooser(i, "Ulaş")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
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
                // require(...) xabarlari (masalan, oxirgi sahifani öçirib bölmaydi) foydalanuvçi uçun yozilgan
                message = if (e is IllegalArgumentException) e.message ?: "Amal bajarilmadi" else "Amal bajarilmadi. Qayta urining."
                runCatching { if (!engine.isOpen) reload() }
            } finally {
                busy = false
            }
        }
    }

    /**
     * Oçiq hujjatni asboblarga beradi: kutilayotgan belgi va çizmalar yoziladi, hujjat nusxasi [dst] ga qö'yiladi.
     * Tayyor bölgach [done] hujjat paroli (yöq bölsa `null`) bilan çaqiriladi.
     */
    fun exportForTool(dst: File, done: (password: String?) -> Unit) {
        if (!isOpen || busy || ocrProgress != null || cleanProgress != null) return
        viewModelScope.launch {
            busy = true
            try {
                commitEdits()
                withContext(Dispatchers.IO) { work.copyTo(dst, overwrite = true) }
                done(password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Asboblarni oçib bölmadi"
                runCatching { if (!engine.isOpen) reload() }
            } finally {
                busy = false
            }
        }
    }

    /**
     * Asbob natijasini (PDF) oçiq hujjat örniga qöyadi: «Saqlaş» bosilgandagina faylga yoziladi.
     * [newPassword] — natijada parol bölsa (Parol qöyiş asbobi), keyingi oçişlar uçun.
     */
    fun adoptResult(result: File, newPassword: String?) {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) { result.copyTo(tmp, overwrite = true) }
                password = newPassword
                transformWork { }
                dirty = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Natijani oçib bölmadi"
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
                // «Saqlanmagan özgarişlar» dialogida «Saqlaş» bosilgan bölsa, saqlangach hujjat yopiladi
                if (closeAfterSave) {
                    closeAfterSave = false
                    closeDocument(force = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                closeAfterSave = false
                message = "Saqlab bölmadi. Boşqa joyga saqlab körin."
            } finally {
                busy = false
            }
        }
    }

    /**
     * Keyingi saqlaş tugagach hujjat yopilsin (çiqişda «Saqlaş» tanlanganda). Fayl tanlaş oynasi bekor qilinsa,
     * bayroq qoladi: har saqlaş so'rovi uni özi qaytadan belgilaydi (UI'da bitta joydan).
     */
    var closeAfterSave = false

    fun suggestedSaveName(): String {
        val base = name.substringBeforeLast('.', name).ifBlank { "hujjat" }
        return "$base-tahrir.pdf"
    }

    // ================================================================ taqdimot (ijro)

    var presenting by mutableStateOf(false)
        private set
    var presentPage by mutableIntStateOf(0)

    fun startPresent(page: Int) {
        if (!isOpen) return
        clearSelection()
        presentPage = page.coerceIn(0, pageCount - 1)
        presenting = true
    }

    fun stopPresent() {
        presenting = false
    }

    /** Hajm tugmalari, klikker va boşqa tashqi qurilmalar uçun. */
    fun presentStep(delta: Int) {
        presentPage = (presentPage + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    // ================================================================ OCR

    private val prefs = app.getSharedPreferences("korgich", Context.MODE_PRIVATE)
    private val ocr = OcrEngine(app)
    private var ocrJob: Job? = null
    @Volatile private var ocrStop = false

    /** (tayyor, jami) — OCR ketayotganda; aks holda null. */
    var ocrProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    val ocrLanguages: List<OcrEngine.Lang> get() = ocr.available()

    /** Oxirgi tanlangan tillar (mavjudlari ichidan); birinçi marta: o'zbek lotin. */
    fun savedOcrLangs(): Set<String> {
        val have = ocrLanguages.map { it.code }.toSet()
        val saved = prefs.getStringSet("ocr_langs", null).orEmpty().filter { it in have }.toSet()
        return saved.ifEmpty { setOf("uzb").filter { it in have }.toSet() }
    }

    /**
     * Sahifa(lar)ni OCR qiladi va tanilgan matnni PDF'ga körinmas qatlam qilib yozadi. Matni bor sahifalar
     * o'tkazib yuboriladi (qayta yozilmasin). [allPages] bölmasa, faqat [page].
     */
    fun startOcr(allPages: Boolean, page: Int, langs: List<String>) {
        if (!isOpen || ocrJob?.isActive == true) return
        if (langs.isEmpty()) {
            message = "Kamida bitta til tanlang"
            return
        }
        prefs.edit().putStringSet("ocr_langs", langs.toSet()).apply()
        ocrStop = false
        ocrJob = viewModelScope.launch {
            busy = true
            try {
                commitEdits()
                val targets = if (allPages) (0 until pageCount).toList() else listOf(page)
                // matni bor sahifada yöşirin qatlam ikki marta yozilmasin
                val todo = withContext(ed) { targets.filter { engine.pageText(it).trim().length < 20 } }
                if (todo.isEmpty()) {
                    message = if (allPages) "Hamma sahifada matn bor" else "Bu sahifada matn allaqaçon bor"
                    return@launch
                }
                val results = LinkedHashMap<Int, List<OcrWord>>()
                var dropped = 0
                ocrProgress = 0 to todo.size
                withContext(Dispatchers.Default) {
                    ocr.open(langs).use { session ->
                        for ((n, p) in todo.withIndex()) {
                            if (ocrStop) break
                            val bmp = withContext(ed) { renderForOcr(p) }
                            val words = try {
                                session.recognize(bmp)
                            } finally {
                                bmp.recycle()
                            }
                            dropped += session.dropped
                            if (words.isNotEmpty()) results[p] = words
                            ocrProgress = (n + 1) to todo.size
                        }
                    }
                }
                val stopped = ocrStop
                if (results.isEmpty()) {
                    message = if (stopped) "Töxtatildi" else
                        "Matn tanilmadi. Qölyozma OCR bilan tanilmaydi; bosma matn bölsa, boşqa til tanlab körin"
                } else {
                    ocrProgress = null
                    transformWork {
                        OcrLayer.apply(work, tmp, password, results) { ctx.assets.open("fonts/NotoSans-Regular.ttf") }
                    }
                    dirty = true
                    val wordCount = results.values.sumOf { it.size }
                    // tekşiruv: Pdfium yöşirin qatlamni haqiqatan oqiyaptimi va birinçi so'z ustiga bosiş matnni topadimi
                    val probe = withContext(ed) {
                        runCatching {
                            val p = results.keys.first()
                            val w = results.getValue(p).first().rect
                            val n = engine.charCount(p)
                            val hit = engine.charAt(p, (w.l + w.r) / 2f, (w.t + w.b) / 2f)
                            "Pdfium: $n belgi, bosiş=$hit"
                        }.getOrElse { "Pdfium xatosi: ${it.message ?: it.javaClass.simpleName}" }
                    }
                    // texnik tafsilot foydalanuvçiga körsatilmaydi: faqat jurnalga
                    android.util.Log.i("pdfkorgich", "OCR: $probe [${langs.joinToString("+")}]")
                    message = "$wordCount ta söz tanildi" + (if (dropped > 0) " ($dropped tasi işonçsiz: tashlandi)" else "") +
                        if (stopped) " (töxtatildi)" else ""
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("pdfkorgich", "OCR bajarilmadi", e)
                message = "OCR bajarilmadi. Qayta urining."
                runCatching { if (!engine.isOpen) reload() }
            } finally {
                ocrProgress = null
                busy = false
            }
        }
    }

    fun stopOcr() {
        ocrStop = true
    }

    /** ~300 dpi (uzun tomoni 4200 px dan oşmaydi): Tesseract uçun yetarli, xotira uçun xavfsiz. */
    private fun renderForOcr(p: Int): Bitmap {
        val s = engine.sizes[p]
        var k = 300f / 72f
        val longSide = max(s.w, s.h) * k
        if (longSide > 4200f) k *= 4200f / longSide
        val w = (s.w * k).roundToInt().coerceAtLeast(1)
        val h = (s.h * k).roundToInt().coerceAtLeast(1)
        return engine.render(p, w, h)
    }

    // ================================================================ toza nusxa

    @Volatile private var cleanStop = false

    /** Joriy sahifa tayyor bölgach tozalaş to'xtaydi; tayyor sahifalar saqlanadi. */
    fun stopClean() {
        cleanStop = true
    }

    /** (tayyor, jami) — «Toza nusxa» ketayotganda; aks holda null. */
    var cleanProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /**
     * Matnsiz (skan, surat) sahifalarni tozalab, faylga yozadi: soya tekislanadi, kulrang yoki qora-oq qilinadi.
     * Matni bor sahifalar tegilmaydi (ular rasmga aylanib sifatini yöqotmasin). [allPages] bölmasa, faqat [page].
     */
    fun startClean(allPages: Boolean, page: Int, mode: CleanMode) {
        if (!isOpen || busy || mode == CleanMode.Off) return
        cleanStop = false
        viewModelScope.launch {
            busy = true
            val dir = File(ctx.cacheDir, "clean").apply { mkdirs() }
            try {
                commitEdits()
                val targets = if (allPages) (0 until pageCount).toList() else listOf(page)
                val todo = withContext(ed) { targets.filter { engine.pageText(it).trim().length < 20 } }
                if (todo.isEmpty()) {
                    message = "Matnsiz (skan yoki surat) sahifa yöq: matnli sahifalar tegilmaydi"
                    return@launch
                }
                val files = LinkedHashMap<Int, File>()
                cleanProgress = 0 to todo.size
                withContext(Dispatchers.Default) {
                    for ((n, p) in todo.withIndex()) {
                        if (cleanStop) break
                        val raw = withContext(ed) { renderForClean(p) }
                        val out = PageClean.process(raw, mode) // xato bölsa raw özi qaytadi
                        val f = File(dir, "p$p.png")
                        f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        files[p] = f
                        if (out !== raw) out.recycle()
                        raw.recycle()
                        cleanProgress = (n + 1) to todo.size
                    }
                }
                cleanProgress = null
                val stopped = cleanStop
                if (files.isEmpty()) {
                    // birinçi sahifa tayyor bölmasdan to'xtatildi: fayl özgarmaydi
                    message = "Töxtatildi: hiç narsa özgarmadi"
                    return@launch
                }
                transformWork { PageClean.replacePages(work, tmp, password, files, mode) }
                dirty = true
                message = if (stopped) {
                    "Töxtatildi: ${files.size} sahifa tozalandi, qolganlari özgarmadi"
                } else {
                    "${files.size} sahifa tozalandi. Endi OCR qilsangiz, matn tozalangan rasmdan taniladi"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Tozalab bölmadi. Qayta urining."
                runCatching { if (!engine.isOpen) reload() }
            } finally {
                cleanProgress = null
                dir.listFiles()?.forEach { it.delete() }
                busy = false
            }
        }
    }

    /** ~200 dpi (uzun tomoni 3600 px dan oşmaydi): tozalangan sahifa faylga şu o'lçamda yoziladi. */
    private fun renderForClean(p: Int): Bitmap {
        val s = engine.sizes[p]
        var k = 200f / 72f
        val longSide = max(s.w, s.h) * k
        if (longSide > 3600f) k *= 3600f / longSide
        val w = (s.w * k).roundToInt().coerceAtLeast(1)
        val h = (s.h * k).roundToInt().coerceAtLeast(1)
        return engine.render(p, w, h)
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
        tableHits = emptyList()
        tableHitIndex = -1
    }

    fun search(query: String) {
        searchJob?.cancel()
        val q = query.trim()
        if (q.isEmpty()) {
            hits = emptyList()
            hitIndex = -1
            tableHits = emptyList()
            tableHitIndex = -1
            return
        }
        val doc = table
        if (doc != null) {
            searchJob = viewModelScope.launch {
                searching = true
                try {
                    val res = withContext(Dispatchers.Default) { doc.find(q) }
                    tableHits = res
                    tableHitIndex = -1
                    if (res.isEmpty()) message = "Topilmadi" else showHit(0)
                } finally {
                    searching = false
                }
            }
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
        if (table != null) {
            val n = tableHits.size
            if (n > 0) showHit(((tableHitIndex + delta) % n + n) % n)
            return
        }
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
