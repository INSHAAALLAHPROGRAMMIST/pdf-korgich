package uz.pdfkorgich.ilova

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.OpFiles
import uz.pdfkorgich.ilova.engine.ops.PdfOp
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.File
import java.io.IOException

enum class ToolPhase { Setup, Running, Done, Failed }

/**
 * «Asboblar» qatlamining holati. [PdfController] (oçiq hujjat) bilan bog'lanmagan: ikkalasini Compose qatlami
 * ulaydi. Asboblar asl fayllarga yozmaydi: kiriş ichki nusxadan oqiladi, natija `cacheDir/tools/out` ga yoziladi.
 */
class ToolsController(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication<Application>()
    private val files = OpFiles(File(app.cacheDir, "tools"))

    /** Asboblar qatlami körinib turibdimi. */
    var open by mutableStateOf(false)
        private set

    /** Tanlangan asbob; `null` — asboblar röyxati. */
    var tool by mutableStateOf<ToolId?>(null)
        private set

    var phase by mutableStateOf(ToolPhase.Setup)
        private set

    val inputs = mutableStateListOf<OpFile>()

    /** Fayllar nusxalanayotgan paytda `true`. */
    var loading by mutableStateOf(false)
        private set

    var progressDone by mutableIntStateOf(0)
        private set
    var progressTotal by mutableIntStateOf(0)
        private set

    var results by mutableStateOf<List<File>>(emptyList())
        private set
    var note by mutableStateOf<String?>(null)
        private set

    var error by mutableStateOf<String?>(null)
        private set
    var errorDetail by mutableStateOf<String?>(null)
        private set

    /** Foydalanuvçi natijani «Saqlaş», «Ulaş» yoki «Oç» bilan olgan. */
    var resultKept by mutableStateOf(false)

    /** Snackbar xabari (bir marta körsatiladi). */
    var message by mutableStateOf<String?>(null)

    /** Oçiq hujjatdan kelgan kiriş (bölsa): röyxatga qaytganda ham saqlanadi. */
    private var docInput: OpFile? = null

    val fromDocument: Boolean get() = docInput != null

    private var job: Job? = null
    private var sink: Sink? = null

    init {
        // oldingi ish qoldiqlari
        viewModelScope.launch(Dispatchers.IO) { files.cleanAll() }
    }

    // ---------------------------------------------------------------- kirish va çiqiş

    /** Asboblar röyxatini oçadi (hujjatsiz). */
    fun show() {
        stopRun()
        docInput = null
        inputs.clear()
        resetResult()
        tool = null
        open = true
        viewModelScope.launch(Dispatchers.IO) { files.cleanAll() }
    }

    /** Asboblar röyxatini oçiq hujjat bilan oçadi: [doc] birinçi kiriş bölib qöyiladi. */
    fun showWithDocument(doc: OpFile) {
        stopRun()
        docInput = doc
        inputs.clear()
        inputs.add(doc)
        resetResult()
        tool = null
        open = true
    }

    fun choose(id: ToolId) {
        if (!id.implemented) return
        resetResult()
        tool = id
    }

    /** Asbobdan röyxatga qaytadi. */
    fun leaveTool() {
        stopRun()
        resetResult()
        inputs.clear()
        docInput?.let { inputs.add(it) }
        tool = null
        viewModelScope.launch(Dispatchers.IO) { files.cleanOut() }
    }

    /**
     * Asboblar qatlamini yopadi. [keepFiles] — natija fayllari hozir boşqa joyga nusxalanyapti (masalan,
     * hujjat bölib oçilyapti): öçirilmaydi, keyingi `show()` yoki ilova boşlanişida tozalanadi.
     */
    fun close(keepFiles: Boolean = false) {
        stopRun()
        resetResult()
        inputs.clear()
        docInput = null
        tool = null
        open = false
        if (!keepFiles) viewModelScope.launch(Dispatchers.IO) { files.cleanAll() }
    }

    private fun resetResult() {
        phase = ToolPhase.Setup
        results = emptyList()
        note = null
        error = null
        errorDetail = null
        resultKept = false
        progressDone = 0
        progressTotal = 0
    }

    /** Natija ekranidan sozlamaga qaytadi (kirişlar saqlanadi). */
    fun backToSetup() {
        resetResult()
        viewModelScope.launch(Dispatchers.IO) { files.cleanOut() }
    }

    // ---------------------------------------------------------------- kiriş fayllar

    /** Oçiq hujjatning nusxasi uçun joy (kiriş papkasida). */
    fun newInputFile(label: String): File = files.newInFile(inputs.size, label)

    /** Tanlangan fayllar ichki papkaga nusxalanadi (URI'ni ushlab turmaymiz). */
    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            loading = true
            try {
                val added = withContext(Dispatchers.IO) {
                    var next = inputs.size
                    val list = ArrayList<OpFile>()
                    for (u in uris) {
                        val label = labelOf(u)
                        val dst = files.newInFile(next++, label)
                        val input = ctx.contentResolver.openInputStream(u) ?: throw IOException("oçilmadi")
                        input.use { src -> dst.outputStream().use { out -> src.copyTo(out, 64 * 1024) } }
                        list.add(OpFile(dst, label))
                    }
                    list
                }
                inputs.addAll(added)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Faylni oçib bölmadi"
            } finally {
                loading = false
            }
        }
    }

    private fun labelOf(uri: Uri): String {
        var name: String? = null
        if (uri.scheme == "content") {
            runCatching {
                ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0)
                }
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "fayl"
    }

    fun removeInput(index: Int) {
        if (index in inputs.indices) inputs.removeAt(index)
    }

    fun moveInput(index: Int, delta: Int) {
        val to = index + delta
        if (index !in inputs.indices || to !in inputs.indices) return
        val item = inputs.removeAt(index)
        inputs.add(to, item)
    }

    /** Fayl parolini almaştiradi (parol dialogidan keyin). Parol faqat xotirada. */
    fun setInputPassword(index: Int, password: String) {
        val f = inputs.getOrNull(index) ?: return
        inputs[index] = f.copy(password = password)
    }

    // ---------------------------------------------------------------- ishga tuşiriş

    private class Sink : ProgressSink {
        @Volatile
        var stop = false
        var onStep: (Int, Int) -> Unit = { _, _ -> }
        override val cancelled: Boolean get() = stop
        override fun step(done: Int, total: Int) = onStep(done, total)
    }

    private var lastRun: (() -> Unit)? = null

    /** Xatodan keyin oxirgi amalni o'sha sozlamalar bilan qayta ishga tuşiradi. */
    fun retry() {
        if (phase == ToolPhase.Failed) lastRun?.invoke()
    }

    /** [op] ni hozirgi kirişlar va [params] bilan ishga tuşiradi. */
    fun <P> run(op: PdfOp<P>, params: P) {
        if (phase == ToolPhase.Running) return
        lastRun = { run(op, params) }
        val list = inputs.toList()
        val s = Sink()
        s.onStep = { d, t ->
            progressDone = d
            progressTotal = t
        }
        sink = s
        error = null
        errorDetail = null
        progressDone = 0
        progressTotal = 0
        phase = ToolPhase.Running
        job = viewModelScope.launch {
            try {
                val out = withContext(Dispatchers.IO) {
                    files.cleanOut()
                    files.cleanTmp()
                    val octx = OpContext(
                        tmpDir = files.tmpDir,
                        font = { ctx.assets.open("fonts/NotoSans-Regular.ttf") },
                        renderer = null,
                    )
                    try {
                        op.run(list, params, files.outDir, octx, s)
                    } finally {
                        files.cleanTmp()
                    }
                }
                results = out.files
                note = out.note
                resultKept = false
                phase = ToolPhase.Done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (e === OpFail.Cancelled) {
                    message = "Töxtatildi: hiç narsa özgarmadi"
                    phase = ToolPhase.Setup
                } else {
                    error = describe(e)
                    errorDetail = e.toString().take(400)
                    phase = ToolPhase.Failed
                }
                withContext(Dispatchers.IO) { files.cleanOut() }
            }
        }
    }

    /** «Töxtat»: amal keyingi sahifa/fayl oralig'ida to'xtaydi. */
    fun cancel() {
        sink?.stop = true
    }

    private fun stopRun() {
        sink?.stop = true
        job?.cancel()
        job = null
        sink = null
    }

    private fun describe(e: Throwable): String = when {
        e is OpFail -> e.message ?: "Amal bajarilmadi. Qayta urining."
        e is OutOfMemoryError -> "Xotira yetmadi. Sahifalar sonini kamaytiring yoki aniqlikni pasaytiring."
        e is IOException && e.message?.contains("ENOSPC") == true ->
            "Telefonda joy yetmadi. Keraksiz fayllarni öçirib, qayta urining."
        else -> "Amal bajarilmadi. Qayta urining."
    }

    // ---------------------------------------------------------------- natija

    /** Saqlaş uçun taklif etiladigan nom va tur (bir fayl bölsa özi, köp bölsa ZIP). */
    fun saveSuggestion(): Pair<String, String>? {
        val list = results
        if (list.isEmpty()) return null
        return if (list.size == 1) list[0].name to mimeOf(list[0]) else "natija.zip" to "application/zip"
    }

    /** Natijani foydalanuvçi tanlagan [uri] ga yozadi. */
    fun saveTo(uri: Uri) {
        val list = results
        if (list.isEmpty()) return
        viewModelScope.launch {
            loading = true
            try {
                withContext(Dispatchers.IO) {
                    val src = if (list.size == 1) list[0] else zipOfResults(list)
                    val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("yozilmadi")
                    out.use { o -> src.inputStream().use { it.copyTo(o, 64 * 1024) } }
                }
                resultKept = true
                message = "Saqlandi"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Saqlab bölmadi. Boşqa joyga saqlab körin."
            } finally {
                loading = false
            }
        }
    }

    fun shareResults() {
        val list = results
        if (list.isEmpty()) return
        viewModelScope.launch {
            try {
                val f = withContext(Dispatchers.IO) { if (list.size == 1) list[0] else zipOfResults(list) }
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                val i = Intent(Intent.ACTION_SEND)
                    .setType(mimeOf(f))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                i.clipData = ClipData.newRawUri(f.name, uri)
                ctx.startActivity(
                    Intent.createChooser(i, "Ulaş")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
                resultKept = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                message = "Faylni ulaşib bölmadi"
            }
        }
    }

    private fun zipOfResults(list: List<File>): File {
        val dst = File(files.outDir, "natija.zip")
        OpFiles.zip(list, dst)
        return dst
    }

    private fun mimeOf(f: File): String = when (f.extension.lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "zip" -> "application/zip"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    override fun onCleared() {
        stopRun()
        super.onCleared()
    }
}
