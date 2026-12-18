package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import uz.pdfkorgich.ilova.engine.ops.SplitOp
import uz.pdfkorgich.ilova.engine.ops.SplitParams

/** Bundan köp fayl çiqadigan bölsa, boşlashdan oldin «Davom etasizmi?» deb söraladi. */
private const val MANY_FILES = 80

/** «Böliş va ajratiş» sozlama ekrani. Kiriş bitta fayl: yangisi tanlansa, eskisi almaşadi. */
@Composable
fun SplitSetup(t: ToolsController, onPick: () -> Unit) {
    val ctx = LocalContext.current

    // bitta fayl qoidasi: oxirgi tanlangani qoladi
    LaunchedEffect(t.inputs.size) {
        while (t.inputs.size > 1) t.removeInput(0)
    }

    var mode by rememberSaveable { mutableStateOf(0) } // 0 — oraliq böyiça, 1 — har N sahifada
    var rangeText by rememberSaveable { mutableStateOf("") }
    var separate by rememberSaveable { mutableStateOf(false) }
    var nText by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<SplitParams?>(null) }

    val file = t.inputs.firstOrNull()
    val problem = if (file != null) t.problems[file.file.path] else null
    val docInfo = if (file != null) t.info[file.file.path] else null
    val pages = docInfo?.pages
    val notPdf = docInfo?.isImage == true

    // tanlangan rejim bo'yiça tayyor parametrlar yoki tugma öçiqligi sababi
    var params: SplitParams? = null
    var reason: String? = null
    var summary: String? = null
    var warning: String? = null

    when {
        file == null -> reason = "Avval PDF tanlang"
        problem == Problem.Broken -> reason = "«${file.label}» oçilmadi. Fayl buzilgan bölişi mumkin."
        problem != null -> reason = "«${file.label}» parolli. Parolni kiriting."
        notPdf -> reason = "Bu fayl PDF emas. PDF tanlang."
        pages == null -> reason = "Tekşirilmoqda…"
        mode == 0 -> {
            if (rangeText.isBlank()) {
                reason = "Sahifa oraliğini kiriting. Masalan: 1-3, 7"
            } else {
                when (val r = PageRanges.parse(rangeText, pages)) {
                    is PageRanges.Result.Error -> reason = r.message
                    is PageRanges.Result.Ok -> {
                        params = SplitParams(r.ranges, separate)
                        val files = if (separate) r.ranges.size else 1
                        summary = if (files == 1) {
                            "${r.pages.size} sahifa bitta faylga yiğiladi"
                        } else {
                            "$files ta fayl: " + r.ranges.joinToString(", ") { PageRanges.label(it) }
                        }
                    }
                }
            }
        }
        else -> {
            val n = nText.trim().toIntOrNull()
            if (n == null || n < 1) {
                reason = "Nechta sahifada bölişni kiriting. Masalan: 5"
            } else if (n >= pages) {
                reason = "Bitta fayl bölib qoladi: N ni kiçikroq qiling"
                warning = reason
            } else {
                val ranges = PageRanges.everyN(pages, n)
                params = SplitParams(ranges, separate = true)
                val head = ranges.take(3).joinToString(", ") { PageRanges.label(it) }
                summary = "$pages sahifa → ${ranges.size} ta fayl: " + head + if (ranges.size > 3) ", …" else ""
            }
        }
    }

    val warnText = warning
    val summaryText = summary
    val start: (SplitParams) -> Unit = { p ->
        if (p.separate && p.ranges.size > MANY_FILES) {
            confirm = p
        } else {
            t.run(SplitOp, p)
        }
    }

    SetupLayout(
        startLabel = if (mode == 0 && !separate) "Ajrat" else "Böl",
        startEnabled = params != null,
        reason = reason,
        onStart = { params?.let(start) },
    ) {
        if (file == null) {
            PickButton("PDF tanla", onPick)
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(file.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (pages != null) {
                                "$pages sahifa, " + Formatter.formatShortFileSize(ctx, file.file.length())
                            } else {
                                Formatter.formatShortFileSize(ctx, file.file.length())
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = onPick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Faylni almaştir" },
                    ) { Text("Almaştir") }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text("Oraliq böyiça", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            )
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text("Har N sahifada", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            )
        }

        if (mode == 0) {
            PageRangeField(rangeText, { rangeText = it }, pages ?: 1)
            if (pages != null) {
                FilterChip(
                    selected = false,
                    onClick = { rangeText = "1-$pages" },
                    label = { Text("Hamma sahifa") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = separate, role = Role.Checkbox, onValueChange = { separate = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = separate, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                Text("Har bir bölak alohida fayl", modifier = Modifier.weight(1f))
            }
        } else {
            OutlinedTextField(
                value = nText,
                onValueChange = { v -> nText = v.filter { it.isDigit() }.take(6) },
                singleLine = true,
                label = { Text("Har necha sahifada") },
                placeholder = { Text("Masalan: 5") },
                isError = warnText != null,
                supportingText = if (warnText != null) ({ Text(warnText) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (summaryText != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(summaryText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
        }
        Text(
            "Mundarija va havola manzillari saqlanmaydi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    confirm?.let { p ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Davom etasizmi?") },
            text = { Text("Böliş ${p.ranges.size} ta fayl beradi.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    t.run(SplitOp, p)
                }) { Text("Böl") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Bekor") } },
        )
    }
}
