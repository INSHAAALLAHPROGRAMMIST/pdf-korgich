package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController

/** Uzoq amal ketayotganda ekran öçmasin (çiqib ketganda yoki tugaganda avtomatik qaytariladi). */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** Pastki yopişqoq «Boşla» paneli. Tugma öçiq bölsa, sababi tepasida yoziladi (jim öçiq tugma yöq). */
@Composable
fun StartBar(label: String, enabled: Boolean, reason: String?, onClick: () -> Unit) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (!enabled && reason != null) {
                Text(
                    reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(label)
            }
        }
    }
}

@Composable
fun ProgressPanel(title: String, done: Int, total: Int, onCancel: () -> Unit) {
    KeepScreenOn()
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            if (total > 0) "$done / $total" else "Tayyorlanmoqda…",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .padding(top = 8.dp, bottom = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (total > 0) {
            LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            "Ilovani yopmang.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        TextButton(onClick = onCancel, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
            Text("Töxtat")
        }
    }
}

/** [onOpen] `null` bölsa, «Oç» tugmasi körsatilmaydi (natija PDF emas yoki bir necha fayl). */
@Composable
fun ResultPanel(t: ToolsController, onOpen: (() -> Unit)?, onSave: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Text("Tayyor", style = MaterialTheme.typography.titleLarge)
        t.note?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
        LazyColumn(Modifier.weight(1f).padding(top = 12.dp)) {
            itemsIndexed(t.results) { _, f ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        Formatter.formatShortFileSize(ctx, f.length()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider()
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onOpen != null) {
                Button(onClick = onOpen, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Oç") }
            }
            OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Saqlaş") }
            OutlinedButton(onClick = { t.shareResults() }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text("Ulaş")
            }
        }
        TextButton(
            onClick = { t.backToSetup() },
            modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
        ) { Text("Sozlamaga qayt") }
    }
}

@Composable
fun ErrorPanel(message: String, detail: String?, onRetry: () -> Unit, onBack: () -> Unit) {
    var showDetail by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(message, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        if (detail != null) {
            TextButton(onClick = { showDetail = !showDetail }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (showDetail) "Batafsilni yaşir" else "Batafsil")
            }
            if (showDetail) {
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text("Qayta urin") }
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("Sozlamaga qayt") }
        }
    }
}

/**
 * Kiriş fayllar röyxati: tartibni «yuqoriga / pastga» tugmalari bilan özgartiradi (surişga muqobil, TalkBack uçun
 * ham qulay), fayl «×» bilan olib taşlanadi.
 */
@Composable
fun FileListEditor(t: ToolsController, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Column(modifier) {
        t.inputs.forEachIndexed { i, f ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(f.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val problem = t.problems[f.file.path]
                    val pages = t.info[f.file.path]
                    Text(
                        when {
                            problem == Problem.Broken -> "Oçilmadi"
                            problem != null -> "Parol kerak"
                            pages == null -> Formatter.formatShortFileSize(ctx, f.file.length())
                            pages.isImage -> "Rasm, " + Formatter.formatShortFileSize(ctx, f.file.length())
                            else -> "${pages.pages} sahifa, " + Formatter.formatShortFileSize(ctx, f.file.length())
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (problem == Problem.Broken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { t.moveInput(i, -1) }, enabled = i > 0) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Yuqoriga siljit: ${f.label}")
                }
                IconButton(onClick = { t.moveInput(i, 1) }, enabled = i < t.inputs.size - 1) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Pastga siljit: ${f.label}")
                }
                IconButton(onClick = { t.removeInput(i) }) {
                    Icon(Icons.Default.Close, contentDescription = "Olib taşla: ${f.label}")
                }
            }
            HorizontalDivider()
        }
    }
}
