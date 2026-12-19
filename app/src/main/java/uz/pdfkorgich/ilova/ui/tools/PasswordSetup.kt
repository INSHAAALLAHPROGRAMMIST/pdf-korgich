package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.PasswordOp
import uz.pdfkorgich.ilova.engine.ops.PasswordParams

/**
 * «Parol» sozlamasi: «Parol qöyiş» yoki «Parolni olib taşlaş». Parollar faqat xotirada turadi
 * (`remember`; `rememberSaveable` emas, çünki u holatni diskka yozishi mumkin).
 */
@Composable
fun PasswordSetup(t: ToolsController, onPick: () -> Unit) {
    // bitta fayl qoidasi: oxirgi tanlangani qoladi
    LaunchedEffect(t.inputs.size) {
        while (t.inputs.size > 1) t.removeInput(0)
    }

    var removeMode by remember { mutableStateOf(false) }
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var understood by remember { mutableStateOf(false) }
    var strong by remember { mutableStateOf(false) }

    val file = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Parol qöy", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val problem = t.problems[file.file.path]
    val info = t.info[file.file.path]
    val opened = file.password != null && problem == null && info != null

    val mismatch = pw2.isNotEmpty() && pw1 != pw2

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli: parolni kiriting"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF uçun"
        removeMode && file.password == null -> "Bu faylda parol yöq"
        removeMode -> null
        pw1.isEmpty() -> "Parol boş bölmasin"
        pw1 != pw2 -> "Parollar bir xil emas"
        !understood -> "Ogohlantirişni tasdiqlang"
        else -> null
    }

    SetupLayout(
        startLabel = if (removeMode) "Parolni olib taşla" else "Parol qöy",
        startEnabled = reason == null,
        reason = reason,
        onStart = {
            t.run(PasswordOp, if (removeMode) PasswordParams(true) else PasswordParams(false, pw1, strong))
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                file.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPick, modifier = Modifier.heightIn(min = 48.dp)) { Text("Almaştir") }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PasswordModeRow("Parol qöyiş", "Fayl parolsiz oçilmaydi", !removeMode) { removeMode = false }
            PasswordModeRow("Parolni olib taşlaş", "Parolsiz nusxa tuziladi", removeMode) { removeMode = true }
        }

        if (opened && !removeMode) {
            Text(
                "Fayl allaqaçon parolli. Yangi parol qöysangiz, eskisi almaşadi. Eskisini olib taşlaş uçun «Parolni olib taşlaş»ni tanlang.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (removeMode) {
            Text(
                "Parolni bilsangiz, parolsiz nusxa tuziladi. Parolni topib bermaydi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (problem == null && info != null && file.password == null && !info.isImage) {
                Text("Bu faylda parol yöq.", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "Yangi fayl parolsiz böladi: uni kim oçsa, köra oladi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            OutlinedTextField(
                value = pw1,
                onValueChange = { pw1 = it },
                singleLine = true,
                label = { Text("Parol") },
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = pw2,
                onValueChange = { pw2 = it },
                singleLine = true,
                label = { Text("Takrorlang") },
                isError = mismatch,
                supportingText = if (mismatch) ({ Text("Parollar bir xil emas") }) else null,
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = shown, role = Role.Checkbox, onValueChange = { shown = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = shown, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                Text("Parolni körsat")
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = strong, role = Role.Checkbox, onValueChange = { strong = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = strong, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kuçliroq şifrlaş (AES-256)")
                    Text(
                        "Eski körgiçlar bunday faylni oça olmasligi mümkin. Ishonçingiz komil bölmasa, belgilamang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Ogohlantiriş",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        "Parolni unutsangiz, faylni oçib bölmaydi. Tiklaş yöq: ilova ham, boşqa dastur ham yordam bera olmaydi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = understood, role = Role.Checkbox, onValueChange = { understood = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = understood, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                Text("Tuşundim: parolni yöqotsam, fayl oçilmaydi", modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Rejim tanlash qatori: ikkala rejim bir xil rasmiylashtirilgan (yumşoq çegara, tanlangani yo'g'on). */
@Composable
private fun PasswordModeRow(title: String, hint: String, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val line = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .border(line, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
