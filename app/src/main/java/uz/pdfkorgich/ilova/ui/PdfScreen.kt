@file:OptIn(ExperimentalMaterial3Api::class)

package uz.pdfkorgich.ilova.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.pdfkorgich.ilova.PdfController
import uz.pdfkorgich.ilova.Recent
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.CleanMode
import uz.pdfkorgich.ilova.engine.HandlePos
import uz.pdfkorgich.ilova.engine.Tool
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.ui.tools.KeepScreenOn
import uz.pdfkorgich.ilova.ui.tools.ToolHost
import kotlin.math.roundToInt

private val PEN_COLORS = listOf(0xFFD32F2F.toInt(), 0xFF1976D2.toInt(), 0xFF388E3C.toInt(), 0xFF212121.toInt())
private val PEN_COLOR_NAMES = listOf("qizil", "kök", "yaşil", "qora")

@Composable
fun PdfApp(
    c: PdfController,
    onOpen: () -> Unit,
    onSaveAs: (String) -> Unit,
    tools: ToolsController,
    onPickToolInputs: () -> Unit,
    onSaveToolResult: (String, String) -> Unit,
) {
    val snack = remember { SnackbarHostState() }

    // Asboblar: hujjat oçiq bölsa, uning nusxasi birinçi kiriş bölib beriladi; aks holda bö'ş röyxat oçiladi
    val openTools: () -> Unit = {
        if (c.isOpen) {
            val f = tools.newInputFile(c.name)
            c.exportForTool(f) { pw -> tools.showWithDocument(OpFile(f, c.name, pw)) }
        } else {
            tools.show()
        }
    }
    val listState = rememberLazyListState()

    // Ekran aylanganda dialoglar va yozilgan matn yöqolmasin: rememberSaveable
    var showGoto by rememberSaveable { mutableStateOf(false) }
    var showToc by rememberSaveable { mutableStateOf(false) }
    var showExit by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showOcr by rememberSaveable { mutableStateOf(false) }
    var showClean by rememberSaveable { mutableStateOf(false) }
    var showShare by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(c.message) {
        c.message?.let {
            snack.showSnackbar(it)
            c.message = null
        }
    }

    // Saqlaşning bitta joyi: [thenClose] bölsa, saqlangach hujjat yopiladi (çiqişda «Saqlaş» tanlanganda)
    val save: (Boolean) -> Unit = { thenClose ->
        c.closeAfterSave = thenClose
        onSaveAs(c.suggestedSaveName())
    }

    // Hujjatni yopişning bitta yö'li (orqaga tugmasi ham, menyudagi «Yopiş» ham): OCR/tozalaş ketayotganda yopib
    // bölmaydi (fayl yozilayotgan bölishi mumkin); saqlanmagan özgarişlar bölsa, so'raydi.
    val requestClose: () -> Unit = {
        when {
            c.ocrProgress != null || c.cleanProgress != null -> c.message = "Avval «Töxtat»ni bosing"
            c.busy -> c.message = "Amal ketyapti: tugaguncha kuting"
            c.dirty -> showExit = true
            else -> c.closeDocument()
        }
    }

    // Hujjat oçiq bölsa, «orqaga» ilovadan çiqmaydi: avval tanlanma/qidiriş/vosita yopiladi, keyin hujjat yopilib
    // oçilganlar röyxatiga qaytiladi. Röyxatda esa «orqaga» ilovadan çiqadi.
    BackHandler(enabled = c.hasDocument) {
        when {
            c.selection != null || c.crop != null -> c.clearSelection()
            c.tableCell != null -> c.tableCell = null
            c.searchOpen -> c.closeSearch()
            c.tool != Tool.Select -> c.tool = Tool.Select
            else -> requestClose()
        }
    }

    Scaffold(
        topBar = {
            if (c.searchOpen) SearchBar(c) else MainBar(
                c = c,
                currentPage = { listState.firstVisibleItemIndex },
                onOpen = onOpen,
                onSave = { save(false) },
                onClose = requestClose,
                onFit = { c.fitPageRequest = listState.firstVisibleItemIndex },
                onToc = { showToc = true },
                onGoto = { showGoto = true },
                onDelete = { showDelete = true },
                onOcr = { showOcr = true },
                onClean = { showClean = true },
                onShare = { showShare = true },
                onTools = openTools,
            )
        },
        bottomBar = { if (c.isOpen) ToolBar(c) { save(false) } },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize(),
        ) {
            if (c.table != null) {
                TableScreen(c)
            } else if (!c.isOpen) {
                HomeScreen(c, onOpen, openTools)
            } else {
                DocumentView(c, listState)
                FloatingActions(c)
                PageIndicator(c, listState) { showGoto = true }
                OcrStatus(c)
            }
            if (c.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    if (c.needPassword) {
        PasswordDialog(error = c.passwordError, busy = c.busy, onSubmit = c::submitPassword, onCancel = c::cancelPassword)
    }

    if (showGoto) GotoDialog(c.pageCount, listState.firstVisibleItemIndex + 1, { showGoto = false }) {
        c.jumpTo = it - 1
        showGoto = false
    }

    if (showOcr) OcrDialog(c, listState.firstVisibleItemIndex) { showOcr = false }
    if (showClean) CleanDialog(c, listState.firstVisibleItemIndex) { showClean = false }
    if (showShare) ShareDialog(c, listState.firstVisibleItemIndex) { showShare = false }

    if (c.presenting) PresentScreen(c)

    // Asboblar qatlami eng ustida: uning «orqaga» tugmasi hujjatnikidan oldin işlaydi
    ToolHost(tools, c, onPickToolInputs, onSaveToolResult)

    if (showToc) TocDialog(c, { showToc = false }) {
        c.jumpTo = it
        showToc = false
    }

    if (showDelete) {
        val page = listState.firstVisibleItemIndex
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Sahifa öçirilsinmi?") },
            text = { Text("${page + 1}-sahifa hujjatdan öçiriladi. Natija «Saqlaş» bosilgandagina faylga yoziladi.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        c.deletePage(page)
                        showDelete = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Öçir") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Bekor") } },
        )
    }

    if (showExit) {
        AlertDialog(
            onDismissRequest = { showExit = false },
            title = { Text("Saqlanmagan özgarişlar bor") },
            text = {
                Column {
                    Text("Yopsangiz, ular yöqoladi. «Saqlaş»ni bossangiz, nusxa saqlanib, hujjat yopiladi.")
                    TextButton(
                        onClick = { showExit = false; c.closeDocument(force = true) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Saqlamay yop") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showExit = false
                    save(true)
                }) { Text("Saqlaş") }
            },
            dismissButton = { TextButton(onClick = { showExit = false }) { Text("Bekor") } },
        )
    }
}

// ==================================================================== yuqori panel

@Composable
private fun MainBar(
    c: PdfController,
    currentPage: () -> Int,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onFit: () -> Unit,
    onToc: () -> Unit,
    onGoto: () -> Unit,
    onDelete: () -> Unit,
    onOcr: () -> Unit,
    onClean: () -> Unit,
    onShare: () -> Unit,
    onTools: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(if (c.hasDocument) c.name else "PDF Körgiç", maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        actions = {
            if (c.hasDocument) {
                IconButton(onClick = { c.openSearch() }) { Icon(Icons.Default.Search, contentDescription = "Qidiriş") }
            }
            if (c.isOpen) {
                IconButton(
                    onClick = onShare,
                    enabled = !c.busy && c.ocrProgress == null && c.cleanProgress == null,
                ) { Icon(Icons.Default.Share, contentDescription = "Ulaşiş") }
            }
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menyu") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuGroup("Fayl")
                DropdownMenuItem(text = { Text("Fayl oç") }, onClick = { menu = false; onOpen() })
                if (c.table != null) {
                    DropdownMenuItem(text = { Text("Yopiş (oçilganlar röyxati)") }, onClick = { menu = false; onClose() })
                }
                if (c.isOpen) {
                    DropdownMenuItem(text = { Text("Saqlaş (nusxa sifatida)") }, enabled = c.dirty, onClick = { menu = false; onSave() })
                    DropdownMenuItem(text = { Text("Yopiş (oçilganlar röyxati)") }, onClick = { menu = false; onClose() })
                    HorizontalDivider()
                    MenuGroup("Körinişi")
                    DropdownMenuItem(text = { Text("Sahifaga öt") }, onClick = { menu = false; onGoto() })
                    DropdownMenuItem(
                        text = { Text("Mundarija") },
                        enabled = c.toc.isNotEmpty(),
                        onClick = { menu = false; onToc() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (c.invert) "Qoronği rejimni öçir" else "Qoronği rejimni yoq") },
                        onClick = { menu = false; c.invert = !c.invert },
                    )
                    DropdownMenuItem(
                        text = { Text("Toza körinişi: ${c.clean.label}") },
                        onClick = { menu = false; c.cycleClean() },
                    )
                    DropdownMenuItem(
                        text = { Text("Masştab 100%") },
                        enabled = c.zoom != 1f,
                        onClick = { menu = false; c.changeZoom(1f) },
                    )
                    DropdownMenuItem(
                        text = { Text("Butun sahifa (ekranga siğdir)") },
                        onClick = { menu = false; onFit() },
                    )
                    DropdownMenuItem(
                        text = { Text("Taqdimot (ijro etiş)") },
                        onClick = { menu = false; c.startPresent(currentPage()) },
                    )
                    HorizontalDivider()
                    MenuGroup("Asboblar")
                    DropdownMenuItem(
                        text = { Text("Asboblar…") },
                        enabled = !c.busy && c.ocrProgress == null && c.cleanProgress == null,
                        onClick = { menu = false; onTools() },
                    )
                    DropdownMenuItem(
                        text = { Text("Matnni tani (OCR)") },
                        enabled = c.ocrProgress == null,
                        onClick = { menu = false; onOcr() },
                    )
                    DropdownMenuItem(
                        text = { Text("Toza nusxa (faylga yoz)") },
                        enabled = !c.busy,
                        onClick = { menu = false; onClean() },
                    )
                    DropdownMenuItem(
                        text = { Text("Sahifani aylantir") },
                        onClick = { menu = false; c.rotatePage(currentPage()) },
                    )
                    DropdownMenuItem(
                        text = { Text("Sahifani öçir") },
                        enabled = c.pageCount > 1,
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        },
    )
}

/** Menyu guruhining kiçik sarlavhasi (bosilmaydi). */
@Composable
private fun MenuGroup(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
            .semantics { heading() },
    )
}

@Composable
private fun SearchBar(c: PdfController) {
    var q by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { c.closeSearch() }) { Icon(Icons.Default.Close, contentDescription = "Qidirişni yopiş") }
        },
        title = {
            TextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                placeholder = { Text("Qidiriş") },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    c.search(q)
                    fm.clearFocus()
                }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        },
        actions = {
            val count = if (c.table != null) c.tableHits.size else c.hits.size
            val current = if (c.table != null) c.tableHitIndex else c.hitIndex
            if (c.searching) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(24.dp)
                        .semantics { contentDescription = "Qidirilmoqda" },
                    strokeWidth = 2.dp,
                )
            } else if (count > 0) {
                Text(
                    "${current + 1}/$count",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = "${current + 1}-natija, jami $count ta" },
                )
                IconButton(onClick = { c.nextHit(-1) }) {
                    Text(
                        "‹",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { contentDescription = "Oldingi natija" },
                    )
                }
                IconButton(onClick = { c.nextHit(1) }) {
                    Text(
                        "›",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { contentDescription = "Keyingi natija" },
                    )
                }
            }
        },
    )
}

// ==================================================================== pastki panel

@Composable
private fun ToolBar(c: PdfController, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding()) {
            // kiçik ekran va katta shriftda chiplar sig'masa, qator gorizontal aylanadi
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(selected = c.tool == Tool.Select, onClick = { c.tool = Tool.Select }, label = { Text("Oqiş / matn") })
                FilterChip(selected = c.tool == Tool.Pen, onClick = { c.tool = Tool.Pen; c.clearSelection() }, label = { Text("Qalam") })
                FilterChip(selected = c.tool == Tool.Crop, onClick = { c.tool = Tool.Crop; c.clearSelection() }, label = { Text("Rasm nusxa") })
            }
            if (c.tool == Tool.Pen || c.editCount > 0 || c.dirty) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (c.tool == Tool.Pen) {
                            PEN_COLORS.forEachIndexed { idx, col ->
                                // bosiş maydoni 48dp, körinadigan doira 26dp
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .semantics {
                                            contentDescription = "Qalam rangi: ${PEN_COLOR_NAMES[idx]}"
                                            selected = c.penColor == col
                                        }
                                        .clickable(role = Role.RadioButton) { c.penColor = col },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(col))
                                            // qora siyoh tun rejimida fonga qo'shilib ketmasin: har doim çegara bor
                                            .border(
                                                if (c.penColor == col) 3.dp else 1.dp,
                                                if (c.penColor == col) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                CircleShape,
                                            ),
                                    )
                                }
                            }
                        } else {
                            Text(
                                if (c.editCount > 0) "${c.editCount} ta özgariş" else "Saqlanmagan",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                    Row {
                        TextButton(onClick = { c.undo() }, enabled = c.editCount > 0) { Text("Qaytar") }
                        TextButton(onClick = onSave, enabled = c.dirty) { Text("Saqlaş") }
                    }
                }
            }
        }
    }
}

// ==================================================================== hujjat

@Composable
private fun DocumentView(c: PdfController, listState: LazyListState) {
    val density = LocalDensity.current
    val hState = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    var viewportH by remember { mutableIntStateOf(0) }
    var prevZoom by remember { mutableFloatStateOf(1f) }
    // matn tanlaş sürişi davomida barmoqning körinma maydoni (viewport) içidagi joyi
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    val drag = remember { DragState() }
    // tanlanma uçlaridagi tutqiçlar (boşi, oxiri)
    val handles by produceState<Pair<HandlePos?, HandlePos?>>(Pair(null, null), c.selection) {
        value = c.selectionHandles()
    }

    // masştab özgarganda markaz joyida qolsin
    LaunchedEffect(Unit) {
        snapshotFlow { c.zoom }.collect { z ->
            if (z != prevZoom && prevZoom > 0f) {
                val ratio = z / prevZoom
                val target = ((hState.value + viewportPx / 2f) * ratio - viewportPx / 2f).roundToInt().coerceAtLeast(0)
                prevZoom = z
                withFrameNanos { }
                hState.scrollTo(target)
            }
        }
    }
    LaunchedEffect(c.jumpTo) {
        c.jumpTo?.let {
            listState.scrollToItem(it.coerceIn(0, (c.pageCount - 1).coerceAtLeast(0)))
            c.jumpTo = null
        }
    }
    // «Butun sahifa»: masştab şundayki, sahifa körinma maydonga (balandligi bo'yiça) to'liq sig'sin
    LaunchedEffect(c.fitPageRequest) {
        val p = c.fitPageRequest ?: return@LaunchedEffect
        c.fitPageRequest = null
        val s = c.sizes.getOrNull(p)
        if (s != null && s.w > 0f && viewportPx > 0 && viewportH > 0) {
            val sidePad = with(density) { 12.dp.toPx() } // sahifa eni = kontent eni − 12 dp
            val vertPad = with(density) { 6.dp.toPx() } // element = sahifa + 2 × 3 dp
            val pageW = (viewportH - vertPad) * s.w / s.h
            c.changeZoom(((pageW + sidePad) / viewportPx).coerceAtMost(1f))
        }
        c.jumpTo = p
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged {
                viewportPx = it.width
                viewportH = it.height
            }
            .pinchZoom(c),
    ) {
        val contentW = maxWidth * c.zoom
        // masştab 1 dan kiçik bölsa, sahifalar gorizontal bo'yiça o'rtada turadi
        val leftPad = if (contentW < maxWidth) (maxWidth - contentW) / 2 else 0.dp
        // Viewport koordinatasidagi nuqtadan (sahifa, u, v) ni topadi. Sahifa çegaralari LazyColumn'ning
        // körinib turgan elementlaridan olinadi; element = sahifa + 3 dp dan yuqori/past bo'şliq.
        val resolve: (Offset) -> Triple<Int, Float, Float>? = resolve@{ p ->
            val items = listState.layoutInfo.visibleItemsInfo
            if (items.isEmpty()) return@resolve null
            val gap = with(density) { 3.dp.toPx() }
            val item = items.firstOrNull { p.y >= it.offset && p.y < it.offset + it.size }
                ?: if (p.y < items.first().offset) items.first() else items.last()
            val pageH = (item.size - 2 * gap).coerceAtLeast(1f)
            val v = ((p.y - item.offset - gap) / pageH).coerceIn(0f, 1f)
            val pageLeft = with(density) { (leftPad + 6.dp).toPx() } - hState.value
            val pageW = with(density) { (contentW - 12.dp).toPx() }.coerceAtLeast(1f)
            val u = ((p.x - pageLeft) / pageW).coerceIn(0f, 1f)
            Triple(item.index, u, v)
        }
        // pointerInput bir marta ishga tuşadi: unga eskirgan resolve (eski masştab) tuşib qolmasin
        val currentResolve by rememberUpdatedState(resolve)
        // Sahifadagi (u, v) nuqtaning viewport koordinatasi (körinmasa null): tutqiçlarni çizişi va bosişni aniqlaş uçun.
        val toViewport: (HandlePos) -> Offset? = tv@{ h ->
            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == h.page } ?: return@tv null
            val gap = with(density) { 3.dp.toPx() }
            val pageH = (item.size - 2 * gap).coerceAtLeast(1f)
            val pageLeft = with(density) { (leftPad + 6.dp).toPx() } - hState.value
            val pageW = with(density) { (contentW - 12.dp).toPx() }.coerceAtLeast(1f)
            Offset(pageLeft + h.u * pageW, item.offset + gap + h.v * pageH)
        }
        val handleDrop = with(density) { 10.dp.toPx() }
        // Barmoq tushgan joy tutqiç ustidami? Ha bölsa, tortiş rejimini boşlaydi.
        val hitHandle: (Offset) -> Boolean = hit@{ p ->
            val radius = with(density) { 30.dp.toPx() }
            var bestMode = 0
            var bestDist = radius
            var attach = Offset.Zero
            handles.first?.let(toViewport)?.let { pt ->
                val d = (Offset(pt.x, pt.y + handleDrop) - p).getDistance()
                if (d < bestDist) { bestMode = 2; bestDist = d; attach = pt }
            }
            handles.second?.let(toViewport)?.let { pt ->
                val d = (Offset(pt.x, pt.y + handleDrop) - p).getDistance()
                if (d < bestDist) { bestMode = 3; bestDist = d; attach = pt }
            }
            if (bestMode == 0) return@hit false
            drag.mode = bestMode
            drag.off = attach - p // barmoq tutqiç ostida: nishon matn qatoridagi nuqta
            c.beginHandleDrag(bestMode == 2)
            true
        }
        // Barmoq harakati: rejimga qarab tanlanmani kengaytiradi yoki tutqiçni suradi.
        val moveSelection: (Offset) -> Unit = { p ->
            when (drag.mode) {
                1 -> currentResolve(p)?.let { c.extendSelect(it.first, it.second, it.third) }
                2, 3 -> currentResolve(p + drag.off)?.let { c.dragHandle(it.first, it.second, it.third) }
            }
        }
        val currentHit by rememberUpdatedState(hitHandle)
        val currentMove by rememberUpdatedState(moveSelection)
        // Tanlaş davomida barmoq yuqori/past çetga yaqin bölsa, ekran özi aylanadi va tanlanma kengayadi.
        LaunchedEffect(dragPos != null) {
            while (dragPos != null) {
                val p = dragPos
                if (p != null && viewportH > 0) {
                    val edge = with(density) { 72.dp.toPx() }
                    val h = viewportH.toFloat()
                    val speed = when {
                        p.y < edge -> -((edge - p.y) / edge).coerceAtMost(1.5f) * 40f
                        p.y > h - edge -> ((p.y - (h - edge)) / edge).coerceAtMost(1.5f) * 40f
                        else -> 0f
                    }
                    if (speed != 0f) {
                        listState.scrollBy(speed)
                        currentMove(p)
                    }
                }
                delay(24)
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .selectGestures(c, drag, { currentResolve(it) }, { currentHit(it) }, { currentMove(it) }) { dragPos = it }
                .horizontalScroll(hState),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .padding(start = leftPad)
                    .width(contentW)
                    .fillMaxHeight(),
            ) {
                items(count = c.pageCount, key = { it }) { i ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        PageView(c, i, contentW - 12.dp)
                    }
                }
            }
        }
        // Tanlanma uçlaridagi tutqiçlar (bosişlarni tutmaydi: ular pastdagi qatlamga ötadi)
        val handleColor = MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxSize()) {
            val r = 8.dp.toPx()
            for (h in listOf(handles.first, handles.second)) {
                val pt = h?.let(toViewport) ?: continue
                drawLine(handleColor, pt, Offset(pt.x, pt.y + handleDrop), strokeWidth = 2.dp.toPx())
                drawCircle(handleColor, r, Offset(pt.x, pt.y + handleDrop + r * 0.6f))
            }
        }
    }
}

/** Tanlaş harakati holati: 0 yöq, 1 so'z bo'yiça kengaytiriş, 2 boşi tutqiçi, 3 oxiri tutqiçi. */
private class DragState {
    var mode = 0
    var off = Offset.Zero
}

/**
 * Oqiş rejimida hamma bir barmoqli harakatlar şu yerda: qisqa bosiş — havola oçadi (yoki tanlanmani bekor qiladi),
 * uzoq bosiş va sürişda matn tanlanadi. Sahifalar ustida emas, umumiy qatlamda bölgani uçun tanlanma
 * sahifalar aro davom etadi. Oddiy aylantiriş (tez sürişi) hech narsani buzmaydi: barmoq surilsa, bu yerda bekor bölib,
 * hodisalar özgarmay pastga ötadi.
 */
private fun Modifier.selectGestures(
    c: PdfController,
    state: DragState,
    resolve: (Offset) -> Triple<Int, Float, Float>?,
    onHandleDown: (Offset) -> Boolean,
    onMove: (Offset) -> Unit,
    onDrag: (Offset?) -> Unit,
): Modifier = pointerInput(c.tool) {
    if (c.tool != Tool.Select) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // tutqiçni tortiş: darhol boşlanadi (uzoq bosiş kerak emas), aylantirişga o'tib ketmaydi
        if (onHandleDown(down.position)) {
            down.consume()
            try {
                onDrag(down.position)
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ev.changes.forEach { it.consume() }
                    if (!ch.pressed) break
                    onDrag(ch.position)
                    onMove(ch.position)
                }
            } finally {
                onDrag(null)
                state.mode = 0
            }
            return@awaitEachGesture
        }
        var last = down.position
        var tapped = false
        var cancelled = false
        val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id }
                if (ch == null || ev.changes.count { it.pressed } > 1 || ev.changes.any { it.isConsumed }) {
                    cancelled = true
                    return@withTimeoutOrNull
                }
                last = ch.position
                if (!ch.pressed) {
                    tapped = true
                    return@withTimeoutOrNull
                }
                if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    cancelled = true
                    return@withTimeoutOrNull
                }
            }
        } == null
        if (cancelled) return@awaitEachGesture
        if (tapped) {
            val hit = resolve(last)
            if (hit != null) {
                val link = linkHit(c.cachedLinks(hit.first), hit.second, hit.third)
                if (link != null) c.openLink(link) else c.clearSelection()
            }
            return@awaitEachGesture
        }
        if (!timedOut) return@awaitEachGesture
        // uzoq bosiş: tanlaş boşlandi
        val start = resolve(last) ?: return@awaitEachGesture
        try {
            state.mode = 1
            state.off = Offset.Zero
            c.startSelect(start.first, start.second, start.third)
            onDrag(last)
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                ev.changes.forEach { it.consume() }
                if (!ch.pressed) break
                onDrag(ch.position)
                onMove(ch.position)
            }
        } finally {
            onDrag(null)
            state.mode = 0
        }
    }
}

/** Ikki barmoq bilan kattalaştiriş. Bir barmoqli harakatlarni (aylantiriş, tanlaş) buzmaydi. */
private fun Modifier.pinchZoom(c: PdfController): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (ev.changes.count { it.pressed } >= 2) {
                val z = ev.calculateZoom()
                if (z != 1f) c.changeZoom(c.zoom * z)
                ev.changes.forEach { it.consume() }
            }
        } while (ev.changes.any { it.pressed })
    }
}

@Composable
private fun BoxScope.PageIndicator(c: PdfController, listState: LazyListState, onClick: () -> Unit) {
    val page by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(12.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Sahifaga öt", role = Role.Button, onClick = onClick),
    ) {
        Text(
            "$page / ${c.pageCount}",
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .semantics { contentDescription = "Sahifa $page, jami ${c.pageCount}" },
        )
    }
}

@Composable
private fun BoxScope.FloatingActions(c: PdfController) {
    val sel = c.selection
    val crop = c.crop
    if (sel == null && crop == null) return
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(8.dp),
    ) {
        // tugmalar tor ekranga sig'masa, qator gorizontal aylanadi
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sel != null) {
                TextButton(onClick = { c.copySelection() }) { Text("Nusxa") }
                TextButton(onClick = { c.highlightSelection() }) { Text("Belgila") }
                TextButton(onClick = { c.selectAllOnPage() }) { Text("Hammasi") }
                TextButton(onClick = { c.shareSelection() }) { Text("Ulaş") }
            } else {
                TextButton(onClick = { c.copyCropImage() }) { Text("Rasmni nusxala") }
                TextButton(onClick = { c.shareCropImage() }) { Text("Ulaş") }
            }
            IconButton(onClick = { c.clearSelection() }) { Icon(Icons.Default.Close, contentDescription = "Tanlovni bekor qiliş") }
        }
    }
}

/** OCR ketayotganda: nechinçi sahifa va to'xtatiş tugmasi. */
@Composable
private fun BoxScope.OcrStatus(c: PdfController) {
    val p = c.ocrProgress
    val q = c.cleanProgress
    if (p == null && q == null) return
    KeepScreenOn()
    // sahifa körsatkiçi (pastki o'ng) bilan ustma-ust tuşmasin: uning ustiga qö'yiladi
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 12.dp, end = 12.dp, bottom = 76.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (p != null) "OCR: ${p.first} / ${p.second}" else "Tozalaş: ${q?.first} / ${q?.second}",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 14.dp),
            )
            TextButton(onClick = { if (p != null) c.stopOcr() else c.stopClean() }) { Text("Töxtat") }
        }
    }
}

/** Yuqori paneldagi «Ulaşiş»: faylning özi yoki sahifalar matni. */
@Composable
private fun ShareDialog(c: PdfController, page: Int, onDismiss: () -> Unit) {
    var from by rememberSaveable { mutableStateOf("${page + 1}") }
    var to by rememberSaveable { mutableStateOf("${page + 1}") }
    var toNew by rememberSaveable { mutableStateOf(false) }
    val first = from.toIntOrNull()
    val last = to.toIntOrNull()
    val valid = first != null && last != null && first in 1..c.pageCount && last in first..c.pageCount
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ulaşiş") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        c.shareDocument()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) { Text("PDF faylni yuboriş") }
                HorizontalDivider()
                Text(
                    "Yoki sahifalar oralig'idagi matnni yuboring (masalan, «Sinov» ilovasida savol tuziş uçun):",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = from,
                        onValueChange = { from = it.filter(Char::isDigit).take(5) },
                        label = { Text("Boşi") },
                        singleLine = true,
                        isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = to,
                        onValueChange = { to = it.filter(Char::isDigit).take(5) },
                        label = { Text("Oxiri") },
                        singleLine = true,
                        isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!valid) {
                    Text(
                        "Sahifalar 1 dan ${c.pageCount} gaça bölsin, «Oxiri» «Boşi»dan kiçik bölmasin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                CheckRow(toNew, "Yangi alifboga ö'gir (ö ğ ş ç)") { toNew = !toNew }
                Button(
                    onClick = {
                        c.shareText(first!! - 1, last!! - 1, toNew)
                        onDismiss()
                    },
                    enabled = valid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) { Text("Matnni yuboriş") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun CleanDialog(c: PdfController, page: Int, onDismiss: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(CleanMode.Gray) }
    var all by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Toza nusxa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Soya va notekis yoritilişni tekislaydi. Natija faylga yoziladi (saqlaşda nusxa bölib çiqadi).", style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ChoiceRow(mode == CleanMode.Gray, "Kulrang (suratlar uçun, tavsiya)") { mode = CleanMode.Gray }
                ChoiceRow(mode == CleanMode.Bw, "Qora-oq (matnli varaqlar uçun)") { mode = CleanMode.Bw }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ChoiceRow(!all, "Joriy sahifa (${page + 1})") { all = false }
                ChoiceRow(all, "Hamma matnsiz sahifa") { all = true }
                Text(
                    "Faqat matnsiz (skan, surat) sahifalar özgaradi. Sahifadagi havola va çizmalar yöqoladi. Avval «Toza körinişi» bilan natijani körib qöying. Keyin OCR qilsangiz, matn tozalangan rasmdan taniladi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Asl fayl özgarmaydi: «Saqlaş» yangi nusxa yozadi. Bu amalni qaytarib bölmaydi (fayl yopilib qayta oçilsa, özgarişlar yöqoladi).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { c.startClean(all, page, mode); onDismiss() }) { Text("Boşla") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun OcrDialog(c: PdfController, page: Int, onDismiss: () -> Unit) {
    val langs = remember { c.ocrLanguages }
    var chosen by rememberSaveable(stateSaver = LangSetSaver) { mutableStateOf(c.savedOcrLangs()) }
    var all by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Matnni tani (OCR)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (langs.isEmpty()) {
                    Text("Bu ilova nusxasida til modellari yöq, shuning uçun matnni tanib bölmaydi.")
                } else {
                    Text("Hujjat yozuvi va tili (köp tanlansa, sekinroq işlaydi):", style = MaterialTheme.typography.bodyMedium)
                    for (l in langs) {
                        CheckRow(l.code in chosen, l.label) {
                            chosen = if (l.code in chosen) chosen - l.code else chosen + l.code
                        }
                    }
                    if (chosen.isEmpty()) {
                        Text(
                            "Kamida bitta til tanlang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    ChoiceRow(!all, "Joriy sahifa (${page + 1})") { all = false }
                    ChoiceRow(all, "Hamma sahifa (matni yöqlari)") { all = true }
                    Text(
                        "Hujjat qaysi yozuvda bölsa, şuni tanlang: yangi alifbo (ö ğ ş ç) uçun «Yangi alifbo», eski imlo uçun «Eski lotin». Ikkalasini birga tanlaş yordam bermaydi. Natijani tekşirib çiqing: tanişda xato bölişi mumkin. Tanilgan matn PDF'ga körinmas qatlam bölib yoziladi: matn tanlanadi, nusxalanadi, qidiriladi. Bir sahifa telefonda bir necha soniya oladi. Soyali surat bölsa, avval «Toza nusxa»ni bajaring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = langs.isNotEmpty() && chosen.isNotEmpty(),
                onClick = {
                    c.startOcr(all, page, langs.map { it.code }.filter { it in chosen })
                    onDismiss()
                },
            ) { Text("Boşla") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

/** Boş ekran: «Fayl oç» tugmasi va oçilgan fayllar plitalari (eng so'nggisi birinçi). */
@Composable
private fun HomeScreen(c: PdfController, onOpen: () -> Unit, onTools: () -> Unit) {
    val recents = c.recents
    // Fayl hali oçilmagan, lekin amal ketyapti: «Fayl oçilmagan» deb yolg'on aytmaymiz
    if (c.busy && !c.isOpen) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = "Fayl oçilmoqda" })
            Text(
                "Fayl oçilmoqda…",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "Katta fayllar biroz vaqt oladi.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        if (recents.isNotEmpty()) {
            Text(
                "Oçilganlar",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                    .semantics { heading() },
            )
        }
        // tugmalar bir qatorda teng bo'linadi: kiçik ekran va katta shriftda ham kesilmaydi
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onTools,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) { Text("Asboblar", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Button(
                onClick = onOpen,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) { Text("Fayl oç", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (recents.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "PDF",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    "Fayl oçilmagan",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .semantics { heading() },
                )
                Text(
                    "PDF, rasm (JPG, PNG), jadval (CSV, XLSX, ODS) yoki matn faylini oçing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Matn tanlaş va nusxalaş, havolalar, qidiriş, belgi va çizma, rasm nusxalaş, skaner, rasmdan matn tanişi (OCR) va taqdimot ham shu yerda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(recents, key = { it.id }) { r -> RecentTile(c, r) }
            }
        }
    }
}

@Composable
private fun RecentTile(c: PdfController, r: Recent) {
    val thumb by produceState<ImageBitmap?>(null, r.id, r.time) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(c.thumbFile(r).path)?.asImageBitmap() }.getOrNull()
        }
    }
    Card(
        onClick = { c.openUri(Uri.parse(r.uri), r.name) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        // Rasm bor bölsa, sahifa asli rangida (oq varaq) ko'rsatiladi; rasm yöq bölsa, tema rangi
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(if (thumb != null) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.TopCenter,
        ) {
            // jadvallarning rasmi yöq: kengaytmasi yoziladi
            if (thumb == null) {
                Text(
                    r.name.substringAfterLast('.', "").uppercase().take(5),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            thumb?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            IconButton(
                onClick = { c.removeRecent(r) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp),
            ) {
                // oq rasm ustida ham, tun rejimida ham körinsin: tema rangidagi doira ichida
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Röyxatdan öçir: ${r.name}",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(r.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                DateUtils.getRelativeTimeSpanString(r.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ==================================================================== dialoglar

/** Dialogdagi bitta tanlov qatori: butun qator bosiladi, TalkBack «tanlangan» holatini aytadi, bosiş maydoni >= 48dp. */
@Composable
private fun ChoiceRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(8.dp))
        Text(label, modifier = Modifier.weight(1f))
    }
}

/** [ChoiceRow]ning belgilash katakchali varianti. */
@Composable
private fun CheckRow(checked: Boolean, label: String, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, onValueChange = { onToggle() }, role = Role.Checkbox),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
        Text(label, modifier = Modifier.weight(1f))
    }
}

/** OCR tillari to'plami ekran aylanganda saqlanishi uçun (Set Bundle'ga bevosita tuşmaydi). */
private val LangSetSaver: Saver<Set<String>, ArrayList<String>> = Saver(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

@Composable
private fun PasswordDialog(error: Boolean, busy: Boolean, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    // parol Bundle'ga yozilmasin: rememberSaveable emas (ekran aylansa, qayta kiritiladi)
    var pw by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Parol kerak") },
        text = {
            Column {
                Text(
                    "Bu fayl parol bilan himoyalangan.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            OutlinedTextField(
                value = pw,
                onValueChange = { pw = it },
                singleLine = true,
                label = { Text("Parol") },
                modifier = Modifier.fillMaxWidth(),
                isError = error,
                supportingText = if (error) ({ Text("Parol töğri emas. Qayta urinib köring.") }) else null,
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Yashir" else "Körsat") } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!busy) onSubmit(pw) }),
            )
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { onSubmit(pw) }) { Text(if (busy) "Tekşirilmoqda…" else "Oç") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Bekor") } },
    )
}

@Composable
private fun GotoDialog(pageCount: Int, current: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    val n = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sahifaga öt (1–$pageCount)") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(6) },
                singleLine = true,
                label = { Text("Sahifa raqami") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (n != null) onGo(n.coerceIn(1, pageCount)) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (n != null) onGo(n.coerceIn(1, pageCount)) }, enabled = n != null) { Text("Öt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor") } },
    )
}

@Composable
private fun TocDialog(c: PdfController, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mundarija") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(c.toc) { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { onPick(t.page) }
                            .padding(start = (t.depth * 16).dp, top = 10.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            t.title.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${t.page + 1}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Yopiş") } },
    )
}
