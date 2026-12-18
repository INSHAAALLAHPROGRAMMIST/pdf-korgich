package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.AnnotateOp
import uz.pdfkorgich.ilova.engine.ops.AnnotateParams
import uz.pdfkorgich.ilova.engine.ops.MarkColor
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.TextItem
import uz.pdfkorgich.ilova.engine.ops.TextSize

/** Matn uçun ruxsat etilgan ranglar. */
private val TEXT_COLORS = listOf(MarkColor.Black, MarkColor.Blue, MarkColor.Red)

private fun MarkColor.compose(): Color = Color(r, g, b)

private fun TextItem.preview(): String {
    val one = text.replace(Regex("\\s+"), " ").trim()
    return if (one.length > 40) one.take(40) + "…" else one
}

/**
 * «Matn va eslatma» sozlamasi (hozircha faqat «Matn»): sahifa rasmida joy bosiladi, matn yoziladi, kattalik va rang
 * tanlanadi, «Qöş» bilan ro'yxatga tuşadi. «Qöllaş» ro'yxatdagi hamma matnni sahifa mazmuniga yozadi.
 */
@Composable
fun AnnotateSetup(t: ToolsController, onPick: () -> Unit) {
    val file: OpFile? = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Qöllaş", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val key = file.file.path
    val info = t.info[key]
    val problem = t.problems[key]
    val total = info?.pages ?: 0

    val items = remember(key) { mutableStateListOf<TextItem>() }
    var page by rememberSaveable(key) { mutableStateOf(0) }
    var posX by rememberSaveable(key) { mutableStateOf(-1f) }
    var posY by rememberSaveable(key) { mutableStateOf(-1f) }
    var text by rememberSaveable(key) { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf(TextSize.Medium) }
    var color by rememberSaveable { mutableStateOf(MarkColor.Black) }

    val pageNow = if (total > 0) page.coerceIn(0, total - 1) else 0
    val hasPos = posX >= 0f && posY >= 0f
    val canAdd = hasPos && text.isNotBlank()

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF'ga yoziladi"
        t.inputs.size > 1 -> "Faqat bitta PDF kerak"
        items.isEmpty() -> "Avval matn qöşing"
        else -> null
    }

    SetupLayout(
        startLabel = "Qöllaş",
        startEnabled = reason == null,
        reason = reason,
        onStart = { t.run(AnnotateOp, AnnotateParams(items.toList())) },
    ) {
        if (t.inputs.size > 1) {
            FileListEditor(t)
        } else {
            Text(file.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        if (info != null && !info.isImage && total > 0) {
            Text("Matn qöyiladigan joyni sahifada bosing.", style = MaterialTheme.typography.bodyMedium)

            if (total > 1) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = {
                            page = pageNow - 1
                            posX = -1f
                            posY = -1f
                        },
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
                        onClick = {
                            page = pageNow + 1
                            posX = -1f
                            posY = -1f
                        },
                        enabled = pageNow < total - 1,
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Keyingi sahifa" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("›") }
                }
            }

            // Sahifa rasmi har doim oq: belgilar tun rejimida ham körinishi uçun qattiq ranglar.
            val markFill = Color(0xFFC2372D)
            val markDone = Color(0xFF1F7A45)
            val onPage = items.filter { it.page == pageNow }
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val sz = info.sizes.getOrNull(pageNow)
                val aspect = if (sz != null && sz.h > 0f) (sz.w / sz.h).coerceIn(0.2f, 5f) else 0.707f
                val w = minOf(maxWidth, 460.dp * aspect)
                Box(Modifier.width(w)) {
                    PageThumb(t, file, pageNow, w, description = "${pageNow + 1}-sahifa")
                    Box(
                        Modifier
                            .matchParentSize()
                            .semantics {
                                contentDescription = if (hasPos) {
                                    "Sahifa. Matn joyi tanlandi."
                                } else {
                                    "Sahifa. Matn qöyiladigan joyni bosing."
                                }
                                onClick(label = "Sahifa markazini tanla") {
                                    posX = 0.5f
                                    posY = 0.5f
                                    true
                                }
                            }
                            .pointerInput(pageNow) {
                                detectTapGestures { p ->
                                    val pw = this.size.width.toFloat().coerceAtLeast(1f)
                                    val ph = this.size.height.toFloat().coerceAtLeast(1f)
                                    posX = (p.x / pw).coerceIn(0f, 1f)
                                    posY = (p.y / ph).coerceIn(0f, 1f)
                                }
                            },
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = 5.dp.toPx()
                            for (it in onPage) {
                                drawCircle(markDone, r, Offset(it.nx * this.size.width, it.ny * this.size.height))
                            }
                            if (hasPos) {
                                val c = Offset(posX * this.size.width, posY * this.size.height)
                                drawCircle(markFill, r * 1.4f, c, style = Stroke(width = 2.dp.toPx()))
                                drawCircle(markFill, r * 0.5f, c)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(AnnotateOp.MAX_TEXT) },
                label = { Text("Matn") },
                placeholder = { Text("Yozmoqçi bölgan matn") },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Kattalik", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in TextSize.values()) {
                    FilterChip(selected = s == size, onClick = { size = s }, label = { Text(s.title) })
                }
            }

            Text("Rang", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in TEXT_COLORS) {
                    val sel = c == color
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .then(
                                if (sel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
                            )
                            .selectable(selected = sel, onClick = { color = c }, role = Role.RadioButton)
                            .semantics { contentDescription = c.title },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c.compose())
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    items += TextItem(pageNow, posX, posY, text, size.pt, color)
                    text = ""
                    posX = -1f
                    posY = -1f
                },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (!hasPos) "Avval sahifada joyni bosing" else "Qöş") }

            if (items.isNotEmpty()) {
                Text("Qöşilgan matnlar (${items.size})", style = MaterialTheme.typography.titleSmall)
                for ((i, item) in items.withIndex()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${item.page + 1}-sahifa: ${item.preview()}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                        )
                        IconButton(onClick = { items.removeAt(i) }) {
                            Icon(Icons.Default.Close, contentDescription = "Öçir: ${item.preview()}")
                        }
                    }
                }
            }

            Text(
                "Matn sahifa mazmuniga yoziladi. Saqlangandan keyin tahrir qilib bölmaydi.",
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
}
