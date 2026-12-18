package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.MarkColor
import uz.pdfkorgich.ilova.engine.ops.MarkSpot
import uz.pdfkorgich.ilova.engine.ops.NumberStyle
import uz.pdfkorgich.ilova.engine.ops.PageNumbersOp
import uz.pdfkorgich.ilova.engine.ops.PageNumbersParams
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import uz.pdfkorgich.ilova.engine.ops.WatermarkLayer
import uz.pdfkorgich.ilova.engine.ops.WatermarkOp
import uz.pdfkorgich.ilova.engine.ops.WatermarkParams
import uz.pdfkorgich.ilova.engine.ops.WatermarkSize
import kotlin.math.roundToInt

/**
 * «Sahifa raqamlari» ([watermark] = false) va «Suv belgisi» ([watermark] = true) sozlama ekrani: ikki asbob
 * uçun bitta qolip. Bitta PDF kerak; tepada birinçi sahifaning kiçik rasmi.
 */
@Composable
fun PageMarksSetup(t: ToolsController, onPick: () -> Unit, watermark: Boolean) {
    val file = t.inputs.firstOrNull()
    val key = file?.file?.path
    val docInfo = key?.let { t.info[it] }
    val problem = key?.let { t.problems[it] }
    val total = docInfo?.pages ?: 1

    // umumiy
    var pages by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(MarkColor.Black) }
    var wmColor by rememberSaveable { mutableStateOf(MarkColor.Gray) }

    // raqam
    var spot by rememberSaveable { mutableStateOf(MarkSpot.BottomCenter) }
    var style by rememberSaveable { mutableStateOf(NumberStyle.Plain) }
    var startText by rememberSaveable { mutableStateOf("1") }
    var fontSize by rememberSaveable { mutableStateOf(10f) }
    var margin by rememberSaveable { mutableStateOf(36f) }

    // suv belgisi
    var text by rememberSaveable { mutableStateOf("") }
    var angle by rememberSaveable { mutableStateOf(45) }
    var opacity by rememberSaveable { mutableStateOf(30f) }
    var size by rememberSaveable { mutableStateOf(WatermarkSize.Medium) }
    var layer by rememberSaveable { mutableStateOf(WatermarkLayer.Over) }

    val startValue = startText.trim().toIntOrNull()
    val startOk = startValue != null && startValue in 0..PageNumbersOp.MAX_START
    val rangeError = if (pages.isBlank() || docInfo == null || docInfo.isImage) {
        null
    } else {
        (PageRanges.parse(pages, total) as? PageRanges.Result.Error)?.message
    }

    val reason: String? = when {
        t.inputs.isEmpty() -> "Avval PDF tanlang"
        t.inputs.size > 1 -> "Bitta PDF qoldiring"
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Parol kerak"
        docInfo == null -> "Fayl tekşirilmoqda…"
        docInfo.isImage -> "Rasm emas, PDF tanlang"
        rangeError != null -> rangeError
        watermark && text.isBlank() -> "Matn kiriting"
        !watermark && !startOk -> "Boşlanğiç raqam 0 dan ${PageNumbersOp.MAX_START} gaça bölişi kerak"
        else -> null
    }

    SetupLayout(
        startLabel = "Qöllaş",
        startEnabled = reason == null,
        reason = reason,
        onStart = {
            if (watermark) {
                t.run(
                    WatermarkOp,
                    WatermarkParams(
                        text = text,
                        angle = angle,
                        opacity = opacity / 100f,
                        size = size,
                        layer = layer,
                        pages = pages.trim(),
                        color = wmColor,
                    ),
                )
            } else {
                t.run(
                    PageNumbersOp,
                    PageNumbersParams(
                        spot = spot,
                        style = style,
                        start = startValue ?: 1,
                        pages = pages.trim(),
                        fontSize = fontSize,
                        margin = margin,
                        color = color,
                    ),
                )
            }
        },
    ) {
        if (file == null) {
            Text(
                if (watermark) "Sahifalarga matn suv belgisi qöyiladi." else "Sahifalarga raqam qöyiladi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            PickButton("PDF tanla", onPick)
            return@SetupLayout
        }

        FileListEditor(t)
        if (docInfo != null && !docInfo.isImage && t.inputs.size == 1) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PageThumb(t, file, 0, 160.dp, description = "Birinçi sahifa")
            }
        }

        if (!watermark) {
            Heading("Joy")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SpotPicker(spot) { spot = it }
            }
            Heading("Yozilişi")
            ChipRow(NumberStyle.values().map { it to it.title }, style) { style = it }
            OutlinedTextField(
                value = startText,
                onValueChange = { startText = it.filter { c -> c.isDigit() }.take(5) },
                singleLine = true,
                label = { Text("Boşlanğiç raqam") },
                isError = !startOk,
                supportingText = { Text(if (startOk) "Birinçi sahifada şu raqam çiqadi" else "0 dan ${PageNumbersOp.MAX_START} gaça") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Heading("Kattalik")
            ChipRow(listOf(8f to "Kiçik", 10f to "Oddiy", 14f to "Katta"), fontSize) { fontSize = it }
            Heading("Çetdan masofa")
            ChipRow(listOf(24f to "Yaqin", 36f to "Oddiy", 54f to "Uzoq"), margin) { margin = it }
            Heading("Rang")
            ChipRow(listOf(MarkColor.Black to "Qora", MarkColor.Gray to "Kulrang"), color) { color = it }
        } else {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(WatermarkOp.MAX_TEXT) },
                singleLine = true,
                label = { Text("Matn") },
                placeholder = { Text("Masalan: MAXFIY") },
                modifier = Modifier.fillMaxWidth(),
            )
            Heading("Rang")
            ChipRow(MarkColor.values().map { it to it.title }, wmColor) { wmColor = it }
            Heading("Burçak")
            ChipRow(listOf(0 to "0°", 45 to "45°"), angle) { angle = it }
            Heading("Kattalik")
            ChipRow(WatermarkSize.values().map { it to it.title }, size) { size = it }
            Heading("Körinişi: ${opacity.roundToInt()}%")
            Slider(
                value = opacity,
                onValueChange = { opacity = (it / 5f).roundToInt() * 5f },
                valueRange = 10f..100f,
                steps = 17,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Suv belgisining körinişi"
                        stateDescription = "${opacity.roundToInt()} foiz"
                    },
            )
            Text(
                "Kam foiz — xira, köp foiz — quyuq.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Heading("Qatlam")
            ChipRow(listOf(WatermarkLayer.Over to "Mazmun ustiga", WatermarkLayer.Under to "Mazmun ostiga"), layer) { layer = it }
            if (layer == WatermarkLayer.Under) {
                Text(
                    "Sahifada oq fon bölsa, belgi körinmay qolişi mümkin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Heading("Sahifalar")
        Text(
            "Böş qoldirsangiz, hamma sahifaga qöyiladi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PageRangeField(pages, { pages = it }, total)

        if (watermark) {
            Text(
                "Saqlangandan keyin öçirib bölmaydi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

/**
 * Bir qatorli tanlov çiplari. 3 tagaça variant teng eniga bölinadi (matn kattalaşsa çip ichida qatorlanadi,
 * kesilmaydi); köpröq bölsa gorizontal suriladi. Bosiş maydoni ≥48dp.
 */
@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val spread = options.size <= 3
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (spread) Modifier else Modifier.horizontalScroll(rememberScrollState())),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((value, title) in options) {
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = {
                    if (spread) {
                        Text(title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(title)
                    }
                },
                modifier = (if (spread) Modifier.weight(1f) else Modifier).heightIn(min = 48.dp),
            )
        }
    }
}

/** 3×3 to'r: sahifaning 9 joyidan birini tanlaydi. Har katak 48dp. */
@Composable
private fun SpotPicker(selected: MarkSpot, onSelect: (MarkSpot) -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(6.dp),
    ) {
        for (row in 0..2) {
            Row {
                for (col in 0..2) {
                    val s = MarkSpot.values().first { it.row == row && it.col == col }
                    val sel = s == selected
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) container else Color.Transparent)
                            .selectable(selected = sel, onClick = { onSelect(s) }, role = Role.RadioButton)
                            .semantics { contentDescription = s.title },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(if (sel) 16.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (sel) primary else outline),
                        )
                    }
                }
            }
        }
    }
}
