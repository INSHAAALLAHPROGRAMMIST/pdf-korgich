package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
    Surface(
        tonalElevation = 3.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (!enabled && reason != null) {
                Text(
                    reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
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
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    if (total > 0) "$done / $total" else "Tayyorlanmoqda…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                val barModifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                if (total > 0) {
                    LinearProgressIndicator(progress = { (done.toFloat() / total).coerceIn(0f, 1f) }, modifier = barModifier)
                } else {
                    LinearProgressIndicator(modifier = barModifier)
                }
                Text(
                    "Ilovani yopmang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(top = 20.dp).heightIn(min = 48.dp),
        ) {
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                "Tayyor",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
        t.note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(t.results) { _, f ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            Formatter.formatShortFileSize(ctx, f.length()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onOpen != null) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text("Oç", style = MaterialTheme.typography.titleMedium) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpen != null) {
                    OutlinedButton(
                        onClick = onSave,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text("Saqlaş", textAlign = TextAlign.Center) }
                } else {
                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    ) { Text("Saqlaş", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
                }
                OutlinedButton(
                    onClick = { t.shareResults() },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = if (onOpen != null) 48.dp else 52.dp),
                ) { Text("Ulaş", textAlign = TextAlign.Center) }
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
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Assertive },
        )
        if (detail != null) {
            TextButton(onClick = { showDetail = !showDetail }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (showDetail) "Batafsilni yaşir" else "Batafsil")
            }
            if (showDetail) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Qayta urin", style = MaterialTheme.typography.titleMedium) }
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Sozlamaga qayt", textAlign = TextAlign.Center) }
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        t.inputs.forEachIndexed { i, f ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(f.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            }
        }
    }
}
