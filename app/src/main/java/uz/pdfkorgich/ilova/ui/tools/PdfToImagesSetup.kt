package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import uz.pdfkorgich.ilova.engine.ops.PdfToImagesOp
import uz.pdfkorgich.ilova.engine.ops.PdfToImagesParams
import uz.pdfkorgich.ilova.engine.ops.RasterFormat

/** «PDF'dan rasm» sozlama ekrani. Kiriş bitta fayl: yangisi tanlansa, eskisi almaşadi. */
@Composable
fun PdfToImagesSetup(t: ToolsController, onPick: () -> Unit) {
    val ctx = LocalContext.current

    // bitta fayl qoidasi: oxirgi tanlangani qoladi
    LaunchedEffect(t.inputs.size) {
        while (t.inputs.size > 1) t.removeInput(0)
    }

    var allPages by rememberSaveable { mutableStateOf(true) }
    var rangeText by rememberSaveable { mutableStateOf("") }
    var dpi by rememberSaveable { mutableIntStateOf(150) }
    var png by rememberSaveable { mutableStateOf(true) }

    val file = t.inputs.firstOrNull()
    val problem = if (file != null) t.problems[file.file.path] else null
    val docInfo = if (file != null) t.info[file.file.path] else null
    val pages = docInfo?.pages
    val notPdf = docInfo?.isImage == true

    var params: PdfToImagesParams? = null
    var reason: String? = null
    var count = 0

    val format = if (png) RasterFormat.Png else RasterFormat.Jpg

    when {
        file == null -> reason = "Avval PDF tanlang"
        problem == Problem.Broken -> reason = "«${file.label}» oçilmadi. Fayl buzilgan bölişi mumkin."
        problem != null -> reason = "«${file.label}» parolli. Parolni kiriting."
        notPdf -> reason = "Bu fayl PDF emas. PDF tanlang."
        pages == null -> reason = "Tekşirilmoqda…"
        allPages -> {
            params = PdfToImagesParams(null, dpi, format)
            count = pages
        }
        rangeText.isBlank() -> reason = "Sahifa oraliğini kiriting. Masalan: 1-3, 7"
        else -> {
            when (val r = PageRanges.parse(rangeText, pages)) {
                is PageRanges.Result.Error -> reason = r.message
                is PageRanges.Result.Ok -> {
                    params = PdfToImagesParams(r.ranges, dpi, format)
                    count = r.pages.distinct().size
                }
            }
        }
    }

    val countText = if (params != null) "$count ta rasm" else null

    SetupLayout(
        startLabel = "Rasmga aylantir",
        startEnabled = params != null,
        reason = reason,
        onStart = { params?.let { t.run(PdfToImagesOp, it) } },
    ) {
        if (file == null) {
            PickButton("PDF tanla", onPick)
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(file.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                TextButton(onClick = onPick, modifier = Modifier.heightIn(min = 48.dp)) { Text("Almaştir") }
            }
        }

        Text("Sahifalar", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = allPages, onClick = { allPages = true }, label = { Text("Hammasi") })
            FilterChip(selected = !allPages, onClick = { allPages = false }, label = { Text("Oraliq") })
        }
        if (!allPages) {
            PageRangeField(rangeText, { rangeText = it }, pages ?: 1)
        }

        Text("Format", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = png, onClick = { png = true }, label = { Text("PNG") })
            FilterChip(selected = !png, onClick = { png = false }, label = { Text("JPG") })
        }
        Text(
            if (png) "PNG: sifat yöqolmaydi, fayl kattaroq" else "JPG: sifati 90, fayl kiçikroq",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("Aniqlik", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = dpi == 72, onClick = { dpi = 72 }, label = { Text("72") })
            FilterChip(selected = dpi == 150, onClick = { dpi = 150 }, label = { Text("150") })
            FilterChip(selected = dpi == 300, onClick = { dpi = 300 }, label = { Text("300") })
        }
        Text(
            when (dpi) {
                72 -> "72 dpi: ekranda körişga, fayl kiçik"
                300 -> "300 dpi: çop uçun va mayda yozuvlar uçun"
                else -> "150 dpi: oddiy, köp holda yetarli"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (countText != null) {
            Text(countText, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
