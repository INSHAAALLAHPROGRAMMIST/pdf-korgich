@file:OptIn(ExperimentalMaterial3Api::class)

package uz.pdfkorgich.ilova.ui.tools

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import uz.pdfkorgich.ilova.PdfController
import uz.pdfkorgich.ilova.ToolId
import uz.pdfkorgich.ilova.ToolPhase
import uz.pdfkorgich.ilova.ToolsController

/**
 * Asboblar qatlami: `PdfApp` ustida töliq ekran (PresentScreen kabi). Ichida ikki holat: röyxat va tanlangan asbob.
 * [onPick] — fayl tanlaş oynasi; [onSave] — natijani saqlaş oynasi (taklif nomi va turi bilan).
 */
@Composable
fun ToolHost(
    t: ToolsController,
    c: PdfController,
    onPick: () -> Unit,
    onSave: (name: String, mime: String) -> Unit,
) {
    if (!t.open) return

    val snack = remember { SnackbarHostState() }
    var showStop by rememberSaveable { mutableStateOf(false) }
    var showResultExit by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(t.message) {
        t.message?.let {
            snack.showSnackbar(it)
            t.message = null
        }
    }

    val goBack: () -> Unit = {
        when {
            t.phase == ToolPhase.Running -> showStop = true
            t.tool != null && t.phase == ToolPhase.Done && !t.resultKept -> showResultExit = true
            t.tool != null -> t.leaveTool()
            else -> t.close()
        }
    }

    BackHandler(enabled = true, onBack = goBack)

    val save: () -> Unit = {
        t.saveSuggestion()?.let { (name, mime) -> onSave(name, mime) }
    }

    if (t.cameraOpen) {
        BackHandler(enabled = true) { t.cameraOpen = false }
        CameraScreen(
            newFile = { t.cameraTarget() },
            onShot = { f ->
                t.cameraOpen = false
                t.ensureTool(ToolId.Scan)
                t.addUris(listOf(Uri.fromFile(f)))
            },
            onClose = { t.cameraOpen = false },
        )
        return
    }

    Surface(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(t.tool?.title ?: "Asboblar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = goBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Orqaga")
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snack) },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val id = t.tool
                if (id == null) {
                    ToolsScreen(t)
                } else {
                    ToolBody(t, c, id, onPick, save)
                }
                if (t.loading) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }

    if (t.tool != null && t.phase == ToolPhase.Setup) InputPasswordDialog(t)

    if (showStop) {
        AlertDialog(
            onDismissRequest = { showStop = false },
            title = { Text("Amal ketyapti") },
            text = { Text("Töxtatib çiqilsinmi?") },
            confirmButton = {
                TextButton(onClick = {
                    showStop = false
                    t.leaveTool()
                }) { Text("Töxtat va çiq") }
            },
            dismissButton = { TextButton(onClick = { showStop = false }) { Text("Davom et") } },
        )
    }

    if (showResultExit) {
        AlertDialog(
            onDismissRequest = { showResultExit = false },
            title = { Text("Natija saqlanmadi") },
            text = {
                Column {
                    Text("Çiqsangiz, tayyor fayl yöqoladi.")
                    TextButton(
                        onClick = {
                            showResultExit = false
                            t.leaveTool()
                        },
                        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
                    ) { Text("Saqlamay çiq", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showResultExit = false
                    save()
                }) { Text("Saqlaş") }
            },
            dismissButton = { TextButton(onClick = { showResultExit = false }) { Text("Bekor") } },
        )
    }
}

@Composable
private fun ToolBody(
    t: ToolsController,
    c: PdfController,
    id: ToolId,
    onPick: () -> Unit,
    onSave: () -> Unit,
) {
    when (t.phase) {
        ToolPhase.Setup -> ToolSetup(t, id, onPick)
        ToolPhase.Running -> ProgressPanel(id.title, t.progressDone, t.progressTotal) { t.cancel() }
        ToolPhase.Done -> {
            val single = t.results.singleOrNull()
            val canOpen = single != null && single.extension.equals("pdf", ignoreCase = true)
            ResultPanel(
                t = t,
                onOpen = if (canOpen && single != null) {
                    {
                        if (t.fromDocument && c.isOpen) {
                            c.adoptResult(single, null)
                        } else {
                            c.openUri(Uri.fromFile(single), single.name)
                        }
                        t.resultKept = true
                        // fayllar hujjat nusxalanguncha öçirilmasin
                        t.close(keepFiles = true)
                    }
                } else {
                    null
                },
                onSave = onSave,
            )
        }
        ToolPhase.Failed -> ErrorPanel(
            message = t.error ?: "Amal bajarilmadi. Qayta urining.",
            detail = t.errorDetail,
            onRetry = { t.retry() },
            onBack = { t.backToSetup() },
        )
    }
}
