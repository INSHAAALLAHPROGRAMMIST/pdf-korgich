package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.engine.ops.ScanPoint

/** Tutqiçni ushlaş maydoni (radiusi): 28dp, ya'ni diametri 56dp (barmoq uçun qulay, kamida 44dp). */
private val GRAB_RADIUS = 28.dp

/** TalkBack uçun: bitta harakatda tutqiç siljiydigan masofa (rasm eniga/bo'yiga nisbatan). */
private const val NUDGE = 0.02f

private val CORNER_NAMES = listOf("Yuqori chap", "Yuqori o'ng", "Pastki o'ng", "Pastki chap")

/** Rasm rangidan qat'i nazar körinadigan çiziq ranglari: qorong'i hoşiya + yorqin asosiy çiziq. */
private val LineValid = Color(0xFFFFD34D)
private val LineInvalid = Color(0xFFFF5449)
private val LineHalo = Color(0xFF111111).copy(alpha = 0.75f)

/** Tutqiçlarni rasm çetida ham ushlab bölishi uçun, rasmdan tashqarida qölgan bo'sh joy. */
val CornerInset: Dp = 24.dp

/**
 * Rasm üstida 4 burçak tutqiçi. Koordinatalar 0..1 (rasmga nisbatan); selektor rasmdan [CornerInset] kattaroq, rasm
 * ichki to'rtburçakda turadi. Tutqiçdan uzoq bosiş jestni qabul qilmaydi (sahifa surilaveradi).
 * [valid] `false` bölsa çiziq qizil.
 */
@Composable
fun CornerPicker(
    corners: List<ScanPoint>,
    valid: Boolean,
    onCorners: (List<ScanPoint>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(corners)
    val change by rememberUpdatedState(onCorners)
    val lineColor = if (valid) LineValid else LineInvalid
    val description = "Burçaklar: 4 ta tutqiç. Tutqiçni surib to'rtburçakni hujjatga mos qiling."

    Box(
        modifier
            .semantics {
                contentDescription = description
                customActions = buildList {
                    for (i in CORNER_NAMES.indices) {
                        add(CustomAccessibilityAction("${CORNER_NAMES[i]} burçak: yuqoriga") { nudge(current, i, 0f, -NUDGE, change) })
                        add(CustomAccessibilityAction("${CORNER_NAMES[i]} burçak: pastga") { nudge(current, i, 0f, NUDGE, change) })
                        add(CustomAccessibilityAction("${CORNER_NAMES[i]} burçak: chapga") { nudge(current, i, -NUDGE, 0f, change) })
                        add(CustomAccessibilityAction("${CORNER_NAMES[i]} burçak: o'ngga") { nudge(current, i, NUDGE, 0f, change) })
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inset = CornerInset.toPx()
                    val iw = (size.width - 2f * inset).coerceAtLeast(1f)
                    val ih = (size.height - 2f * inset).coerceAtLeast(1f)
                    val reach = GRAB_RADIUS.toPx()
                    val start = current
                    var grab = -1
                    var best = Float.MAX_VALUE
                    for (i in start.indices) {
                        val c = Offset(inset + start[i].x * iw, inset + start[i].y * ih)
                        val d = (down.position - c).getDistance()
                        if (d <= reach && d < best) {
                            best = d
                            grab = i
                        }
                    }
                    if (grab < 0) return@awaitEachGesture

                    down.consume()
                    var list = start
                    drag(down.id) { ch ->
                        val d = ch.positionChange()
                        val p = list[grab]
                        val moved = ScanPoint(
                            (p.x + d.x / iw).coerceIn(0f, 1f),
                            (p.y + d.y / ih).coerceIn(0f, 1f),
                        )
                        list = list.toMutableList().also { it[grab] = moved }
                        change(list)
                        ch.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = CornerInset.toPx()
            val iw = size.width - 2f * inset
            val ih = size.height - 2f * inset
            val pts = corners.map { Offset(inset + it.x * iw, inset + it.y * ih) }
            if (pts.size == 4) {
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until 4) lineTo(pts[i].x, pts[i].y)
                    close()
                }
                drawPath(path, lineColor.copy(alpha = 0.14f))
                drawPath(path, LineHalo, style = Stroke(width = 5.dp.toPx()))
                drawPath(path, lineColor, style = Stroke(width = 2.5.dp.toPx()))
                val radius = 12.dp.toPx()
                for (c in pts) {
                    drawCircle(LineHalo, radius + 1.5.dp.toPx(), c)
                    drawCircle(Color.White.copy(alpha = 0.3f), radius, c)
                    drawCircle(lineColor, radius, c, style = Stroke(width = 3.dp.toPx()))
                    drawCircle(lineColor, 2.dp.toPx(), c)
                }
            }
        }
    }
}

/** TalkBack siljitişi: [index]-tutqiçni (dx, dy) ga suradi, 0..1 çegarasida qoldiradi. */
private fun nudge(
    list: List<ScanPoint>,
    index: Int,
    dx: Float,
    dy: Float,
    change: (List<ScanPoint>) -> Unit,
): Boolean {
    if (index !in list.indices) return false
    val p = list[index]
    val moved = ScanPoint((p.x + dx).coerceIn(0f, 1f), (p.y + dy).coerceIn(0f, 1f))
    change(list.toMutableList().also { it[index] = moved })
    return true
}
