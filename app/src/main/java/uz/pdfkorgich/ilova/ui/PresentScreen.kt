package uz.pdfkorgich.ilova.ui

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import uz.pdfkorgich.ilova.PdfController
import kotlin.math.roundToInt

/**
 * Taqdimot rejimi: to'liq ekran, qora fon, sahifa ekranga siğadi. Keçiriş: barmoq bilan sürişda, ekranning
 * çap üçdan birini bosişda (orqaga) yoki qolgan qismini bosişda (oldinga), hajm tugmalari va klikker bilan.
 * Ekran öçmaydi. Orqaga tugmasi çiqarib yuboradi.
 */
@Composable
fun PresentScreen(c: PdfController) {
    val view = LocalView.current
    val activity = LocalContext.current as? Activity

    // tizim panellarini yashirish va ekranni yoqiq saqlaş
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
    BackHandler { c.stopPresent() }

    val pager = rememberPagerState(initialPage = c.presentPage) { c.pageCount }
    // tashqi tugmalar (c.presentStep) va sürişni bir-biriga moslaş
    LaunchedEffect(c.presentPage) {
        if (pager.currentPage != c.presentPage) pager.animateScrollToPage(c.presentPage)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { c.presentPage = it }
    }

    var showCounter by remember { mutableStateOf(true) }
    LaunchedEffect(c.presentPage) {
        showCounter = true
        delay(1500)
        showCounter = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (pos.x < size.width / 3f) c.presentStep(-1) else c.presentStep(1)
                }
            },
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { index ->
            SlidePage(c, index)
        }
        if (showCounter) {
            // taqdimot fonida qora, shuning uçun hisoblagiç qorong'i plitka ustida (kunduz/tun'ga bog'liq emas)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.65f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    "${c.presentPage + 1} / ${c.pageCount}",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SlidePage(c: PdfController, index: Int) {
    val s = c.sizes.getOrNull(index)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (s == null) return@BoxWithConstraints
        val density = LocalDensity.current
        val availW = with(density) { maxWidth.toPx() }
        val availH = with(density) { maxHeight.toPx() }
        // sahifa ekranga siğadigan eng katta o'lçamda (nisbat saqlanadi)
        val k = minOf(availW / s.w, availH / s.h)
        val wPx = (s.w * k).roundToInt().coerceAtLeast(1)
        val hPx = (s.h * k).roundToInt().coerceAtLeast(1)
        var bmp by remember(index, c.revision, c.clean) { mutableStateOf<Bitmap?>(c.cachedBitmap(index, wPx)) }
        LaunchedEffect(index, wPx, c.revision, c.clean) {
            val cached = c.cachedBitmap(index, wPx)
            if (cached != null) bmp = cached else c.renderPage(index, wPx, hPx)?.let { bmp = it }
        }
        val image = remember(bmp) { bmp?.asImageBitmap() }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "${index + 1}-sahifa, ${c.pageCount} dan",
                modifier = Modifier.size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() }),
                contentScale = ContentScale.FillBounds,
            )
        } else {
            CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f))
        }
    }
}
