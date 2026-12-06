@file:OptIn(ExperimentalMaterial3Api::class)

package uz.pdfkorgich.ilova.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.PdfController
import uz.pdfkorgich.ilova.engine.Tool
import kotlin.math.roundToInt

private val PEN_COLORS = listOf(0xFFD32F2F.toInt(), 0xFF1976D2.toInt(), 0xFF388E3C.toInt(), 0xFF212121.toInt())

@Composable
fun PdfApp(c: PdfController, onOpen: () -> Unit, onSaveAs: (String) -> Unit) {
    val snack = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val activity = LocalContext.current as? Activity

    var showGoto by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showExit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    LaunchedEffect(c.message) {
        c.message?.let {
            snack.showSnackbar(it)
            c.message = null
        }
    }

    BackHandler(
        enabled = c.isOpen && (c.selection != null || c.crop != null || c.searchOpen || c.tool != Tool.Select || c.dirty),
    ) {
        when {
            c.selection != null || c.crop != null -> c.clearSelection()
            c.searchOpen -> c.closeSearch()
            c.tool != Tool.Select -> c.tool = Tool.Select
            else -> showExit = true
        }
    }

    Scaffold(
        topBar = {
            if (c.searchOpen) SearchBar(c) else MainBar(
                c = c,
                currentPage = { listState.firstVisibleItemIndex },
                onOpen = onOpen,
                onSave = { onSaveAs(c.suggestedSaveName()) },
                onToc = { showToc = true },
                onGoto = { showGoto = true },
                onDelete = { showDelete = true },
            )
        },
        bottomBar = { if (c.isOpen) ToolBar(c) { onSaveAs(c.suggestedSaveName()) } },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize(),
        ) {
            if (!c.isOpen) {
                EmptyState(onOpen)
            } else {
                DocumentView(c, listState)
                FloatingActions(c)
                PageIndicator(c, listState) { showGoto = true }
            }
            if (c.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }

    if (c.needPassword) PasswordDialog(onSubmit = c::submitPassword, onCancel = c::cancelPassword)

    if (showGoto) GotoDialog(c.pageCount, listState.firstVisibleItemIndex + 1, { showGoto = false }) {
        c.jumpTo = it - 1
        showGoto = false
    }

    if (showToc) TocDialog(c, { showToc = false }) {
        c.jumpTo = it
        showToc = false
    }

    if (showDelete) {
        val page = listState.firstVisibleItemIndex
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Sahifani öçirişmi?") },
            text = { Text("${page + 1}-sahifa hujjatdan öçiriladi. Natija «Saqlaş» bosilgandagina faylga yoziladi.") },
            confirmButton = {
                TextButton(onClick = {
                    c.deletePage(page)
                    showDelete = false
                }) { Text("Öçir") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Bekor") } },
        )
    }

    if (showExit) {
        AlertDialog(
            onDismissRequest = { showExit = false },
            title = { Text("Saqlanmagan özgarişlar bor") },
            text = { Text("Çiqsangiz, ular yöqoladi.") },
            confirmButton = {
                TextButton(onClick = {
                    showExit = false
                    onSaveAs(c.suggestedSaveName())
                }) { Text("Saqlaş") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showExit = false }) { Text("Bekor") }
                    TextButton(onClick = { activity?.finish() }) { Text("Saqlamay çiq") }
                }
            },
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
    onToc: () -> Unit,
    onGoto: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(if (c.isOpen) c.name else "PDF Körgiç", maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        actions = {
            if (c.isOpen) {
                IconButton(onClick = { c.openSearch() }) { Icon(Icons.Default.Search, contentDescription = "Qidiriş") }
            }
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menyu") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("PDF oç") }, onClick = { menu = false; onOpen() })
                if (c.isOpen) {
                    DropdownMenuItem(text = { Text("Saqlaş (nusxa sifatida)") }, enabled = c.dirty, onClick = { menu = false; onSave() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Sahifaga öt") }, onClick = { menu = false; onGoto() })
                    DropdownMenuItem(
                        text = { Text("Mundarija") },
                        enabled = c.toc.isNotEmpty(),
                        onClick = { menu = false; onToc() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (c.invert) "Qaranğı rejimni öçir" else "Qaranğı rejimni yoq") },
                        onClick = { menu = false; c.invert = !c.invert },
                    )
                    DropdownMenuItem(
                        text = { Text("Masştab 100%") },
                        enabled = c.zoom != 1f,
                        onClick = { menu = false; c.changeZoom(1f) },
                    )
                    HorizontalDivider()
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

@Composable
private fun SearchBar(c: PdfController) {
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { c.closeSearch() }) { Icon(Icons.Default.Close, contentDescription = "Yopiş") }
        },
        title = {
            TextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                placeholder = { Text("Qidiriş") },
                modifier = Modifier.focusRequester(focus),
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
            if (c.searching) {
                Text("…")
            } else if (c.hits.isNotEmpty()) {
                Text("${c.hitIndex + 1}/${c.hits.size}")
                TextButton(onClick = { c.nextHit(-1) }) { Text("‹") }
                TextButton(onClick = { c.nextHit(1) }) { Text("›") }
            }
        },
    )
}

// ==================================================================== pastki panel

@Composable
private fun ToolBar(c: PdfController, onSave: () -> Unit) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.navigationBarsPadding()) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(selected = c.tool == Tool.Select, onClick = { c.tool = Tool.Select }, label = { Text("Oqiş / matn") })
                FilterChip(selected = c.tool == Tool.Pen, onClick = { c.tool = Tool.Pen; c.clearSelection() }, label = { Text("Qalam") })
                FilterChip(selected = c.tool == Tool.Crop, onClick = { c.tool = Tool.Crop; c.clearSelection() }, label = { Text("Rasm") })
            }
            if (c.tool == Tool.Pen || c.editCount > 0 || c.dirty) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (c.tool == Tool.Pen) {
                            for (col in PEN_COLORS) {
                                Box(
                                    Modifier
                                        .padding(end = 10.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(col))
                                        .border(
                                            if (c.penColor == col) 3.dp else 0.dp,
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        )
                                        .clickable { c.penColor = col },
                                )
                            }
                        } else {
                            Text(
                                if (c.editCount > 0) "${c.editCount} ta özgariş" else "Saqlanmagan",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Row {
                        TextButton(onClick = { c.undo() }, enabled = c.editCount > 0) { Text("Ortga") }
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
    val hState = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    var prevZoom by remember { mutableFloatStateOf(1f) }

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

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged { viewportPx = it.width }
            .pinchZoom(c),
    ) {
        val contentW = maxWidth * c.zoom
        Box(
            Modifier
                .fillMaxSize()
                .horizontalScroll(hState),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .width(contentW)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = 4.dp),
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
            .clickable(onClick = onClick),
    ) {
        Text(
            "$page / ${c.pageCount}",
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (sel != null) {
                TextButton(onClick = { c.copySelection() }) { Text("Nusxa") }
                TextButton(onClick = { c.highlightSelection() }) { Text("Belgila") }
                TextButton(onClick = { c.selectAllOnPage() }) { Text("Hammasi") }
                TextButton(onClick = { c.shareSelection() }) { Text("Ulaş") }
            } else {
                TextButton(onClick = { c.copyCropImage() }) { Text("Rasmni nusxala") }
                TextButton(onClick = { c.shareCropImage() }) { Text("Ulaş") }
            }
            IconButton(onClick = { c.clearSelection() }) { Icon(Icons.Default.Close, contentDescription = "Bekor") }
        }
    }
}

@Composable
private fun EmptyState(onOpen: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("PDF fayl oçilmagan", style = MaterialTheme.typography.titleMedium)
        Text(
            "Matn tanlaş va nusxalaş, havolalar, qidiriş, belgi va çizma qöşiş, rasm nusxalaş.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        Button(onClick = onOpen) { Text("PDF oç") }
    }
}

// ==================================================================== dialoglar

@Composable
private fun PasswordDialog(onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Parol kerak") },
        text = {
            OutlinedTextField(
                value = pw,
                onValueChange = { pw = it },
                singleLine = true,
                label = { Text("Parol") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        },
        confirmButton = { TextButton(onClick = { onSubmit(pw) }) { Text("Oç") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Bekor") } },
    )
}

@Composable
private fun GotoDialog(pageCount: Int, current: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val n = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sahifaga öt (1–$pageCount)") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(6) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                            .clickable { onPick(t.page) }
                            .padding(start = (t.depth * 16).dp, top = 10.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            t.title.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("${t.page + 1}", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Yopiş") } },
    )
}
