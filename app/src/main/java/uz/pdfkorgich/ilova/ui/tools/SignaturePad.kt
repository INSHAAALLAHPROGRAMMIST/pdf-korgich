package uz.pdfkorgich.ilova.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Imzo çizadigan maydon. [strokes] — çiziqlar; nuqta koordinatalari maydon ENIGA nisbatan (x va y ikkalasi ham
 * px / en), şuning uçun maydon ölçami özgarsa ham şakl buzilmaydi. Har yangi çiziq tugaganda (va çizilayotganda)
 * [onStrokes] yangi ro'yxat bilan çaqiriladi.
 */
@Composable
fun SignaturePad(
    strokes: List<List<Offset>>,
    onStrokes: (List<List<Offset>>) -> Unit,
    ink: Color,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val current by rememberUpdatedState(strokes)
    val change by rememberUpdatedState(onStrokes)
    val border = MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(16.dp)
    // Varaq har doim oq (qora/ko'k siyoh tun rejimida ham körinsin): atayin qattiq rang.
    val paper = Color.White

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(paper)
            .border(1.dp, border, shape)
            .semantics { contentDescription = "Imzo çizish maydoni. Barmoq bilan çizing. Çizilgan çiziqlar soni: ${strokes.size}." }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val before = current
                    val pts = ArrayList<Offset>()
                    pts.add(Offset(down.position.x / w, down.position.y / w))
                    down.consume()
                    change(before + listOf(pts.toList()))
                    drag(down.id) { ch ->
                        pts.add(Offset(ch.position.x / w, ch.position.y / w))
                        change(before + listOf(pts.toList()))
                        ch.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (strokes.isEmpty()) {
            Text(
                "Imzoyingizni şu yerga çizing",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF6B6B6B),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp),
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val pen = 3.dp.toPx()
            for (s in strokes) {
                if (s.isEmpty()) continue
                if (s.size == 1) {
                    drawCircle(ink, pen / 2f, Offset(s[0].x * w, s[0].y * w))
                    continue
                }
                val path = Path()
                path.moveTo(s[0].x * w, s[0].y * w)
                for (i in 1 until s.size) path.lineTo(s[i].x * w, s[i].y * w)
                drawPath(path, ink, style = Stroke(width = pen, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
