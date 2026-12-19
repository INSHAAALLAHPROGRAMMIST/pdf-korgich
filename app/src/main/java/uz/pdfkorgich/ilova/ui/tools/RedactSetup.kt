package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.RedactArea
import uz.pdfkorgich.ilova.engine.ops.RedactOp
import uz.pdfkorgich.ilova.engine.ops.RedactParams
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Yangi joyning eng kiçik tomoni (sahifa ulüşi): tasodifiy bosiş joy bölib qolmasin. */
private const val MIN_SIDE = 0.015f

private val AreasSaver = listSaver<List<RedactArea>, Float>(
    save = { list -> list.flatMap { listOf(it.page.toFloat(), it.rect.l, it.rect.t, it.rect.r, it.rect.b) } },
    restore = { f -> f.chunked(5).map { RedactArea(it[0].roundToInt(), NRect(it[1], it[2], it[3], it[4])) } },
)

private fun percent(x: Float): Int = (x * 100f).roundToInt()

/**
 * «Qoraytiriş» sozlamasi: sahifa rasmi üstida surib to'rtburçak çiziladi, har biri röyxatda «×» bilan öçiriladi.
 * Belgilangan sahifalar rasmga aylantiriladi (matn qolmaydi), şuning uçun bosişdan oldin tasdiq dialogi çiqadi.
 */
@Composable
fun RedactSetup(t: ToolsController, onPick: () -> Unit) {
    val file: OpFile? = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Qoraytir", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val key = file.file.path
    val info = t.info[key]
    val problem = t.problems[key]
    val total = info?.pages ?: 0

    var areas by rememberSaveable(key, stateSaver = AreasSaver) { mutableStateOf(emptyList<RedactArea>()) }
    var page by rememberSaveable(key) { mutableStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var understood by remember { mutableStateOf(false) }
    var scrubInfo by remember { mutableStateOf(true) }

    val pageNow = if (total > 0) page.coerceIn(0, total - 1) else 0
    val pagesCount = areas.map { it.page }.distinct().size

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF qoraytiriladi"
        t.inputs.size > 1 -> "Faqat bitta PDF kerak"
        areas.isEmpty() -> "Qoraytiriladigan joyni sahifada surib belgilang"
        else -> null
    }

    SetupLayout(
        startLabel = "Qoraytir",
        startEnabled = reason == null,
        reason = reason,
        onStart = {
            understood = false
            confirm = true
        },
    ) {
        if (t.inputs.size > 1) {
            FileListEditor(t)
        } else {
            Text(file.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        if (info != null && !info.isImage && total > 0) {
            Text(
                "Qoraytiriladigan joyni sahifada surib belgilang.",
                style = MaterialTheme.typography.bodyMedium,
            )

            if (total > 1) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = { page = pageNow - 1 },
                        enabled = pageNow > 0,
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Oldingi sahifa" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("‹") }
                    Text(
                        "${pageNow + 1} / $total",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 96.dp).padding(horizontal = 4.dp),
                    )
                    OutlinedButton(
                        onClick = { page = pageNow + 1 },
                        enabled = pageNow < total - 1,
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Keyingi sahifa" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("›") }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val size = info.sizes.getOrNull(pageNow)
                val aspect = if (size != null && size.h > 0f) (size.w / size.h).coerceIn(0.2f, 5f) else 0.707f
                val w = minOf(maxWidth, 460.dp * aspect)
                Box(Modifier.width(w)) {
                    PageThumb(t, file, pageNow, w, description = "${pageNow + 1}-sahifa")
                    AreaDrawer(
                        existing = areas.filter { it.page == pageNow }.map { it.rect },
                        onNew = { r -> areas = areas + RedactArea(pageNow, r) },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }

            Text(
                if (areas.isEmpty()) "Joy belgilanmagan" else "${areas.size} joy, $pagesCount sahifa",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )

            if (areas.isNotEmpty()) {
                Column(Modifier.fillMaxWidth()) {
                    areas.forEachIndexed { i, a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${a.page + 1}-sahifa: ${percent(a.rect.width)}% × ${percent(a.rect.height)}%",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { page = a.page },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Körsat") }
                            IconButton(onClick = { areas = areas.filterIndexed { j, _ -> j != i } }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Öçir: ${a.page + 1}-sahifadagi ${i + 1}-joy",
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
                OutlinedButton(
                    onClick = { areas = emptyList() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Hammasini öçir") }
            }

            Text(
                "Qoraytirilgan sahifalar rasmga aylanadi: matn tanlanmaydi va qidirilmaydi. " +
                    "Natija yangi fayl bölib saqlanadi, asli özgarmaydi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (t.inputs.size <= 1 && problem == null && info == null) {
            Text(
                "Fayl tekşirilmoqda…",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (t.inputs.size <= 1 && info?.isImage == true) {
            TextButton(
                onClick = {
                    t.removeInput(0)
                    onPick()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Boşqa fayl tanla") }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Qoraytiriş qaytmaydi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Qoraytirilgan sahifalar rasmga aylanadi: matn qidirib bölmaydi. " +
                            "Bu qaytarilmaydi — natija yangi fayl bölib saqlanadi, asli özgarmaydi.",
                    )
                    Text(
                        "Qoraytirilgan sahifalardagi forma maydonlari va ularga olib boruvçi mundarija bandlari ham " +
                            "öçiriladi. Natija qayta tekşiriladi: matn qolgan bölsa, fayl berilmaydi.",
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = scrubInfo, role = Role.Checkbox, onValueChange = { scrubInfo = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = scrubInfo, onCheckedChange = null)
                        Text("Fayl xossalarini (muallif, sarlavha) ham tozala", modifier = Modifier.padding(start = 8.dp))
                    }
                    Text("Qolgan sahifalar özgarmaydi. Ulaşişdan oldin natijani körib çiqing.")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = understood, role = Role.Checkbox, onValueChange = { understood = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = understood, onCheckedChange = null)
                        Text("Tuşundim", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = false
                        t.run(RedactOp, RedactParams(areas, scrubDocumentInfo = scrubInfo))
                    },
                    enabled = understood,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Qoraytir") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Bekor") }
            },
        )
    }
}

/**
 * Sahifa rasmi üstida surib yangi to'rtburçak çizadi. Koordinatalar 0..1 (köringan sahifaga nisbatan). Mavjud joylar
 * yarim şaffof qora va çizilgan çegara bilan körsatiladi (matn körinib turadi: tekşirişga yordam).
 */
@Composable
private fun AreaDrawer(existing: List<NRect>, onNew: (NRect) -> Unit, modifier: Modifier = Modifier) {
    val add by rememberUpdatedState(onNew)
    var live by remember { mutableStateOf<NRect?>(null) }
    val fill = Color.Black.copy(alpha = 0.45f)
    // Sahifa rasmi har doim oq: çegara tun rejimida ham körinishi uçun qattiq rang.
    val line = Color(0xFFC2372D)
    val description = "Qoraytiriş maydoni. Sahifada surib joy belgilang. Belgilangan joylar: ${existing.size}."

    Box(
        modifier
            .semantics {
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction("Butun sahifani qoraytir") { add(NRect(0f, 0f, 1f, 1f)); true },
                    CustomAccessibilityAction("Sahifaning tepa yarmini qoraytir") { add(NRect(0f, 0f, 1f, 0.5f)); true },
                    CustomAccessibilityAction("Sahifaning past yarmini qoraytir") { add(NRect(0f, 0.5f, 1f, 1f)); true },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val u0 = (down.position.x / w).coerceIn(0f, 1f)
                    val v0 = (down.position.y / h).coerceIn(0f, 1f)
                    down.consume()
                    var cur = NRect(u0, v0, u0, v0)
                    drag(down.id) { ch ->
                        val u = (ch.position.x / w).coerceIn(0f, 1f)
                        val v = (ch.position.y / h).coerceIn(0f, 1f)
                        cur = NRect(min(u0, u), min(v0, v), max(u0, u), max(v0, v))
                        live = cur
                        ch.consume()
                    }
                    live = null
                    if (abs(cur.width) >= MIN_SIDE && abs(cur.height) >= MIN_SIDE) add(cur)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            for (r in existing) {
                drawRect(fill, Offset(r.l * w, r.t * h), Size(r.width * w, r.height * h))
                drawRect(
                    line,
                    Offset(r.l * w, r.t * h),
                    Size(r.width * w, r.height * h),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            live?.let { r ->
                drawRect(fill, Offset(r.l * w, r.t * h), Size(r.width * w, r.height * h))
                drawRect(
                    line,
                    Offset(r.l * w, r.t * h),
                    Size(r.width * w, r.height * h),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}
