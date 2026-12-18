package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.CompareOp
import uz.pdfkorgich.ilova.engine.ops.CompareParams
import uz.pdfkorgich.ilova.engine.ops.OpFile

/**
 * «Soliştiriş»: ikki PDF. Tartib muhim: kirişlarning 1-elementi — «Eski», 2-elementi — «Yangi».
 * Tanlaş [ToolsController.addUris] bilan röyxat oxiriga qö'şiladi, «⇅ Almaştir» ikkisining o'rnini almaştiradi.
 */
@Composable
fun CompareSetup(t: ToolsController, onPick: () -> Unit) {
    // «Eski» faylni almaştirganda: qoldiq fayl vaqtincha «Yangi» o'rnida turadi, yangi tanlangani esa oxirga qö'şiladi
    var replacingOld by remember { mutableStateOf(false) }

    val count = t.inputs.size
    LaunchedEffect(count, replacingOld) {
        while (t.inputs.size > 2) t.removeInput(t.inputs.size - 1)
        if (replacingOld) {
            if (t.inputs.size >= 2) {
                t.moveInput(1, -1)
                replacingOld = false
            } else if (t.inputs.isEmpty()) {
                replacingOld = false
            }
        }
    }

    val list = t.inputs
    val shifted = replacingOld && list.size == 1
    val oldFile: OpFile? = if (shifted) null else list.getOrNull(0)
    val newFile: OpFile? = if (shifted) list.getOrNull(0) else list.getOrNull(1)

    val bad = list.firstOrNull { t.problems[it.file.path] != null }
    val notPdf = list.firstOrNull { t.info[it.file.path]?.isImage == true }
    val unchecked = list.any { t.info[it.file.path] == null && t.problems[it.file.path] == null }

    val reason: String? = when {
        list.size < 2 || shifted -> "Eski va yangi faylni tanlang"
        bad != null ->
            if (t.problems[bad.file.path] == Problem.Broken) {
                "«${bad.label}» oçilmadi. Uni almaştiring."
            } else {
                "«${bad.label}»: parol kerak"
            }
        notPdf != null -> "«${notPdf.label}» PDF emas. Faqat PDF soliştiriladi."
        unchecked -> "Fayllar tekşirilmoqda…"
        else -> null
    }

    SetupLayout(
        startLabel = "Soliştir",
        startEnabled = reason == null && !t.loading,
        reason = reason,
        onStart = { t.run(CompareOp, CompareParams()) },
    ) {
        FileSlot(
            title = "Eski fayl",
            file = oldFile,
            t = t,
            canChoose = true,
            hint = null,
            onChoose = onPick,
            onChange = {
                if (list.isNotEmpty()) t.removeInput(0)
                replacingOld = true
                onPick()
            },
        )
        FileSlot(
            title = "Yangi fayl",
            file = newFile,
            t = t,
            canChoose = oldFile != null,
            hint = "Avval eski faylni tanlang",
            onChoose = onPick,
            onChange = if (shifted) null else ({
                t.removeInput(1)
                onPick()
            }),
        )
        if (list.size == 2 && !shifted) {
            OutlinedButton(
                onClick = { t.moveInput(1, -1) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Eski va yangi faylning o'rnini almaştir" },
            ) { Text("Almaştir") }
        }
        Text(
            "Faqat matn soliştiriladi; rasm va dizayn özgarişi körinmaydi",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Bitta fayl o'rni: nom, holat va «Tanla» (bö'ş bölsa) yoki «Özgartir» (tanlangan bölsa). */
@Composable
private fun FileSlot(
    title: String,
    file: OpFile?,
    t: ToolsController,
    canChoose: Boolean,
    hint: String?,
    onChoose: () -> Unit,
    onChange: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (file == null) {
                if (canChoose) {
                    PickButton("Tanla", onChoose)
                } else if (hint != null) {
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val problem = t.problems[file.file.path]
                val info = t.info[file.file.path]
                val bad = problem != null || info?.isImage == true
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(file.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                problem == Problem.Broken -> "Oçilmadi"
                                problem != null -> "Parol kerak"
                                info == null -> "Tekşirilmoqda…"
                                info.isImage -> "PDF emas"
                                else -> "${info.pages} sahifa"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (onChange != null) {
                        TextButton(
                            onClick = onChange,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .padding(start = 8.dp)
                                .semantics { contentDescription = "$title: boşqa fayl tanla" },
                        ) { Text("Özgartir") }
                    }
                }
            }
        }
    }
}
