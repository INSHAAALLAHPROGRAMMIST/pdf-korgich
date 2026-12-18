package uz.pdfkorgich.ilova.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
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

/** Ko'rsatiladigan kiçik nusxa: ~2 mln piksel. */
private const val PREVIEW_PIXELS = 2_000_000L

/**
 * «Skaner» sozlamasi: rasmlar (galereya yoki fayldan) tanlanadi, har rasmda 4 burçak qö'lda belgilanadi, rejim
 * tanlanadi. Kamera bu versiyada ilovaning özida yöq: foydalanuvçi tizim kamerasida suratga olib, rasmni tanlaydi.
 */
@Composable
fun ScanSetup(t: ToolsController, onPick: () -> Unit) {
    val inputs = t.inputs
    if (inputs.isEmpty()) {
        SetupLayout("Skanerlaş", false, "Avval rasm tanlang", {}) {
            Text(
                "Hujjat suratini tanlang: burçaklarini belgilasangiz, ilova uni tekis, tuzatilgan sahifaga aylantiradi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            PickButton("Rasm qöş", onPick)
            ScanHint()
        }
        return
    }

    var cornerMap by rememberSaveable(stateSaver = CornerMapSaver) {
        mutableStateOf<Map<String, List<ScanPoint>>>(emptyMap())
    }
    var modeIndex by rememberSaveable { mutableStateOf(ScanMode.Gray.ordinal) }
    var current by rememberSaveable { mutableStateOf(0) }

    val total = inputs.size
    val cur = current.coerceIn(0, total - 1)
    val file = inputs[cur]
    val mode = ScanMode.entries[modeIndex.coerceIn(0, ScanMode.entries.size - 1)]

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
            "Har rasmda 4 burçakni hujjat burçaklariga suring.",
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
                        onCorners = { cornerMap = cornerMap + (path to it) },
                        modifier = Modifier.matchParentSize(),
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
                    onClick = { cornerMap = cornerMap + (path to ScanOp.DEFAULT_CORNERS) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Tiklash") }
                OutlinedButton(
                    onClick = { cornerMap = cornerMap + (path to ScanOp.FULL_CORNERS) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Butun rasm") }
            }
        } else if (ready) {
            Text("Rasm yuklanmoqda…", style = MaterialTheme.typography.bodyMedium)
        } else if (t.problems[path] != null) {
            Text(
                "«${file.label}» oçilmadi. Pastdagi röyxatdan olib taşlang.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Text("Rang", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in ScanMode.entries) {
                ModeButton(m.title, mode == m, { modeIndex = m.ordinal }, Modifier.weight(1f))
            }
        }

        Text("Rasmlar", style = MaterialTheme.typography.titleSmall)
        FileListEditor(t)
        PickButton("Rasm qöş", onPick)
        ScanHint()
    }
}

@Composable
private fun ScanHint() {
    Text(
        "Suratga olmoqçi bölsangiz: avval telefon kamerasida suratga oling, keyin «Rasm qöş» bilan tanlang.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ModeButton(text: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val m = modifier
        .heightIn(min = 48.dp)
        .semantics { selected = isSelected }
    val pad = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    if (isSelected) {
        Button(onClick = onClick, modifier = m, contentPadding = pad) {
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = m, contentPadding = pad) {
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}
