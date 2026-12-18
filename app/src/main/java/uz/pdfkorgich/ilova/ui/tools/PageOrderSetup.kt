package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageItem
import uz.pdfkorgich.ilova.engine.ops.PageOrderOp
import uz.pdfkorgich.ilova.engine.ops.PageOrderParams

/** Ish holati: yangi tartibdagi sahifalar va tanlanganlar. Hamma amal bitta qadam «Qaytar» bilan bekor qilinadi. */
private class OrderState {
    /** [id] — özgarmas kalit (takrorlangan nusxa yangi [id] oladi); [source] — asl sahifa (0 dan); [rot] — aylantiriş. */
    data class Slot(val id: Int, val source: Int, val rot: Int)

    val slots = mutableStateListOf<Slot>()
    val selected = mutableStateListOf<Int>()
    var nextId = 0

    /** Oxirgi özgarişdan oldingi holat (saqlanmaydi). */
    var undo by mutableStateOf<List<Slot>?>(null)

    fun fill(total: Int) {
        slots.clear()
        selected.clear()
        undo = null
        repeat(total) { slots.add(Slot(nextId++, it, 0)) }
    }

    fun changed(total: Int): Boolean =
        slots.size != total || slots.indices.any { slots[it].source != it || slots[it].rot != 0 }

    private fun commit(list: List<Slot>) {
        undo = slots.toList()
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

    fun duplicate(ids: Set<Int>) {
        if (slots.none { it.id in ids }) return
        val list = ArrayList<Slot>()
        for (s in slots) {
            list.add(s)
            if (s.id in ids) list.add(s.copy(id = nextId++))
        }
        commit(list)
    }

    /** Hammasi öçib ketadigan bölsa `false` (hiç narsa özgarmaydi). */
    fun delete(ids: Set<Int>): Boolean {
        val list = slots.filter { it.id !in ids }
        if (list.isEmpty()) return false
        if (list.size == slots.size) return true
        commit(list)
        selected.removeAll(ids)
        return true
    }

    fun undoLast() {
        val prev = undo ?: return
        slots.clear()
        slots.addAll(prev)
        val alive = prev.map { it.id }.toSet()
        selected.removeAll { it !in alive }
        undo = null
    }

    companion object {
        /** `[nextId, n, (id, source, rot) * n, tanlangan id'lar...]`. */
        val saver: Saver<OrderState, ArrayList<Int>> = Saver(
            save = { s ->
                val out = ArrayList<Int>()
                out.add(s.nextId)
                out.add(s.slots.size)
                for (slot in s.slots) {
                    out.add(slot.id)
                    out.add(slot.source)
                    out.add(slot.rot)
                }
                out.addAll(s.selected)
                out
            },
            restore = { l ->
                val s = OrderState()
                s.nextId = l[0]
                val n = l[1]
                for (i in 0 until n) {
                    val o = 2 + i * 3
                    s.slots.add(Slot(l[o], l[o + 1], l[o + 2]))
                }
                for (i in (2 + n * 3) until l.size) s.selected.add(l[i])
                s
            },
        )
    }
}

/** «Sahifalar tartibi» sozlama ekrani: sahifalar to'ri, tanlab siljitiş / aylantiriş / öçiriş / takrorlaş. */
@Composable
fun PageOrderSetup(t: ToolsController, onPick: () -> Unit) {
    val file = t.inputs.firstOrNull()
    if (file == null) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PickButton("PDF tanla", onPick)
        }
        return
    }
    val key = file.file.path
    val problem = t.problems[key]
    val total = t.pagesOf(file)
    val isImage = t.info[key]?.isImage == true
    when {
        problem != null -> NoticeText("Fayl oçilmadi. Parolni kiriting yoki boşqa fayl tanlang.", onPick)
        isImage -> NoticeText("Bu asbob faqat PDF uçun. Rasmlarni «Birlaştiriş» orqali PDF qiling.", onPick)
        total == null -> NoticeText("Tekşirilmoqda…", null)
        total < 1 -> NoticeText("Hujjatda sahifa yöq.", onPick)
        else -> PageOrderEditor(t, file, total)
    }
}

/** Holat xabari: [onPick] bölsa, pastida «Boşqa fayl tanla» tugmasi çiqadi. */
@Composable
private fun NoticeText(text: String, onPick: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (onPick != null) {
            OutlinedButton(
                onClick = onPick,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Boşqa fayl tanla") }
        }
    }
}

@Composable
private fun PageOrderEditor(t: ToolsController, file: OpFile, total: Int) {
    val st = rememberSaveable(file.file.path, total, saver = OrderState.saver) {
        OrderState().also { it.fill(total) }
    }
    val changed = st.changed(total)
    val chosen = st.selected.toSet()

    Column(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(st.slots, key = { _, slot -> slot.id }) { index, slot ->
                PageCell(
                    t = t,
                    file = file,
                    slot = slot,
                    position = index + 1,
                    selected = slot.id in chosen,
                    st = st,
                    modifier = Modifier.animateItem(),
                    onDeleteBlocked = { t.message = "Kamida bitta sahifa qolişi kerak" },
                )
            }
        }
        ActionPanel(st, changed, onApply = {
            t.run(PageOrderOp, PageOrderParams(st.slots.map { PageItem(it.source, it.rot) }))
        }, onDeleteBlocked = { t.message = "Kamida bitta sahifa qolişi kerak" })
    }
}

@Composable
private fun PageCell(
    t: ToolsController,
    file: OpFile,
    slot: OrderState.Slot,
    position: Int,
    selected: Boolean,
    st: OrderState,
    modifier: Modifier,
    onDeleteBlocked: () -> Unit,
) {
    val one = setOf(slot.id)
    val rotated = slot.rot != 0
    val desc = buildString {
        append("$position-sahifa")
        if (slot.source + 1 != position) append(", asl ${slot.source + 1}-sahifa")
        if (rotated) append(", ${slot.rot} daraja aylantirilgan")
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier
            .height(144.dp)
            .clipToBounds()
            .border(if (selected) 3.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                RoundedCornerShape(12.dp),
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = if (selected) "Tanlovni bekor qil" else "Tanla") { st.toggle(slot.id) }
            .semantics(mergeDescendants = true) {
                contentDescription = desc
                role = Role.Checkbox
                stateDescription = if (selected) "Tanlangan" else "Tanlanmagan"
                customActions = listOf(
                    CustomAccessibilityAction("Oldinga siljit") { st.earlier(one); true },
                    CustomAccessibilityAction("Orqaga siljit") { st.later(one); true },
                    CustomAccessibilityAction("Aylantir") { st.rotate(one); true },
                    CustomAccessibilityAction("Takrorla") { st.duplicate(one); true },
                    CustomAccessibilityAction("Öçir") {
                        if (!st.delete(one)) onDeleteBlocked()
                        true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val odd = slot.rot % 180 != 0
        PageThumb(
            t = t,
            file = file,
            page = slot.source,
            width = 76.dp,
            modifier = Modifier.graphicsLayer {
                rotationZ = slot.rot.toFloat()
                val k = if (odd) 0.85f else 1f
                scaleX = k
                scaleY = k
            },
        )
        // sahifa raqami (pastki çap)
        Text(
            "$position",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        if (rotated) {
            Text(
                "${slot.rot}°",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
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

@Composable
private fun ActionPanel(
    st: OrderState,
    changed: Boolean,
    onApply: () -> Unit,
    onDeleteBlocked: () -> Unit,
) {
    val ids = st.selected.toSet()
    val any = ids.isNotEmpty()
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (any) "${ids.size} tanlandi" else "Sahifani bosib tanlang. Natijada ${st.slots.size} sahifa.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { st.undoLast() }, enabled = st.undo != null, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Qaytar")
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { st.selectAll() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Hammasi") }
                TextButton(onClick = { st.selected.clear() }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Bekor") }
                TextButton(onClick = { st.toStart(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Boşiga") }
                TextButton(onClick = { st.earlier(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Oldinga") }
                TextButton(onClick = { st.later(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Orqaga") }
                TextButton(onClick = { st.toEnd(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Oxiriga") }
                TextButton(onClick = { st.rotate(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Aylantir") }
                TextButton(onClick = { st.duplicate(ids) }, enabled = any, modifier = Modifier.heightIn(min = 48.dp)) { Text("Takrorla") }
                TextButton(
                    onClick = { if (!st.delete(ids)) onDeleteBlocked() },
                    enabled = any,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Öçir") }
            }
            StartBar("Qöllaş", changed, "Özgariş yöq", onApply)
        }
    }
}
