package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.ops.CropOp
import uz.pdfkorgich.ilova.engine.ops.CropParams
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SCOPE_ALL = 0
private const val SCOPE_ONE = 1
private const val SCOPE_RANGE = 2

/** Soha eng kiçigi (sahifa ulüşi): tutqiçlar bir-birini yopib qölmasin. */
private const val MIN_FRAC = 0.05f

/** Aniq sozlaş: bir bosişdagi qadam (sahifa ulüşi). */
private const val NUDGE = 0.01f

private val INITIAL_RECT = NRect(0.05f, 0.05f, 0.95f, 0.95f)

private val RectSaver = listSaver<NRect, Float>(
    save = { listOf(it.l, it.t, it.r, it.b) },
    restore = { NRect(it[0], it[1], it[2], it[3]) },
)

private enum class Grab { None, Move, TopLeft, TopRight, BottomLeft, BottomRight }

private enum class Edge(val title: String) {
    Left("Çap çet"),
    Top("Yuqori çet"),
    Right("Öng çet"),
    Bottom("Past çet"),
}

private fun Float.clampTo(lo: Float, hi: Float): Float = if (hi < lo) lo else coerceIn(lo, hi)

/** Tutqiç yoki ichkarini [du], [dv] (sahifa ulüşi) qadar surgandan keyingi soha. */
private fun dragged(r: NRect, g: Grab, du: Float, dv: Float): NRect = when (g) {
    Grab.None -> r
    Grab.Move -> {
        val dx = du.clampTo(-r.l, 1f - r.r)
        val dy = dv.clampTo(-r.t, 1f - r.b)
        NRect(r.l + dx, r.t + dy, r.r + dx, r.b + dy)
    }
    Grab.TopLeft -> NRect((r.l + du).clampTo(0f, r.r - MIN_FRAC), (r.t + dv).clampTo(0f, r.b - MIN_FRAC), r.r, r.b)
    Grab.TopRight -> NRect(r.l, (r.t + dv).clampTo(0f, r.b - MIN_FRAC), (r.r + du).clampTo(r.l + MIN_FRAC, 1f), r.b)
    Grab.BottomLeft -> NRect((r.l + du).clampTo(0f, r.r - MIN_FRAC), r.t, r.r, (r.b + dv).clampTo(r.t + MIN_FRAC, 1f))
    Grab.BottomRight -> NRect(r.l, r.t, (r.r + du).clampTo(r.l + MIN_FRAC, 1f), (r.b + dv).clampTo(r.t + MIN_FRAC, 1f))
}

/** [e] çetini [delta] qadar tashqariga (musbat) yoki ichkariga (manfiy) suradi. */
private fun nudged(r: NRect, e: Edge, delta: Float): NRect = when (e) {
    Edge.Left -> NRect((r.l - delta).clampTo(0f, r.r - MIN_FRAC), r.t, r.r, r.b)
    Edge.Top -> NRect(r.l, (r.t - delta).clampTo(0f, r.b - MIN_FRAC), r.r, r.b)
    Edge.Right -> NRect(r.l, r.t, (r.r + delta).clampTo(r.l + MIN_FRAC, 1f), r.b)
    Edge.Bottom -> NRect(r.l, r.t, r.r, (r.b + delta).clampTo(r.t + MIN_FRAC, 1f))
}

private fun percent(x: Float): Int = (x * 100f).roundToInt()

/**
 * «Qirqiş» sozlamasi: birinçi sahifaning kiçik rasmi üstida to'rtburçak tanlanadi (4 burçak tutqiçi va ichini surış),
 * keyin qaysi sahifalarga qöllanişi tanlanadi. Qirqiş mazmunni öçirmaydi, faqat köringan qismini kiçraytiradi.
 */
@Composable
fun CropSetup(t: ToolsController, onPick: () -> Unit) {
    val file: OpFile? = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Qöllaş", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val key = file.file.path
    val info = t.info[key]
    val problem = t.problems[key]
    val total = info?.pages ?: 0

    var rect by rememberSaveable(stateSaver = RectSaver) { mutableStateOf(INITIAL_RECT) }
    var scope by rememberSaveable { mutableStateOf(SCOPE_ALL) }
    var page by rememberSaveable(key) { mutableStateOf(0) }
    var rangeText by rememberSaveable(key) { mutableStateOf("") }
    var fine by rememberSaveable { mutableStateOf(false) }

    val pageNow = if (total > 0) page.coerceIn(0, total - 1) else 0

    // qöllanadigan sahifalar (0 dan); `null` — hammasi
    val rangeResult = if (scope == SCOPE_RANGE && total > 0) PageRanges.parse(rangeText, total) else null
    val targets: List<Int>? = when (scope) {
        SCOPE_ONE -> listOf(pageNow)
        SCOPE_RANGE -> (rangeResult as? PageRanges.Result.Ok)?.pages?.distinct()?.sorted()
        else -> null
    }

    // eng kiçik sahifada ham soha ≥ ~10 pt bölişi kerak
    val sizes = info?.sizes.orEmpty()
    val usedSizes = if (targets == null) sizes else targets.mapNotNull { sizes.getOrNull(it) }
    val tooSmall = usedSizes.isNotEmpty() && (
        rect.width * usedSizes.minOf { it.w } < 12f || rect.height * usedSizes.minOf { it.h } < 12f
        )
    val mixedSizes = usedSizes.any { abs(it.w - usedSizes.first().w) > 1f || abs(it.h - usedSizes.first().h) > 1f }

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF qirqiladi"
        t.inputs.size > 1 -> "Faqat bitta PDF kerak"
        scope == SCOPE_RANGE && targets == null -> "Sahifa oraliğini töğrilang"
        tooSmall -> "Soha juda kiçik"
        else -> null
    }

    SetupLayout(
        startLabel = "Qöllaş",
        startEnabled = reason == null,
        reason = reason,
        onStart = { t.run(CropOp, CropParams(rect, targets)) },
    ) {
        if (t.inputs.size > 1) {
            FileListEditor(t)
        } else {
            Text(file.label, style = MaterialTheme.typography.titleSmall)
        }

        if (info != null && !info.isImage && total > 0) {
            Text("Qoladigan sohani surib tanlang.", style = MaterialTheme.typography.bodyMedium)

            if (total > 1) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = { page = pageNow - 1 },
                        enabled = pageNow > 0,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Oldingi sahifa") }
                    Text(
                        "${pageNow + 1} / $total",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 96.dp).padding(horizontal = 8.dp),
                    )
                    OutlinedButton(
                        onClick = { page = pageNow + 1 },
                        enabled = pageNow < total - 1,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Keyingi sahifa") }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val size = info.sizes.getOrNull(pageNow)
                val aspect = if (size != null && size.h > 0f) (size.w / size.h).coerceIn(0.2f, 5f) else 0.707f
                val w = minOf(maxWidth, 460.dp * aspect)
                Box(Modifier.width(w)) {
                    PageThumb(t, file, pageNow, w, description = "${pageNow + 1}-sahifa")
                    RectSelector(
                        rect = rect,
                        onRect = { rect = it },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }

            Text(
                "Soha: ${percent(rect.width)}% × ${percent(rect.height)}%",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { rect = INITIAL_RECT },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Tiklash", textAlign = TextAlign.Center) }
                OutlinedButton(
                    onClick = { fine = !fine },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(if (fine) "Aniq sozlaşni yaşir" else "Aniq sozlaş", textAlign = TextAlign.Center) }
            }

            if (fine) {
                for (e in Edge.entries) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(e.title, modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { rect = nudged(rect, e, -NUDGE) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .width(64.dp)
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "${e.title}: 1% ichkariga" },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("−", style = MaterialTheme.typography.titleMedium) }
                        OutlinedButton(
                            onClick = { rect = nudged(rect, e, NUDGE) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .width(64.dp)
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "${e.title}: 1% tashqariga" },
                            contentPadding = PaddingValues(0.dp),
                        ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }

            Text("Qaysi sahifalarga", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScopeButton("Hamma sahifaga", scope == SCOPE_ALL, { scope = SCOPE_ALL }, Modifier.weight(1f))
                ScopeButton("Faqat shu sahifaga", scope == SCOPE_ONE, { scope = SCOPE_ONE }, Modifier.weight(1f))
                ScopeButton("Oraliq", scope == SCOPE_RANGE, { scope = SCOPE_RANGE }, Modifier.weight(1f))
            }
            if (scope == SCOPE_RANGE) {
                PageRangeField(text = rangeText, onText = { rangeText = it }, total = total)
            }
            if (scope != SCOPE_ONE && mixedSizes) {
                Text(
                    "Ölçami boşqa sahifalarda nisbat saqlanadi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Qirqilgan joydagi matn faylda qoladi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (t.inputs.size <= 1 && problem == null && info == null) {
            Text("Fayl tekşirilmoqda…", style = MaterialTheme.typography.bodyMedium)
        } else if (t.inputs.size <= 1 && (problem != null || info?.isImage == true)) {
            Text(
                if (problem != null) "Fayl oçilmadi. Parolni kiriting yoki boşqa fayl tanlang." else "Qirqiş faqat PDF uçun.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = {
                    t.removeInput(0)
                    onPick()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Boşqa fayl tanla") }
        }
    }
}

@Composable
private fun ScopeButton(text: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        modifier = modifier.heightIn(min = 48.dp),
    )
}

/**
 * Sahifa rasmi üstidagi soha tanlagiç. Koordinatalar 0..1 (köringan sahifaga nisbatan). Burçak yaqinida (24dp
 * gaçha) bosilsa — shu burçak, ichkarida bölsa — hamma soha suriladi; tashqarida bosiş bölsa, jestni qabul qilmaydi
 * (ro'yxat surilaveradi). Tutqiçlar köringanda kiçik, ushlaş maydoni 48dp.
 */
@Composable
private fun RectSelector(rect: NRect, onRect: (NRect) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(rect)
    val change by rememberUpdatedState(onRect)
    // Sahifa rasmi ataylab oq (kunduz/tunda bir xil), shuning uçun çizmalar ham ikkala rejimda bir xil:
    // brend qizili + oq hoshiya (xira bölgan sohada ham körinadi).
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)
    val line = Color(0xFFC2372D)
    val halo = Color.White
    val description = "Qirqiş sohasi: ${percent(rect.width)}% × ${percent(rect.height)}%. " +
        "Aniq sozlaş tugmalaridan foydalaning."

    Box(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val start = current
                    val reach = 24.dp.toPx()
                    val p = down.position

                    // eng yaqin burçak (ushlaş maydoni 48dp)
                    val corners = listOf(
                        Grab.TopLeft to Offset(start.l * w, start.t * h),
                        Grab.TopRight to Offset(start.r * w, start.t * h),
                        Grab.BottomLeft to Offset(start.l * w, start.b * h),
                        Grab.BottomRight to Offset(start.r * w, start.b * h),
                    )
                    var grab = Grab.None
                    var best = Float.MAX_VALUE
                    for ((g, c) in corners) {
                        val d = (p - c).getDistance()
                        if (d <= reach && d < best) {
                            best = d
                            grab = g
                        }
                    }
                    if (grab == Grab.None && start.contains(p.x / w, p.y / h)) grab = Grab.Move
                    if (grab == Grab.None) return@awaitEachGesture

                    down.consume()
                    var r = start
                    drag(down.id) { ch ->
                        val d = ch.positionChange()
                        r = dragged(r, grab, d.x / w, d.y / h)
                        change(r)
                        ch.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val l = rect.l * w
            val t = rect.t * h
            val r = rect.r * w
            val b = rect.b * h
            // tashqari qismi xira
            drawRect(scrim, Offset(0f, 0f), Size(w, t))
            drawRect(scrim, Offset(0f, b), Size(w, h - b))
            drawRect(scrim, Offset(0f, t), Size(l, b - t))
            drawRect(scrim, Offset(r, t), Size(w - r, b - t))
            drawRect(halo, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 4.dp.toPx()))
            drawRect(line, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 2.dp.toPx()))
            val radius = 9.dp.toPx()
            for (c in listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))) {
                drawCircle(halo, radius, c)
                drawCircle(line, radius, c, style = Stroke(width = 2.5.dp.toPx()))
            }
        }
    }
}
