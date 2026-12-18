package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.pdfkorgich.ilova.engine.ops.ScanPoint

/** Tutqiçni ushlaş maydoni (radiusi): 24dp, ya'ni diametri 48dp. */
private val GRAB_RADIUS = 24.dp

/** Tutqiçlarni rasm çetida ham ushlab bölishi uçun, rasmdan tashqarida qölgan bo'sh joy. */
val CornerInset: Dp = 16.dp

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
    val lineColor = if (valid) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    val handleFill = MaterialTheme.colorScheme.surface
    val description = "Burçaklar: 4 ta tutqiç. Tutqiçni surib to'rtburçakni hujjatga mos qiling."

    Box(
        modifier
            .semantics { contentDescription = description }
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
                drawPath(path, Color.Black.copy(alpha = 0.12f))
                drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx()))
                val radius = 9.dp.toPx()
                for (c in pts) {
                    drawCircle(handleFill, radius, c)
                    drawCircle(lineColor, radius, c, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
}
