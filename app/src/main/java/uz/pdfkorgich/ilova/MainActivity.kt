package uz.pdfkorgich.ilova

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.core.content.FileProvider
import uz.pdfkorgich.ilova.ui.DarkColors
import uz.pdfkorgich.ilova.ui.LightColors
import uz.pdfkorgich.ilova.ui.PdfApp
import java.io.File

private val OPEN_TYPES = arrayOf(
    "application/pdf",
    "image/jpeg",
    "image/png",
    "text/*",
    "application/csv",
    "application/json",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.oasis.opendocument.spreadsheet",
    // ba'zi fayl menejerlari .csv faylni şu tur bilan beradi
    "application/vnd.ms-excel",
)

/** Asboblarga kiriş bölishi mumkin bölgan fayllar: PDF va rasmlar (jadval/matn asboblari özlari so'raydi). */
private val TOOL_INPUT_TYPES = arrayOf("application/pdf", "image/jpeg", "image/png")

class MainActivity : ComponentActivity() {
    private val vm: PdfController by viewModels()
    private val tools: ToolsController by viewModels()

    private val toolPickLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        tools.addUris(uris)
    }

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = tools.cameraPending
        tools.cameraPending = null
        getSharedPreferences("kamera", MODE_PRIVATE).edit().remove("kutilmoqda").apply()
        if (f != null && ok && f.length() > 0) {
            tools.ensureTool(ToolId.Scan)
            tools.addUris(listOf(Uri.fromFile(f)))
        } else if (f != null && !ok) {
            f.delete()
        } else if (f != null) {
            tools.message = "Surat saqlanmadi"
        }
    }

    private fun takePhoto() {
        val f = tools.cameraTarget()
        tools.cameraPending = f
        // Kamera oçiq payti tizim ilovani yopib yuborsa, natija qaytmaydi: yö'lni saqlab qöyamiz, keyingi oçilişda topamiz.
        getSharedPreferences("kamera", MODE_PRIVATE).edit().putString("kutilmoqda", f.path).commit()
        try {
            cameraLauncher.launch(FileProvider.getUriForFile(this, "$packageName.files", f))
        } catch (e: Exception) {
            tools.cameraPending = null
            tools.message = "Kamerani oçib bölmadi"
        }
    }

    private val toolSavePdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) tools.saveTo(uri)
    }
    private val toolSaveZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) tools.saveTo(uri)
    }
    private val toolSavePng = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) tools.saveTo(uri)
    }
    private val toolSaveJpg = registerForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if (uri != null) tools.saveTo(uri)
    }
    private val toolSaveAny = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) tools.saveTo(uri)
    }

    private val openLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // fayl keyinroq «oçilganlar»dan qayta oçilishi uçun doimiy ruxsat (bölmasa, nusxasi saqlanadi)
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.openUri(uri)
        }
    }

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.saveTo(uri)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        tools.cameraPending?.let { outState.putString("kamera", it.path) }
    }

    override fun onDestroy() {
        tools.onCamera = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tools.onCamera = { takePhoto() }
        savedInstanceState?.getString("kamera")?.let { if (tools.cameraPending == null) tools.cameraPending = File(it) }
        if (savedInstanceState == null) {
            handleIntent(intent)
            // Oldingi surat natijasi yö'qolgan bölsa (jarayon yopilgan): fayl bor bölsa, skanerga qö'shamiz.
            val prefs = getSharedPreferences("kamera", MODE_PRIVATE)
            val lost = prefs.getString("kutilmoqda", null)
            if (lost != null) {
                prefs.edit().remove("kutilmoqda").commit()
                val lf = File(lost)
                if (lf.exists() && lf.length() > 0) {
                    tools.ensureTool(ToolId.Scan)
                    tools.addUris(listOf(Uri.fromFile(lf)))
                    tools.message = "Oxirgi surat topildi va skanerga qö'shildi"
                } else {
                    lf.delete()
                }
            }
        }
        val crashFile = File(filesDir, App.CRASH_FILE)
        val lastCrash = runCatching { if (crashFile.exists()) crashFile.readText() else null }.getOrNull()
        setContent {
            AppTheme {
                var crash by remember { mutableStateOf(lastCrash) }
                val clipboard = LocalClipboardManager.current
                if (crash != null) {
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("Ilova oxirgi marta xato bilan yopilgan") },
                        text = {
                            Text(
                                crash.orEmpty().take(1500),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(crash.orEmpty()))
                            }) { Text("Nusxa olish") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                runCatching { crashFile.delete() }
                                crash = null
                            }) { Text("Yopish") }
                        },
                    )
                }
                PdfApp(
                    c = vm,
                    onOpen = { openLauncher.launch(OPEN_TYPES) },
                    onSaveAs = { suggested -> saveLauncher.launch(suggested) },
                    tools = tools,
                    onPickToolInputs = { toolPickLauncher.launch(if (tools.tool == ToolId.SheetToPdf) arrayOf("*/*") else TOOL_INPUT_TYPES) },
                    onSaveToolResult = { name, mime ->
                        when (mime) {
                            "application/pdf" -> toolSavePdf.launch(name)
                            "application/zip" -> toolSaveZip.launch(name)
                            "image/png" -> toolSavePng.launch(name)
                            "image/jpeg" -> toolSaveJpg.launch(name)
                            else -> toolSaveAny.launch(name)
                        }
                    },
                )
            }
        }
    }

    /** Taqdimot paytida hajm tugmalari, PageUp/PageDown va strelkalar (klikker) sahifani almaştiradi. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (vm.presenting) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER -> {
                    vm.presentStep(1)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_UP -> {
                    vm.presentStep(-1)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) i.data?.let {
            runCatching { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.openUri(it)
        }
    }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
