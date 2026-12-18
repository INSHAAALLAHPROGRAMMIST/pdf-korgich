package uz.pdfkorgich.ilova.ui.tools

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.RepairOp
import uz.pdfkorgich.ilova.engine.ops.RepairParams

/**
 * «Tuzatiş»: bitta (buzilgan bölişi mumkin) PDF. Tekşiruv «oçilmadi» desa ham bu normal: tugma yoniq turadi
 * (şu asbobning maqsadi aynan şu).
 */
@Composable
fun RepairSetup(t: ToolsController, onPick: () -> Unit) {
    val ctx = LocalContext.current
    val inputs = t.inputs
    val first = inputs.firstOrNull()

    val reason: String? = when {
        first == null -> "Tuzatiladigan PDF'ni tanlang"
        inputs.size > 1 -> "Bitta fayl kerak. Ortiqçasini olib taşlang."
        else -> null
    }

    SetupLayout(
        startLabel = "Tuzat",
        startEnabled = reason == null && !t.loading,
        reason = reason,
        onStart = { t.run(RepairOp, RepairParams) },
    ) {
        if (inputs.isEmpty()) {
            PickButton("Fayl tanla", onPick)
        } else {
            inputs.forEachIndexed { i, f ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            Formatter.formatShortFileSize(ctx, f.file.length()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { t.removeInput(i) }) {
                        Icon(Icons.Default.Close, contentDescription = "Olib taşla: ${f.label}")
                    }
                }
                HorizontalDivider()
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
        }

        Text(
            "Buzilgan faylning tuzilmasini qayta yiğadi. Tiklaş kafolatlanmaydi.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            "Eng yomon holatda sahifalar rasm bölib saqlanadi (matn qolmaydi). Asl fayl özgarmaydi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (first != null && t.info[first.file.path] != null) {
            Text(
                "Bu fayl buzilmagan, lekin yana tuzatib körişingiz mumkin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
