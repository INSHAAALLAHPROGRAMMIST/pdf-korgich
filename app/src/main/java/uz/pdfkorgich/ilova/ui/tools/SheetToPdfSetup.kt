package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.SheetFontSize
import uz.pdfkorgich.ilova.engine.ops.SheetOrientation
import uz.pdfkorgich.ilova.engine.ops.SheetToPdfOp
import uz.pdfkorgich.ilova.engine.ops.SheetToPdfParams

/** «HTML va jadvaldan PDF»: bitta fayl (CSV, TSV, XLSX, ODS yoki HTML). Fayl turi nomining kengaytmasidan aniqlanadi. */
@Composable
fun SheetToPdfSetup(t: ToolsController, onPick: () -> Unit) {
    var orientation by rememberSaveable { mutableStateOf(SheetOrientation.Auto) }
    var fontSize by rememberSaveable { mutableStateOf(SheetFontSize.Medium) }
    var repeatHeader by rememberSaveable { mutableStateOf(true) }
    var grid by rememberSaveable { mutableStateOf(true) }

    val ctx = LocalContext.current
    val inputs = t.inputs
    val first = inputs.firstOrNull()
    val source = first?.let { SheetToPdfOp.sourceOf(it.label) }

    val reason: String? = when {
        first == null -> "Fayl tanlang: CSV, XLSX yoki HTML"
        inputs.size > 1 -> "Bitta fayl kerak. Ortiqçasini olib taşlang."
        source == null -> "«${first.label}» turi qöllab-quvvatlanmaydi. CSV, XLSX yoki HTML tanlang."
        else -> null
    }

    SetupLayout(
        startLabel = "PDF qil",
        startEnabled = reason == null && !t.loading,
        reason = reason,
        onStart = {
            t.run(SheetToPdfOp, SheetToPdfParams(orientation, fontSize, repeatHeader, grid))
        },
    ) {
        if (inputs.isEmpty()) {
            PickButton("Fayl tanla", onPick)
            Text(
                "CSV, XLSX yoki HTML fayl tanlang.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            inputs.forEachIndexed { i, f ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(f.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                Formatter.formatShortFileSize(ctx, f.file.length()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { t.removeInput(i) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Olib taşla: ${f.label}")
                        }
                    }
                }
            }
            if (inputs.size == 1) {
                OutlinedButton(
                    onClick = {
                        t.removeInput(0)
                        onPick()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Almaştir") }
            }

            if (source == SheetToPdfOp.Source.Table) {
                Text("Yönaliş", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Column(Modifier.selectableGroup()) {
                    OptionRow("Avto (ustun köp bölsa yotiq)", orientation == SheetOrientation.Auto) { orientation = SheetOrientation.Auto }
                    OptionRow("Tik", orientation == SheetOrientation.Portrait) { orientation = SheetOrientation.Portrait }
                    OptionRow("Yotiq", orientation == SheetOrientation.Landscape) { orientation = SheetOrientation.Landscape }
                }
                Text("Şrift ölçami", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Column(Modifier.selectableGroup()) {
                    OptionRow("Kiçik", fontSize == SheetFontSize.Small) { fontSize = SheetFontSize.Small }
                    OptionRow("Örta", fontSize == SheetFontSize.Medium) { fontSize = SheetFontSize.Medium }
                }
                CheckRow("Birinçi qator har sahifada takrorlansin", repeatHeader) { repeatHeader = it }
                CheckRow("Katak çiziqlari", grid) { grid = it }
            } else if (source == SheetToPdfOp.Source.Html) {
                Text(
                    "Sodda körinişda: rasm va murakkab dizayn saqlanmaydi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OptionRow(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp))
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
        Text(text, modifier = Modifier.padding(vertical = 4.dp))
    }
}
