package uz.pdfkorgich.ilova.engine

/** Sahifaning PDF fazosidagi (aylantirilmagan) qutisi va uning /Rotate qiymati. */
data class PageBox(
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val rotation: Int,
)

object Geometry {
    /**
     * Köringan sahifadagi (u, v) nuqtani (0..1, v pastga) PDF'ning "user space"iga aylantiradi.
     * Sahifa /Rotate bilan soat strelkasi bölib aylantirilgan bölsa, ham to'g'ri çiqadi.
     */
    fun toUser(box: PageBox, u: Float, v: Float): NPt {
        val w = box.width
        val h = box.height
        val (x, y) = when (((box.rotation % 360) + 360) % 360) {
            90 -> Pair(v * w, u * h)
            180 -> Pair((1f - u) * w, v * h)
            270 -> Pair((1f - v) * w, (1f - u) * h)
            else -> Pair(u * w, (1f - v) * h)
        }
        return NPt(box.left + x, box.bottom + y)
    }

    /** [toUser] ning teskarisi: PDF fazosidagi (x, y) nuqta köringan sahifada qayerda (u, v, 0..1). */
    fun fromUser(box: PageBox, x: Float, y: Float): NPt {
        val rx = x - box.left
        val ry = y - box.bottom
        val w = box.width
        val h = box.height
        return when (((box.rotation % 360) + 360) % 360) {
            90 -> NPt(ry / h, rx / w)
            180 -> NPt(1f - rx / w, ry / h)
            270 -> NPt(1f - ry / h, 1f - rx / w)
            else -> NPt(rx / w, 1f - ry / h)
        }
    }

    /** Köringan sahifa eni (PDF birligida): 90/270 da en va boy almaşadi. */
    fun displayedWidth(box: PageBox): Float =
        if (((box.rotation % 360) + 360) % 360 % 180 == 90) box.height else box.width
}
