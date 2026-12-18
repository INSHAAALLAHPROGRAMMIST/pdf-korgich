package uz.pdfkorgich.ilova.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uz.pdfkorgich.ilova.PdfController
import uz.pdfkorgich.ilova.engine.CropSel
import uz.pdfkorgich.ilova.engine.LinkHit
import uz.pdfkorgich.ilova.engine.NPt
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.Stroke
import uz.pdfkorgich.ilova.engine.Tool
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val INVERT = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    ),
)

private val SELECTION_COLOR = Color(0x663B82F6)
private val HIT_COLOR = Color(0x66FF9800)
private val HIT_CURRENT_COLOR = Color(0xAAFF5722)
private val HIGHLIGHT_COLOR = Color(0x66FFEB3B)

private fun rectOf(a: NPt, b: NPt) = NRect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))

internal fun linkHit(links: List<LinkHit>, u: Float, v: Float): LinkHit? =
    links.firstOrNull { u in (it.rect.l - 0.01f)..(it.rect.r + 0.01f) && v in (it.rect.t - 0.006f)..(it.rect.b + 0.006f) }

@Composable
fun PageView(c: PdfController, index: Int, width: Dp) {
    val pageSize = c.sizes.getOrNull(index) ?: return
    val aspect = pageSize.w / pageSize.h
    val density = LocalDensity.current
    val wPx = with(density) { width.roundToPx() }.coerceAtLeast(1)
    val hPx = (wPx / aspect).roundToInt().coerceAtLeast(1)

    var bmp by remember(index, c.revision, c.clean) { mutableStateOf<Bitmap?>(c.cachedBitmap(index, wPx)) }
    LaunchedEffect(index, wPx, c.revision, c.clean) {
        val cached = c.cachedBitmap(index, wPx)
        if (cached != null) {
            bmp = cached
        } else {
            delay(100) // tez aylantirişda keraksiz renderni bekor qiladi
            c.renderPage(index, wPx, hPx)?.let { bmp = it }
        }
    }
    val image = remember(bmp) { bmp?.asImageBitmap() }
    // havolalarni oldindan yuklaş: bosiş umumiy qatlamda keşdan o'qiladi (c.cachedLinks)
    LaunchedEffect(index, c.revision) { c.links(index) }
    val selRects by produceState(emptyList<NRect>(), index, c.selection) { value = c.selectionRects(index) }

    val live = remember { mutableStateListOf<NPt>() }
    var cropDrag by remember { mutableStateOf<NRect?>(null) }

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(Color.White)
            .pointerInput(index, c.tool) {
                val w = this.size.width.toFloat().coerceAtLeast(1f)
                val h = this.size.height.toFloat().coerceAtLeast(1f)
                fun pt(o: Offset) = NPt((o.x / w).coerceIn(0f, 1f), (o.y / h).coerceIn(0f, 1f))
                when (c.tool) {
                    // Oqiş rejimida (matn tanlaş, havola bosiş) hamma harakatlarni sahifalar üstidagi umumiy
                    // qatlam qabul qiladi (PdfScreen.selectGestures): tanlanma sahifalar aro bölişi uçun.
                    Tool.Select -> Unit

                    Tool.Pen -> awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        live.clear()
                        live.add(pt(down.position))
                        drag(down.id) { ch ->
                            live.add(pt(ch.position))
                            ch.consume()
                        }
                        val pts = live.toList()
                        live.clear()
                        if (pts.isNotEmpty()) c.addStroke(Stroke(index, pts, c.penColor, 0.004f))
                    }

                    Tool.Crop -> awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val a = pt(down.position)
                        c.crop = null
                        drag(down.id) { ch ->
                            cropDrag = rectOf(a, pt(ch.position))
                            ch.consume()
                        }
                        val r = cropDrag
                        cropDrag = null
                        if (r != null && r.width > 0.03f && r.height > 0.02f) c.crop = CropSel(index, r)
                    }
                }
            },
    ) {
        if (image == null) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp).align(Alignment.Center),
                strokeWidth = 3.dp,
            )
        }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "${index + 1}-sahifa, ${c.pageCount} dan",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = if (c.invert) ColorFilter.colorMatrix(INVERT) else null,
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun rects(rs: List<NRect>, color: Color) {
                for (r in rs) drawRect(color, Offset(r.l * w, r.t * h), Size(r.width * w, r.height * h))
            }
            // qidiruv natijalari
            val current = c.hits.getOrNull(c.hitIndex)
            for (hit in c.hits) {
                if (hit.page == index) rects(hit.rects, if (hit === current) HIT_CURRENT_COLOR else HIT_COLOR)
            }
            // saqlanmagan belgilar
            for (hl in c.highlights) if (hl.page == index) rects(hl.rects, HIGHLIGHT_COLOR)
            // tanlangan matn
            rects(selRects, SELECTION_COLOR)
            // çizmalar
            for (s in c.strokes) if (s.page == index) drawStroke(s.points, Color(s.color), s.width * w)
            if (live.isNotEmpty()) drawStroke(live.toList(), Color(c.penColor), 0.004f * w)
            // rasm uçun tanlangan soha
            val cr = cropDrag ?: c.crop?.takeIf { it.page == index }?.rect
            if (cr != null) {
                val tl = Offset(cr.l * w, cr.t * h)
                val sz = Size(cr.width * w, cr.height * h)
                drawRect(Color(0x223B82F6), tl, sz)
                drawRect(
                    Color(0xFF3B82F6),
                    tl,
                    sz,
                    style = DrawStroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 9f))),
                )
            }
        }
    }
}

private fun DrawScope.drawStroke(points: List<NPt>, color: Color, widthPx: Float) {
    if (points.isEmpty()) return
    val w = size.width
    val h = size.height
    if (points.size == 1) {
        drawCircle(color, radius = widthPx / 2f, center = Offset(points[0].x * w, points[0].y * h))
        return
    }
    val path = Path().apply {
        moveTo(points[0].x * w, points[0].y * h)
        for (i in 1 until points.size) lineTo(points[i].x * w, points[i].y * h)
    }
    drawPath(path, color, style = DrawStroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
