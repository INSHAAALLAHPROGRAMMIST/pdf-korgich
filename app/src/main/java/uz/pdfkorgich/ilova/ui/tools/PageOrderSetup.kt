package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageItem
import uz.pdfkorgich.ilova.engine.ops.PageOrderOp
import uz.pdfkorgich.ilova.engine.ops.PageOrderParams

/**
 * Ish holati: yangi tartibdagi sahifalar va tanlanganlar. Har bir amal tarixga yoziladi, «Qaytar» ketma-ket
 * bekor qiladi; «Asl holat» hammasini boşiga qaytaradi (u ham «Qaytar» bilan bekor qilinadi).
 */
private class OrderState {
    /**
     * [id] — özgarmas kalit (nusxa yangi [id] oladi, nusxaning [id] si asl sahifalar sonidan katta);
     * [source] — asl sahifa (0 dan); [rot] — aylantiriş; [gone] — natijadan öçirilgan (grid'da xira körinadi).
     */
    data class Slot(val id: Int, val source: Int, val rot: Int, val gone: Boolean = false)

    val slots = mutableStateListOf<Slot>()
    val selected = mutableStateListOf<Int>()
    val history = mutableStateListOf<List<Slot>>()
    var nextId = 0

    val canUndo: Boolean get() = history.isNotEmpty()

    /** Hozir surilayotgan sahifa ([Slot.id]); surilmasa `null`. */
    var draggingId by mutableStateOf<Int?>(null)
    private var dragStart: List<Slot>? = null

    fun beginDrag(id: Int) {
        dragStart = slots.toList()
        draggingId = id
    }

    /** Surilayotgan sahifani [to] ö'rniga qö'yadi (tarixga yozilmaydi: ö'zi suriliş tugaganda bitta qadam bö'ladi). */
    fun moveTo(id: Int, to: Int) {
        val from = slots.indexOfFirst { it.id == id }
        if (from < 0 || from == to || to !in slots.indices) return
        val s = slots.removeAt(from)
        slots.add(to, s)
    }

    fun endDrag() {
        val start = dragStart
        dragStart = null
        draggingId = null
        if (start != null && start != slots.toList()) {
            history.add(start)
            if (history.size > 50) history.removeAt(0)
        }
    }

    fun fill(total: Int) {
        slots.clear()
        selected.clear()
        history.clear()
        repeat(total) { slots.add(Slot(nextId++, it, 0, false)) }
    }

    fun keptCount(): Int = slots.count { !it.gone }

    fun changed(total: Int): Boolean =
        slots.size != total || slots.indices.any { slots[it].source != it || slots[it].rot != 0 || slots[it].gone }

    private fun commit(list: List<Slot>) {
        history.add(slots.toList())
        if (history.size > 50) history.removeAt(0)
        slots.clear()
        slots.addAll(list)
    }

    fun toggle(id: Int) {
        if (id in selected) selected.remove(id) else selected.add(id)
    }

    fun selectAll() {
        selected.clear()
        selected.addAll(slots.map { it.id })
    }

    /** Tanlanganlarni bir qadam boşiga (oldinga) siljitadi. */
    fun earlier(ids: Set<Int>) {
        val list = slots.toMutableList()
        var moved = false
        for (i in 1 until list.size) {
            if (list[i].id in ids && list[i - 1].id !in ids) {
                val a = list[i]
                list[i] = list[i - 1]
                list[i - 1] = a
                moved = true
            }
        }
        if (moved) commit(list)
    }

    /** Tanlanganlarni bir qadam oxiriga (orqaga) siljitadi. */
    fun later(ids: Set<Int>) {
        val list = slots.toMutableList()
        var moved = false
        for (i in list.size - 2 downTo 0) {
            if (list[i].id in ids && list[i + 1].id !in ids) {
                val a = list[i]
                list[i] = list[i + 1]
                list[i + 1] = a
                moved = true
            }
        }
        if (moved) commit(list)
    }

    fun toStart(ids: Set<Int>) {
        val (a, b) = slots.partition { it.id in ids }
        val list = a + b
        if (list != slots.toList()) commit(list)
    }

    fun toEnd(ids: Set<Int>) {
        val (a, b) = slots.partition { it.id in ids }
        val list = b + a
        if (list != slots.toList()) commit(list)
    }

    fun rotate(ids: Set<Int>) {
        if (slots.none { it.id in ids }) return
        commit(slots.map { if (it.id in ids) it.copy(rot = (it.rot + 90) % 360) else it })
    }

    /** Öçirilgan sahifaning nusxasi olinmaydi. */
    fun duplicate(ids: Set<Int>) {
        if (slots.none { it.id in ids && !it.gone }) return
        val list = ArrayList<Slot>()
        for (s in slots) {
            list.add(s)
            if (s.id in ids && !s.gone) list.add(s.copy(id = nextId++))
        }
        commit(list)
    }

    /** Hammasi öçirilgan bölsa — tiklaydi, aks holda öçiradi (sahifa ro'yxatda qoladi, xira körinadi). */
    fun toggleGone(ids: Set<Int>) {
        val targets = slots.filter { it.id in ids }
        if (targets.isEmpty()) return
        val restore = targets.all { it.gone }
        commit(slots.map { if (it.id in ids) it.copy(gone = !restore) else it })
    }

    fun undoLast() {
        if (history.isEmpty()) return
        val prev = history.removeAt(history.size - 1)
        slots.clear()
        slots.addAll(prev)
        val alive = prev.map { it.id }.toSet()
        selected.removeAll { it !in alive }
    }

    fun resetAll(total: Int) {
        val fresh = List(total) { Slot(it, it, 0, false) }
        if (fresh == slots.toList()) return
        commit(fresh)
        selected.clear()
    }

    companion object {
        /** `[nextId, n, (id, source, rot, gone) * n, tanlangan id'lar...]` (tarix saqlanmaydi). */
        val saver: Saver<OrderState, ArrayList<Int>> = Saver(
            save = { s ->
                val out = ArrayList<Int>()
                out.add(s.nextId)
                out.add(s.slots.size)
                for (slot in s.slots) {
                    out.add(slot.id)
                    out.add(slot.source)
                    out.add(slot.rot)
                    out.add(if (slot.gone) 1 else 0)
                }
                out.addAll(s.selected)
                out
            },
            restore = { l ->
                val s = OrderState()
                s.nextId = l[0]
                val n = l[1]
                for (i in 0 until n) {
                    val o = 2 + i * 4
                    s.slots.add(Slot(l[o], l[o + 1], l[o + 2], l[o + 3] == 1))
                }
                for (i in (2 + n * 4) until l.size) s.selected.add(l[i])
                s
            },
        )
    }
}

/**
 * «Sahifalar tartibi» sozlama ekrani. Tepada natija sarlavhasi va tanlaş qatori, ortada sahifalar to'ri,
 * tanlanganda amallar paneli, pastda «Qöllaş».
 */
@Composable
fun PageOrderSetup(t: ToolsController, onPick: () -> Unit) {
    val file = t.inputs.firstOrNull()
    if (file == null) {
        NoticeScreen(
            text = "PDF tanlanmagan. Sahifalarini qayta tartiblaş uçun fayl tanlang.",
            icon = null,
            loading = false,
            pickLabel = "PDF tanla",
            primary = true,
            onPick = onPick,
        )
        return
    }
    val key = file.file.path
    val problem = t.problems[key]
    val total = t.pagesOf(file)
    val isImage = t.info[key]?.isImage == true
    when {
        problem == Problem.Broken -> NoticeScreen(
            text = "Fayl buzilgan yoki oçilmadi. Boşqa fayl tanlang.",
            icon = Icons.Default.Warning,
            loading = false,
            pickLabel = "Boşqa fayl tanla",
            primary = false,
            onPick = onPick,
        )
        problem != null -> NoticeScreen(
            text = "Fayl parolli. Parolni so'ralgan oynada kiriting yoki boşqa fayl tanlang.",
            icon = Icons.Default.Lock,
            loading = false,
            pickLabel = "Boşqa fayl tanla",
            primary = false,
            onPick = onPick,
        )
        isImage -> NoticeScreen(
            text = "Bu asbob faqat PDF uçun. Rasmlarni «Birlaştiriş» orqali PDF qiling.",
            icon = Icons.Default.Warning,
            loading = false,
            pickLabel = "Boşqa fayl tanla",
            primary = false,
            onPick = onPick,
        )
        total == null -> NoticeScreen(
            text = "Sahifalar yuklanmoqda…",
            icon = null,
            loading = true,
            pickLabel = "",
            primary = false,
            onPick = null,
        )
        total < 1 -> NoticeScreen(
            text = "Hujjatda sahifa yöq. Boşqa fayl tanlang.",
            icon = Icons.Default.Warning,
            loading = false,
            pickLabel = "Boşqa fayl tanla",
            primary = false,
            onPick = onPick,
        )
        else -> PageOrderEditor(t, file, total)
    }
}

/** Holat ekrani (fayl yöq / yuklanmoqda / xato / parol). [onPick] bölsa, tagida fayl tanlaş tugmasi çiqadi. */
@Composable
private fun NoticeScreen(
    text: String,
    icon: ImageVector?,
    loading: Boolean,
    pickLabel: String,
    primary: Boolean,
    onPick: (() -> Unit)?,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator()
        } else if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (onPick != null) {
            if (primary) {
                PickButton(pickLabel, onPick)
            } else {
                OutlinedButton(
                    onClick = onPick,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(pickLabel, textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
private fun PageOrderEditor(t: ToolsController, file: OpFile, total: Int) {
    val st = rememberSaveable(file.file.path, total, saver = OrderState.saver) {
        OrderState().also { it.fill(total) }
    }
    val changed = st.changed(total)
    val kept = st.keptCount()
    val chosen = st.selected.toSet()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    fun itemAt(x: Float, y: Float): LazyGridItemInfo? = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
        x >= it.offset.x && x < it.offset.x + it.size.width && y >= it.offset.y && y < it.offset.y + it.size.height
    }

    Column(Modifier.fillMaxSize()) {
        OrderHeader(st, total, kept, changed)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(st) {
                    // Bosib turib suriş: sahifa barmoq ostidagi katakçaning ö'rniga ö'tadi.
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            val hit = itemAt(pos.x, pos.y)
                            val id = hit?.key as? Int
                            if (id != null) {
                                st.beginDrag(id)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val id = st.draggingId
                            if (id != null) {
                                val hit = itemAt(change.position.x, change.position.y)
                                if (hit != null && (hit.key as? Int) != id) st.moveTo(id, hit.index)
                                val edge = 80f
                                if (change.position.y < edge) {
                                    scope.launch { gridState.scrollBy(-24f) }
                                } else if (change.position.y > size.height - edge) {
                                    scope.launch { gridState.scrollBy(24f) }
                                }
                            }
                        },
                        onDragEnd = { st.endDrag() },
                        onDragCancel = { st.endDrag() },
                    )
                },
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(st.slots, key = { _, slot -> slot.id }) { index, slot ->
                PageCell(
                    t = t,
                    file = file,
                    slot = slot,
                    position = index + 1,
                    isCopy = slot.id >= total,
                    selected = slot.id in chosen,
                    dragging = st.draggingId == slot.id,
                    st = st,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (chosen.isNotEmpty()) {
            SelectionActions(st, chosen)
        }
        StartBar(
            label = "Qöllaş",
            enabled = changed && kept > 0,
            reason = if (kept == 0) "Kamida bitta sahifa qolişi kerak" else "Özgariş yöq",
            onClick = {
                t.run(
                    PageOrderOp,
                    PageOrderParams(st.slots.filter { !it.gone }.map { PageItem(it.source, it.rot) }),
                )
            },
        )
    }
}

/** Tepa qator: natija soni, «Qaytar» / «Asl holat»; ikkinçi qator: tanlangan soni va «Hammasi» / «Bekor». */
@Composable
private fun OrderHeader(st: OrderState, total: Int, kept: Int, changed: Boolean) {
    val gone = st.slots.size - kept
    val count = st.selected.size
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Natijada $kept sahifa",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (gone > 0) {
                    Text(
                        "$gone ta sahifa öçirilgan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = { st.undoLast() },
                enabled = st.canUndo,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Qaytar") }
            TextButton(
                onClick = { st.resetAll(total) },
                enabled = changed,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Asl holat") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (count > 0) "$count ta tanlandi" else "Bosib tanlang, bosib turib suring",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(
                onClick = { st.selectAll() },
                enabled = count < st.slots.size,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Hammasi") }
            TextButton(
                onClick = { st.selected.clear() },
                enabled = count > 0,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Bekor") }
        }
    }
}

/** Sahifa katakçasi: thumbnail (oq), asl raqam, holat belgilari (aylantirilgan, öçirilgan, nusxa), tanlanganlik. */
@Composable
private fun PageCell(
    t: ToolsController,
    file: OpFile,
    slot: OrderState.Slot,
    position: Int,
    isCopy: Boolean,
    selected: Boolean,
    dragging: Boolean,
    st: OrderState,
    modifier: Modifier,
) {
    val one = setOf(slot.id)
    val rotated = slot.rot != 0
    val gone = slot.gone
    val shape = RoundedCornerShape(12.dp)
    val desc = buildString {
        append("$position-örinda, asl ${slot.source + 1}-sahifa")
        if (isCopy) append(", nusxa")
        if (rotated) append(", ${slot.rot} daraja aylantirilgan")
        if (gone) append(", natijadan öçirilgan")
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val lineColor = MaterialTheme.colorScheme.error
    Box(
        modifier
            .height(152.dp)
            .graphicsLayer {
                val k = if (dragging) 1.08f else 1f
                scaleX = k
                scaleY = k
            }
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                shape,
            )
            .border(if (selected) 3.dp else 1.dp, borderColor, shape)
            .clickable(onClickLabel = if (selected) "Tanlovni bekor qil" else "Tanla") { st.toggle(slot.id) }
            .semantics(mergeDescendants = true) {
                contentDescription = desc
                role = Role.Checkbox
                stateDescription = if (selected) "Tanlangan" else "Tanlanmagan"
                customActions = listOf(
                    CustomAccessibilityAction("Oldinga siljit") { st.earlier(one); true },
                    CustomAccessibilityAction("Orqaga siljit") { st.later(one); true },
                    CustomAccessibilityAction("Boşiga siljit") { st.toStart(one); true },
                    CustomAccessibilityAction("Oxiriga siljit") { st.toEnd(one); true },
                    CustomAccessibilityAction("Aylantir") { st.rotate(one); true },
                    CustomAccessibilityAction("Nusxa qö'sh") { st.duplicate(one); true },
                    CustomAccessibilityAction(if (gone) "Tikla" else "Öçir") { st.toggleGone(one); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val odd = slot.rot % 180 != 0
        PageThumb(
            t = t,
            file = file,
            page = slot.source,
            width = 84.dp,
            modifier = Modifier
                .alpha(if (gone) 0.35f else 1f)
                .graphicsLayer {
                    rotationZ = slot.rot.toFloat()
                    val k = if (odd) 0.8f else 1f
                    scaleX = k
                    scaleY = k
                },
        )
        if (gone) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, 0f),
                            strokeWidth = 3.dp.toPx(),
                        )
                    },
            )
            Text(
                "Öçirilgan",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        // asl sahifa raqami (pastki çap)
        Text(
            "${slot.source + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        if (isCopy) {
            Text(
                "Nusxa",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        if (rotated) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    "${slot.rot}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** Tanlangan sahifalar uçun amallar paneli (faqat tanlov bölganda): ikonka + matn, har biri ≥48dp. */
@Composable
private fun SelectionActions(st: OrderState, ids: Set<Int>) {
    val allGone = st.slots.filter { it.id in ids }.let { sel -> sel.isNotEmpty() && sel.all { it.gone } }
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionItem(Icons.Default.Refresh, "Aylantir", Modifier.weight(1f)) { st.rotate(ids) }
            ActionItem(Icons.Default.Add, "Nusxa", Modifier.weight(1f)) { st.duplicate(ids) }
            ActionItem(
                if (allGone) Icons.Default.Check else Icons.Default.Delete,
                if (allGone) "Tikla" else "Öçir",
                Modifier.weight(1f),
            ) { st.toggleGone(ids) }
        }
    }
}

@Composable
private fun ActionItem(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
