package uz.pdfkorgich.ilova.engine

/**
 * Hamma koordinatalar "köringan" sahifaga nisbatan normallashtirilgan: u — çapdan o'ngga, v — yuqoridan pastga, 0..1.
 * Şuning uçun ular masştab (zoom) va sahifa aylantirilişidan bog'liq emas.
 */
data class NPt(val x: Float, val y: Float)

data class NRect(val l: Float, val t: Float, val r: Float, val b: Float) {
    fun contains(u: Float, v: Float): Boolean = u in l..r && v in t..b
    val width: Float get() = r - l
    val height: Float get() = b - t
}

data class PageSize(val w: Float, val h: Float)

data class LinkHit(val rect: NRect, val uri: String?, val page: Int?)

/**
 * Tanlangan matn: ([startPage], [startIdx]) dan ([endPage], [endIdx]) gaçha, ikkalasi ham kiritilgan.
 * Matn va to'rtburçaklar saqlanmaydi: ular kerak bölganda hisoblanadi (ko'p sahifali tanlanma yengil qoladi).
 */
data class Selection(val startPage: Int, val startIdx: Int, val endPage: Int, val endIdx: Int) {
    val pages: IntRange get() = startPage..endPage
}

/** Tanlanma uçidagi tutqiç joyi: [page] sahifaning (u, v) nuqtasi (matn qatorining pastki çeti). */
data class HandlePos(val page: Int, val u: Float, val v: Float)

data class Highlight(val page: Int, val rects: List<NRect>, val color: Int)

/** [width] — sahifa enining ulüşi sifatida. */
data class Stroke(val page: Int, val points: List<NPt>, val color: Int, val width: Float)

data class TocItem(val title: String, val page: Int, val depth: Int)

data class SearchHit(val page: Int, val start: Int, val length: Int, val rects: List<NRect>)

/** [srcPxWidth] — tanlangan narsa PDF'dagi rasm bölsa, uning asl eni (piksel): nusxa şu o'lçamda çiziladi. */
data class CropSel(val page: Int, val rect: NRect, val srcPxWidth: Int? = null)

/** Sahifadagi rasm: köringan sahifadagi joyi va asl piksel o'lçami. */
data class ImageHit(val rect: NRect, val pxWidth: Int, val pxHeight: Int)

enum class Tool { Select, Pen, Crop }
