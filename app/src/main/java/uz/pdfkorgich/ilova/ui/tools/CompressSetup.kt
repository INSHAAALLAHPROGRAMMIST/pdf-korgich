package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.CompressLevel
import uz.pdfkorgich.ilova.engine.ops.CompressOp
import uz.pdfkorgich.ilova.engine.ops.CompressParams
import uz.pdfkorgich.ilova.engine.ops.OpFile

private fun levelTitle(l: CompressLevel): String = when (l) {
    CompressLevel.Light -> "Yengil"
    CompressLevel.Medium -> "Örta"
    CompressLevel.Strong -> "Kuçli"
}

private fun levelHint(l: CompressLevel): String = when (l) {
    CompressLevel.Light -> "Sifat özgarmaydi, faqat ortiqça qismlar tushadi"
    CompressLevel.Medium -> "Tavsiya: rasmlar 150 dpi gaçha kiçrayadi"
    CompressLevel.Strong -> "Hajm eng kam: rasmlar 110 dpi gaçha, xiralaşadi"
}

/**
 * «Siqiş» sozlamasi: daraja tanlagiç va hozirgi hajm. Natija hajmi oldindan körsatilmaydi (taxmin aldaydi),
 * aniq son siqişdan keyin «X MB → Y MB» körinişida çiqadi.
 */
@Composable
fun CompressSetup(t: ToolsController, onPick: () -> Unit) {
    val file: OpFile? = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Siq", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val ctx = LocalContext.current
    val key = file.file.path
    val info = t.info[key]
    val problem = t.problems[key]
    var levelIndex by rememberSaveable { mutableStateOf(CompressLevel.Medium.ordinal) }
    val level = CompressLevel.entries[levelIndex.coerceIn(0, CompressLevel.entries.size - 1)]

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF siqiladi"
        t.inputs.size > 1 -> "Faqat bitta PDF kerak"
        else -> null
    }

    SetupLayout(
        startLabel = "Siq",
        startEnabled = reason == null,
        reason = reason,
        onStart = { t.run(CompressOp, CompressParams(level)) },
    ) {
        if (t.inputs.size > 1) {
            FileListEditor(t)
        } else {
            Text(file.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        val sizeText = Formatter.formatShortFileSize(ctx, file.file.length())
        val pages = info?.pages ?: 0
        Text(
            if (pages > 0) "$pages sahifa, hozirgi hajm: $sizeText" else "Hozirgi hajm: $sizeText",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (info != null && !info.isImage) {
            Text("Daraja", style = MaterialTheme.typography.titleSmall)
            for (l in CompressLevel.entries) {
                val picked = l == level
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(shape)
                        .selectable(selected = picked, onClick = { levelIndex = l.ordinal }, role = Role.RadioButton)
                        .border(
                            if (picked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape,
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = l == level, onClick = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(levelTitle(l), style = MaterialTheme.typography.titleMedium)
                        Text(
                            levelHint(l),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (level != CompressLevel.Light) {
                Text(
                    "Rasmlar qayta kodlanadi: yangi fayldagi sifatni qaytarib bölmaydi (asl fayl özgarmaydi).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (t.inputs.size <= 1 && problem == null && info == null) {
            Text("Fayl tekşirilmoqda…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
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
