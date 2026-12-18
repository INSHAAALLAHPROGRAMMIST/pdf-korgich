package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.ImageMargin
import uz.pdfkorgich.ilova.engine.ops.ImagePageSize
import uz.pdfkorgich.ilova.engine.ops.MergeOp
import uz.pdfkorgich.ilova.engine.ops.MergeParams

/**
 * «Birlaştiriş» (PDF va rasm) va «Rasmlardan PDF» (faqat rasm): bitta ekran, bitta asbob ([MergeOp]).
 * [imagesOnly] = `true` bölsa matnlar rasmga qaratiladi va bitta rasm ham yetadi.
 */
@Composable
fun MergeSetup(t: ToolsController, onPick: () -> Unit, imagesOnly: Boolean = false) {
    var pageSize by rememberSaveable { mutableStateOf(ImagePageSize.A4) }
    var margin by rememberSaveable { mutableStateOf(ImageMargin.Small) }

    val inputs = t.inputs
    val firstBad = inputs.firstOrNull { t.problems[it.file.path] != null }
    val notImage = if (imagesOnly) inputs.firstOrNull { t.info[it.file.path]?.isImage == false } else null
    val unchecked = inputs.any { t.info[it.file.path] == null && t.problems[it.file.path] == null }
    val hasImage = imagesOnly || inputs.any { t.info[it.file.path]?.isImage == true }

    val reason: String? = when {
        inputs.isEmpty() -> if (imagesOnly) "Rasm tanlang" else "Kamida 2 ta fayl kerak"
        firstBad != null ->
            if (t.problems[firstBad.file.path] == Problem.Broken) {
                "«${firstBad.label}» oçilmadi. Uni olib taşlang."
            } else {
                "«${firstBad.label}»: parol kerak"
            }
        notImage != null -> "«${notImage.label}» rasm emas. Faqat JPG yoki PNG tanlang."
        unchecked -> "Fayllar tekşirilmoqda…"
        !imagesOnly && inputs.size < 2 -> "Kamida 2 ta fayl kerak. Yana fayl qöşing."
        else -> null
    }

    val totalPages = inputs.sumOf { t.info[it.file.path]?.pages ?: 0 }

    SetupLayout(
        startLabel = "Birlaştir",
        startEnabled = reason == null && !t.loading,
        reason = reason,
        onStart = { t.run(MergeOp, MergeParams(imagesOnly = imagesOnly, pageSize = pageSize, margin = margin)) },
    ) {
        if (inputs.isEmpty()) {
            PickButton(if (imagesOnly) "Rasm tanla" else "Fayl tanla", onPick)
            Text(
                if (imagesOnly) {
                    "JPG yoki PNG rasmlarni tanlang: har biri bitta sahifa böladi."
                } else {
                    "PDF va rasm (JPG, PNG) tanlash mumkin."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                (if (imagesOnly) "Rasmlar" else "Fayllar") + " (${inputs.size})",
                style = MaterialTheme.typography.titleSmall,
            )
            FileListEditor(t)
            OutlinedButton(
                onClick = onPick,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (imagesOnly) "Rasm qöş" else "Fayl qöş") }

            if (hasImage) {
                Text("Rasm sahifalari", style = MaterialTheme.typography.titleSmall)
                ChoiceRow {
                    FilterChip(
                        selected = pageSize == ImagePageSize.A4,
                        onClick = { pageSize = ImagePageSize.A4 },
                        label = { ChoiceLabel("A4 sahifa") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = pageSize == ImagePageSize.Original,
                        onClick = { pageSize = ImagePageSize.Original },
                        label = { ChoiceLabel("Rasm ölçami") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    )
                }
                Text(
                    if (pageSize == ImagePageSize.A4) {
                        "Rasm A4 sahifaga siğdiriladi."
                    } else {
                        "Har sahifa rasmning özi kabi ölçamda böladi."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pageSize == ImagePageSize.A4) {
                    Text("Çetlar", style = MaterialTheme.typography.titleSmall)
                    ChoiceRow {
                        FilterChip(
                            selected = margin == ImageMargin.None,
                            onClick = { margin = ImageMargin.None },
                            label = { ChoiceLabel("Yöq") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = margin == ImageMargin.Small,
                            onClick = { margin = ImageMargin.Small },
                            label = { ChoiceLabel("Kiçik") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        )
                        FilterChip(
                            selected = margin == ImageMargin.Large,
                            onClick = { margin = ImageMargin.Large },
                            label = { ChoiceLabel("Katta") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        )
                    }
                }
            }

            if (!unchecked && firstBad == null) {
                Text(
                    "Jami: $totalPages sahifa",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Teng bölingan tanlov çiplari qatori (matn kattalaşsa çiplar ichida qatorlanadi, kesilmaydi). */
@Composable
private fun ChoiceRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun ChoiceLabel(text: String) {
    Text(text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}
