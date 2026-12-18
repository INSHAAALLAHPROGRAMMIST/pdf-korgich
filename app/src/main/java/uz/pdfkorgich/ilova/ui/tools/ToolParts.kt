package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRanges

/**
 * Sozlama ekranining umumiy qolipi: yuqorida surilişi mumkin bölgan mazmun, pastda yopişqoq «Boşla» paneli.
 * [reason] — tugma öçiq bölganda sababi.
 */
@Composable
fun SetupLayout(
    startLabel: String,
    startEnabled: Boolean,
    reason: String?,
    onStart: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
        StartBar(startLabel, startEnabled, reason, onStart)
    }
}

/** Fayl tanlanmagan holat: katta tugma. */
@Composable
fun PickButton(text: String, onPick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onPick,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp),
    ) { Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

/** Sahifaning kiçik rasmi. [file] rasm bölsa, rasmning özi. Rasm yuklanguncha oq to'rtburçak turadi. */
@Composable
fun PageThumb(
    t: ToolsController,
    file: OpFile,
    page: Int,
    width: Dp,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val density = LocalDensity.current
    val px = with(density) { width.roundToPx() }.coerceAtLeast(16)
    val bmp by produceState<ImageBitmap?>(null, file.file.path, file.password, page, px) {
        value = t.thumb(file, page, px)?.asImageBitmap()
    }
    val size = t.info[file.file.path]?.sizes?.getOrNull(page)
    val aspect = if (size != null && size.h > 0f) size.w / size.h else 0.707f
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .width(width)
            .aspectRatio(aspect.coerceIn(0.2f, 5f))
            .clip(shape)
            .background(Color.White) // hujjat sahifasi har doim oq
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        bmp?.let {
            Image(
                bitmap = it,
                contentDescription = description,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}

/**
 * Sahifa oraliği maydoni: «1-3, 7, 9-». Xatolik matni maydon tagida körinadi. [total] — hujjatdagi sahifalar soni.
 * Töğri/noto'ğri ekanini chaqiruvçi [PageRanges.parse] bilan özi tekşiradi.
 */
@Composable
fun PageRangeField(text: String, onText: (String) -> Unit, total: Int, modifier: Modifier = Modifier, label: String = "Sahifalar") {
    val error = if (text.isBlank()) null else (PageRanges.parse(text, total) as? PageRanges.Result.Error)?.message
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        singleLine = true,
        label = { Text(label) },
        placeholder = { Text("1-3, 7") },
        isError = error != null,
        shape = RoundedCornerShape(16.dp),
        supportingText = { Text(error ?: "Hujjatda $total sahifa bor") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Kiriş fayllardan biri parol so'rasa (yoki parol noto'ğri bölsa), dialog çiqaradi. Parol faqat xotirada
 * saqlanadi (`rememberSaveable` emas). «Bekor» faylni röyxatdan olib taşlaydi.
 */
@Composable
fun InputPasswordDialog(t: ToolsController) {
    val index = t.inputs.indexOfFirst {
        val p = t.problems[it.file.path]
        p == Problem.NeedPassword || p == Problem.WrongPassword
    }
    if (index < 0) return
    val f = t.inputs[index]
    val wrong = t.problems[f.file.path] == Problem.WrongPassword
    var pw by remember(f.file.path) { mutableStateOf("") }
    var shown by remember(f.file.path) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { t.removeInput(index) },
        icon = { Icon(Icons.Default.Lock, contentDescription = null) },
        title = { Text("Parol kerak") },
        text = {
            Column {
                Text("«${f.label}» parolli.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    singleLine = true,
                    label = { Text("Parol") },
                    isError = wrong,
                    supportingText = if (wrong) ({ Text("Parol töğri kelmadi") }) else null,
                    visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Yaşir" else "Körsat") } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { t.setInputPassword(index, pw) }, enabled = pw.isNotEmpty()) { Text("Oç") } },
        dismissButton = { TextButton(onClick = { t.removeInput(index) }) { Text("Fayldan voz keç") } },
    )
}
