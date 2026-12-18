package uz.pdfkorgich.ilova.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.ScanDetect
import uz.pdfkorgich.ilova.engine.ops.ScanMode
import uz.pdfkorgich.ilova.engine.ops.ScanOp
import uz.pdfkorgich.ilova.engine.ops.ScanPage
import uz.pdfkorgich.ilova.engine.ops.ScanParams
import uz.pdfkorgich.ilova.engine.ops.ScanPoint

/** Ekran aylanganda burçaklar yöqolmasin: «fayl yo'li → 8 ta son» matni sifatida saqlanadi. */
private val CornerMapSaver = listSaver<Map<String, List<ScanPoint>>, String>(
    save = { map ->
        map.map { (key, pts) -> key + "|" + pts.joinToString(",") { "${it.x},${it.y}" } }
    },
    restore = { list ->
        val out = HashMap<String, List<ScanPoint>>()
        for (s in list) {
            val key = s.substringBeforeLast('|')
            val nums = s.substringAfterLast('|').split(',').mapNotNull { it.toFloatOrNull() }
            if (nums.size == 8) out[key] = nums.chunked(2).map { ScanPoint(it[0], it[1]) }
        }
        out
    },
)

/** Avto-burçak holati: rasm yö'llari to'plami (ekran aylanganda saqlanadi). */
private val PathSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

/** Ko'rsatiladigan kiçik nusxa: ~2 mln piksel. */
private const val PREVIEW_PIXELS = 2_000_000L

/** Avto-aniqlaş uçun o'qiladigan kiçik nusxa: ~0,5 mln piksel (keyin yana ~240 px eniga kiçraytiriladi). */
private const val DETECT_PIXELS = 500_000L

/** [file] rasmidan burçaklarni fon oqimida topadi; topilmasa yoki xato bölsa `null`. */
private suspend fun detectFor(file: java.io.File): List<ScanPoint>? = withContext(Dispatchers.Default) {
    try {
        val bmp = ScanOp.decode(file, DETECT_PIXELS)
        if (bmp == null) {
            null
        } else {
            try {
                ScanDetect.detectCorners(bmp)
            } finally {
                bmp.recycle()
            }
        }
    } catch (e: Throwable) {
        null
    }
}

/**
 * «Skaner» sozlamasi: rasmlar (galereya, fayl yoki kameradan) tanlanadi, har rasmda 4 burçak avtomatik topiladi va
 * kerak bölsa qö'lda tuzatiladi, rejim tanlanadi.
 */
@Composable
fun ScanSetup(t: ToolsController, onPick: () -> Unit) {
    val inputs = t.inputs
    if (inputs.isEmpty()) {
        SetupLayout("Skanerlaş", false, "Avval rasm tanlang", {}) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Hujjatni skanerlang",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Hujjat suratini tanlang yoki suratga oling: ilova qog'oz burçaklarini özi topadi, kerak bölsa siz tuzatasiz, so'ng u tekis sahifaga aylanadi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            PickRow(t, onPick, cameraFirst = true)
            ScanHint()
        }
        return
    }

    var cornerMap by rememberSaveable(stateSaver = CornerMapSaver) {
        mutableStateOf<Map<String, List<ScanPoint>>>(emptyMap())
    }
    var autoFound by rememberSaveable(stateSaver = PathSetSaver) { mutableStateOf<Set<String>>(emptySet()) }
    var autoMissed by rememberSaveable(stateSaver = PathSetSaver) { mutableStateOf<Set<String>>(emptySet()) }
    var detecting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var modeIndex by rememberSaveable { mutableStateOf(ScanMode.Gray.ordinal) }
    var current by rememberSaveable { mutableStateOf(0) }

    val total = inputs.size
    val cur = current.coerceIn(0, total - 1)
    val file = inputs[cur]
    val mode = ScanMode.entries[modeIndex.coerceIn(0, ScanMode.entries.size - 1)]

    // Yangi rasm: qö'lda tuzatilmagan (cornerMap'da yöq) bölsa, avto-burçak boşlang'iç qiymat bö'ladi.
    val readyPaths = inputs.filter { t.info[it.file.path]?.isImage == true }.map { it.file.path }
    LaunchedEffect(readyPaths) {
        for (f in inputs) {
            val p = f.file.path
            if (p !in readyPaths || cornerMap.containsKey(p)) continue
            val found = detectFor(f.file)
            if (cornerMap.containsKey(p)) continue // bu orada foydalanuvçi tuzatgan
            cornerMap = cornerMap + (p to (found ?: ScanOp.DEFAULT_CORNERS))
            if (found != null) autoFound = autoFound + p else autoMissed = autoMissed + p
        }
    }

    fun cornersOf(path: String): List<ScanPoint> = cornerMap[path] ?: ScanOp.DEFAULT_CORNERS
    fun validOf(path: String): Boolean = ScanOp.isValidQuad(cornersOf(path))

    val firstProblem = inputs.firstOrNull { t.problems[it.file.path] != null }
    val notImage = inputs.firstOrNull { t.info[it.file.path]?.isImage == false }
    val pending = inputs.any { t.info[it.file.path] == null && t.problems[it.file.path] == null }
    val badIndex = inputs.indexOfFirst { !validOf(it.file.path) }

    val reason: String? = when {
        firstProblem != null -> if (t.problems[firstProblem.file.path] == Problem.Broken) {
            "«${firstProblem.label}» oçilmadi. Olib taşlang"
        } else {
            "«${firstProblem.label}» rasm emas. Olib taşlang"
        }
        notImage != null -> "«${notImage.label}» rasm emas. Olib taşlang"
        pending -> "Fayllar tekşirilmoqda"
        badIndex >= 0 -> "${badIndex + 1}-rasmda burçaklar tartibi notöğri"
        else -> null
    }

    SetupLayout(
        startLabel = "Skanerlaş",
        startEnabled = reason == null,
        reason = reason,
        onStart = {
            val pages = inputs.mapIndexed { i, f -> ScanPage(i, cornersOf(f.file.path)) }
            t.run(ScanOp, ScanParams(pages, mode))
        },
    ) {
        Text(
            "Kerak bölsa, 4 burçakni hujjat burçaklariga suring.",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (total > 1) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                OutlinedButton(
                    onClick = { current = cur - 1 },
                    enabled = cur > 0,
                    modifier = Modifier
                        .width(56.dp)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Oldingi rasm" },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("‹") }
                Text(
                    "${cur + 1} / $total",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(96.dp),
                )
                OutlinedButton(
                    onClick = { current = cur + 1 },
                    enabled = cur < total - 1,
                    modifier = Modifier
                        .width(56.dp)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Keyingi rasm" },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("›") }
            }
        }

        val path = file.file.path
        val ready = t.info[path]?.isImage == true
        val bmp: Bitmap? by produceState<Bitmap?>(null, path, ready) {
            value = if (ready) withContext(Dispatchers.IO) { ScanOp.decode(file.file, PREVIEW_PIXELS) } else null
        }
        val shown = bmp
        if (shown != null) {
            val aspect = (shown.width.toFloat() / shown.height.toFloat()).coerceIn(0.2f, 5f)
            val corners = cornersOf(path)
            val valid = validOf(path)
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val w = minOf(maxWidth - CornerInset * 2, 440.dp * aspect)
                Box(Modifier.width(w + CornerInset * 2)) {
                    Box(
                        Modifier
                            .padding(CornerInset)
                            .width(w)
                            .aspectRatio(aspect)
                            .background(Color.White),
                    ) {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = "${cur + 1}-rasm: ${file.label}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                    CornerPicker(
                        corners = corners,
                        valid = valid,
                        onCorners = {
                            cornerMap = cornerMap + (path to it)
                            autoFound = autoFound - path
                            autoMissed = autoMissed - path
                        },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            val searching = detecting || !cornerMap.containsKey(path)
            if (searching || path in autoFound || path in autoMissed) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (searching) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        when {
                            searching -> "Qog'oz burçaklari qidirilmoqda…"
                            path in autoFound -> "Burçaklar avtomatik topildi, kerak bölsa tuzating"
                            else -> "Qog'oz topilmadi, burçaklarni qö'lda belgilang"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (!valid) {
                Text(
                    "Burçaklar tartibi notöğri",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val f = file.file
                        detecting = true
                        scope.launch {
                            val found = detectFor(f)
                            cornerMap = cornerMap + (path to (found ?: ScanOp.DEFAULT_CORNERS))
                            autoFound = if (found != null) autoFound + path else autoFound - path
                            autoMissed = if (found == null) autoMissed + path else autoMissed - path
                            detecting = false
                        }
                    },
                    enabled = !detecting,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) { Text(if (detecting) "Qidirilmoqda…" else "Avto-aniqla", textAlign = TextAlign.Center) }
                OutlinedButton(
                    onClick = {
                        cornerMap = cornerMap + (path to ScanOp.DEFAULT_CORNERS)
                        autoFound = autoFound - path
                        autoMissed = autoMissed - path
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) { Text("Tiklash", textAlign = TextAlign.Center) }
                OutlinedButton(
                    onClick = {
                        cornerMap = cornerMap + (path to ScanOp.FULL_CORNERS)
                        autoFound = autoFound - path
                        autoMissed = autoMissed - path
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) { Text("Butun rasm", textAlign = TextAlign.Center) }
            }
        } else if (ready) {
            LoadingRow("Rasm yuklanmoqda…")
        } else if (t.problems[path] != null) {
            Text(
                "«${file.label}» oçilmadi. Pastdagi röyxatdan olib taşlang.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (t.info[path] == null) {
            LoadingRow("Fayl tekşirilmoqda…")
        } else {
            Text(
                "«${file.label}» rasm emas. Pastdagi röyxatdan olib taşlang.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Text("Rang", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in ScanMode.entries) {
                ModeButton(m, mode == m, { modeIndex = m.ordinal }, Modifier.weight(1f))
            }
        }

        Text("Rasmlar", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        FileListEditor(t)
        PickRow(t, onPick)
        ScanHint()
    }
}

/** «Rasm qöş» va (kamera bölsa) «Suratga ol» tugmalari yonma-yon. [cameraFirst] bölsa, kamera asosiy (to'ldirilgan) tugma. */
@Composable
private fun PickRow(t: ToolsController, onPick: () -> Unit, cameraFirst: Boolean = false) {
    val camera = t.onCamera
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (camera != null && cameraFirst) {
            Button(
                onClick = { camera() },
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) { Text("Suratga ol", textAlign = TextAlign.Center) }
        }
        PickButton("Rasm qöş", onPick, Modifier.weight(1f))
        if (camera != null && !cameraFirst) {
            OutlinedButton(
                onClick = { camera() },
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) { Text("Suratga ol", textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ScanHint() {
    Text(
        "Suratni qog'ozga töğri, yorug'likda oling.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Rang rejimi tanlagiçi: kiçik namuna doirasi + nom; tanlangani brend rangida to'ldiriladi. */
@Composable
private fun ModeButton(mode: ScanMode, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val swatch: Brush = when (mode) {
        ScanMode.Color -> Brush.horizontalGradient(listOf(Color(0xFFE53935), Color(0xFFFFC107), Color(0xFF43A047), Color(0xFF1E88E5)))
        ScanMode.Gray -> Brush.horizontalGradient(listOf(Color(0xFFF2F2F2), Color(0xFF8A8A8A)))
        ScanMode.BlackWhite -> Brush.horizontalGradient(listOf(Color.White, Color.White, Color.Black, Color.Black))
    }
    Column(
        modifier
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(if (isSelected) scheme.primaryContainer else scheme.surfaceContainerLow)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) scheme.primary else scheme.outlineVariant,
                shape = shape,
            )
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(1.dp, scheme.outline, CircleShape),
        )
        Text(
            mode.title,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
        )
    }
}
