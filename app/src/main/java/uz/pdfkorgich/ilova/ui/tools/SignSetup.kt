package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.Problem
import uz.pdfkorgich.ilova.ToolsController
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.ops.MarkColor
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import uz.pdfkorgich.ilova.engine.ops.SignOp
import uz.pdfkorgich.ilova.engine.ops.SignParams
import uz.pdfkorgich.ilova.engine.ops.SignPt

private const val SCOPE_ONE = 0
private const val SCOPE_ALL = 1
private const val SCOPE_RANGE = 2

/** Imzo joyi eng kiçigi (sahifa ulüşi). */
private const val SIGN_MIN_FRAC = 0.05f

private val SIGN_INITIAL_RECT = NRect(0.5f, 0.8f, 0.92f, 0.93f)

private enum class SignGrab { None, Move, TopLeft, TopRight, BottomLeft, BottomRight }

private fun Float.signClamp(lo: Float, hi: Float): Float = if (hi < lo) lo else coerceIn(lo, hi)

private fun signDragged(r: NRect, g: SignGrab, du: Float, dv: Float): NRect = when (g) {
    SignGrab.None -> r
    SignGrab.Move -> {
        val dx = du.signClamp(-r.l, 1f - r.r)
        val dy = dv.signClamp(-r.t, 1f - r.b)
        NRect(r.l + dx, r.t + dy, r.r + dx, r.b + dy)
    }
    SignGrab.TopLeft -> NRect(
        (r.l + du).signClamp(0f, r.r - SIGN_MIN_FRAC), (r.t + dv).signClamp(0f, r.b - SIGN_MIN_FRAC), r.r, r.b,
    )
    SignGrab.TopRight -> NRect(
        r.l, (r.t + dv).signClamp(0f, r.b - SIGN_MIN_FRAC), (r.r + du).signClamp(r.l + SIGN_MIN_FRAC, 1f), r.b,
    )
    SignGrab.BottomLeft -> NRect(
        (r.l + du).signClamp(0f, r.r - SIGN_MIN_FRAC), r.t, r.r, (r.b + dv).signClamp(r.t + SIGN_MIN_FRAC, 1f),
    )
    SignGrab.BottomRight -> NRect(
        r.l, r.t, (r.r + du).signClamp(r.l + SIGN_MIN_FRAC, 1f), (r.b + dv).signClamp(r.t + SIGN_MIN_FRAC, 1f),
    )
}

private fun inkColor(c: MarkColor): Color = Color(c.r, c.g, c.b)

/**
 * «Imzo» sozlamasi: (1) barmoq bilan imzo çiziladi, (2) sahifa rasmida imzo joyi va ölçami tanlanadi
 * (ichini surib joyi, burçaklarni surib ölçami), (3) qaysi sahifalarga qöyilişi tanlanadi.
 */
@Composable
fun SignSetup(t: ToolsController, onPick: () -> Unit) {
    val file: OpFile? = t.inputs.firstOrNull()
    if (file == null) {
        SetupLayout("Imzola", false, "Avval PDF tanlang", {}) {
            PickButton("PDF tanla", onPick)
        }
        return
    }

    val key = file.file.path
    val info = t.info[key]
    val problem = t.problems[key]
    val total = info?.pages ?: 0

    var raw by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var rect by remember { mutableStateOf(SIGN_INITIAL_RECT) }
    var blue by rememberSaveable { mutableStateOf(false) }
    var scope by rememberSaveable { mutableStateOf(SCOPE_ONE) }
    var page by rememberSaveable(key) { mutableStateOf(0) }
    var rangeText by rememberSaveable(key) { mutableStateOf("") }

    val pageNow = if (total > 0) page.coerceIn(0, total - 1) else 0
    val color = if (blue) MarkColor.Blue else MarkColor.Black

    // imzo 0..1 qutiga keltirilgan (bo'ş bölsa null)
    val ink: Pair<List<List<SignPt>>, Float>? = remember(raw) {
        SignOp.normalise(raw.map { s -> s.map { SignPt(it.x, it.y) } })
    }

    val rangeResult = if (scope == SCOPE_RANGE && total > 0) PageRanges.parse(rangeText, total) else null
    val targets: List<Int>? = when (scope) {
        SCOPE_ONE -> listOf(pageNow)
        SCOPE_RANGE -> (rangeResult as? PageRanges.Result.Ok)?.pages?.distinct()?.sorted()
        else -> null
    }

    val reason: String? = when {
        problem == Problem.Broken -> "Fayl oçilmadi"
        problem != null -> "Fayl parolli"
        info == null -> "Fayl tekşirilmoqda"
        info.isImage -> "Faqat PDF imzolanadi"
        t.inputs.size > 1 -> "Faqat bitta PDF kerak"
        ink == null -> "Avval imzo çizing"
        scope == SCOPE_RANGE && targets == null -> "Sahifa oraliğini töğrilang"
        else -> null
    }

    SetupLayout(
        startLabel = "Imzola",
        startEnabled = reason == null,
        reason = reason,
        onStart = {
            if (ink != null) t.run(SignOp, SignParams(ink.first, ink.second, rect, targets, color))
        },
    ) {
        if (t.inputs.size > 1) {
            FileListEditor(t)
        } else {
            Text(file.label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        if (info != null && !info.isImage && total > 0) {
            Text("1. Imzoyingizni çizing", style = MaterialTheme.typography.titleSmall)
            SignaturePad(strokes = raw, onStrokes = { raw = it }, ink = inkColor(color))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { raw = emptyList() },
                    enabled = raw.isNotEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Hammasini tozala") }
                OutlinedButton(
                    onClick = { raw = raw.dropLast(1) },
                    enabled = raw.isNotEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Oxirgisini öçir") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SignChoice("Qora", !blue, { blue = false }, Modifier.weight(1f))
                SignChoice("Kök", blue, { blue = true }, Modifier.weight(1f))
            }

            Text("2. Imzo joyini tanlang", style = MaterialTheme.typography.titleSmall)
            if (total > 1) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = { page = pageNow - 1 },
                        enabled = pageNow > 0,
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Oldingi sahifa" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("‹") }
                    Text(
                        "${pageNow + 1} / $total",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 96.dp).padding(horizontal = 4.dp),
                    )
                    OutlinedButton(
                        onClick = { page = pageNow + 1 },
                        enabled = pageNow < total - 1,
                        modifier = Modifier
                            .width(56.dp)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = "Keyingi sahifa" },
                        contentPadding = PaddingValues(0.dp),
                    ) { Text("›") }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val size = info.sizes.getOrNull(pageNow)
                val aspect = if (size != null && size.h > 0f) (size.w / size.h).coerceIn(0.2f, 5f) else 0.707f
                val w = minOf(maxWidth, 460.dp * aspect)
                Box(Modifier.width(w)) {
                    PageThumb(t, file, pageNow, w, description = "${pageNow + 1}-sahifa")
                    SignPlacer(
                        rect = rect,
                        onRect = { rect = it },
                        ink = ink,
                        color = inkColor(color),
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { rect = SIGN_INITIAL_RECT },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Joyni tiklash") }
            }
            Text(
                "Qutini surib joyini, burçaklarini surib ölçamini özgartiring. Imzo qutiga nisbati saqlanib sığadi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("3. Qaysi sahifalarga", style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SignScopeRow("Faqat shu sahifaga", scope == SCOPE_ONE) { scope = SCOPE_ONE }
                SignScopeRow("Hamma sahifaga", scope == SCOPE_ALL) { scope = SCOPE_ALL }
                SignScopeRow("Sahifa oraliği", scope == SCOPE_RANGE) { scope = SCOPE_RANGE }
            }
            if (scope == SCOPE_RANGE) {
                PageRangeField(text = rangeText, onText = { rangeText = it }, total = total)
            }
            Text(
                "Bu — elektron çizma imzo, kriptografik emas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (t.inputs.size <= 1 && problem == null && info == null) {
            Text(
                "Fayl tekşirilmoqda…",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (t.inputs.size <= 1 && info?.isImage == true) {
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
private fun SignScopeRow(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val line = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .border(line, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun SignChoice(text: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val m = modifier
        .heightIn(min = 48.dp)
        .semantics { selected = isSelected }
    val pad = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    if (isSelected) {
        Button(onClick = onClick, modifier = m, contentPadding = pad) {
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = m, contentPadding = pad) {
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Sahifa rasmi üstida imzo qutisini surış va ölçamini özgartiriş. Koordinatalar 0..1 (köringan sahifaga nisbatan).
 * Burçak yaqinida (24dp gaçha) bosilsa — şu burçak, qutining içida bölsa — butun quti suriladi; tashqarida bosiş
 * jestni qabul qilmaydi (ro'yxat surilaveradi). Qutida imzo nisbati saqlanib sığdirilgan holda körsatiladi.
 */
@Composable
private fun SignPlacer(
    rect: NRect,
    onRect: (NRect) -> Unit,
    ink: Pair<List<List<SignPt>>, Float>?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(rect)
    val change by rememberUpdatedState(onRect)
    // Sahifa rasmi har doim oq: çiziqlar tun rejimida ham körinishi uçun qattiq rang.
    val line = Color(0xFFC2372D)
    val handleFill = Color.White
    val frame = line.copy(alpha = 0.12f)
    val description = "Imzo joyi: ${(rect.width * 100f).toInt()}% × ${(rect.height * 100f).toInt()}%. " +
        "Surib joyini va ölçamini özgartiring."

    Box(
        modifier
            .semantics {
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction("Chapga siljit") { change(signDragged(current, SignGrab.Move, -0.05f, 0f)); true },
                    CustomAccessibilityAction("Öngga siljit") { change(signDragged(current, SignGrab.Move, 0.05f, 0f)); true },
                    CustomAccessibilityAction("Yuqoriga siljit") { change(signDragged(current, SignGrab.Move, 0f, -0.05f)); true },
                    CustomAccessibilityAction("Pastga siljit") { change(signDragged(current, SignGrab.Move, 0f, 0.05f)); true },
                    CustomAccessibilityAction("Kattalaştir") { change(signDragged(current, SignGrab.BottomRight, 0.05f, 0.05f)); true },
                    CustomAccessibilityAction("Kiçrayt") { change(signDragged(current, SignGrab.BottomRight, -0.05f, -0.05f)); true },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val start = current
                    val reach = 24.dp.toPx()
                    val p = down.position

                    val corners = listOf(
                        SignGrab.TopLeft to Offset(start.l * w, start.t * h),
                        SignGrab.TopRight to Offset(start.r * w, start.t * h),
                        SignGrab.BottomLeft to Offset(start.l * w, start.b * h),
                        SignGrab.BottomRight to Offset(start.r * w, start.b * h),
                    )
                    var grab = SignGrab.None
                    var best = Float.MAX_VALUE
                    for ((g, c) in corners) {
                        val d = (p - c).getDistance()
                        if (d <= reach && d < best) {
                            best = d
                            grab = g
                        }
                    }
                    if (grab == SignGrab.None && start.contains(p.x / w, p.y / h)) grab = SignGrab.Move
                    if (grab == SignGrab.None) return@awaitEachGesture

                    down.consume()
                    var r = start
                    drag(down.id) { ch ->
                        val d = ch.positionChange()
                        r = signDragged(r, grab, d.x / w, d.y / h)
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
            drawRect(frame, Offset(l, t), Size(r - l, b - t))
            drawRect(line, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 2.dp.toPx()))

            if (ink != null) {
                // imzo qutiga nisbatni saqlab sığdiriladi (SignOp bilan bir xil qoida)
                val rw = r - l
                val rh = b - t
                val inkW: Float
                val inkH: Float
                if (rw / rh > ink.second) {
                    inkH = rh
                    inkW = rh * ink.second
                } else {
                    inkW = rw
                    inkH = rw / ink.second
                }
                val ox = l + (rw - inkW) / 2f
                val oy = t + (rh - inkH) / 2f
                val pen = (0.012f * maxOf(inkW, inkH)).coerceIn(1f, 6f)
                for (s in ink.first) {
                    if (s.isEmpty()) continue
                    if (s.size == 1) {
                        drawCircle(color, pen / 2f, Offset(ox + s[0].x * inkW, oy + s[0].y * inkH))
                        continue
                    }
                    val path = Path()
                    path.moveTo(ox + s[0].x * inkW, oy + s[0].y * inkH)
                    for (i in 1 until s.size) path.lineTo(ox + s[i].x * inkW, oy + s[i].y * inkH)
                    drawPath(path, color, style = Stroke(width = pen, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            val radius = 7.dp.toPx()
            for (c in listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))) {
                drawCircle(handleFill, radius, c)
                drawCircle(line, radius, c, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}
