package uz.pdfkorgich.ilova.engine.ops

import android.graphics.Bitmap

/**
 * Qog'oz burçaklarini avtomatik topiş (OpenCV'siz, sof Kotlin).
 *
 * Yö'l: rasm ~240 px eniga kiçraytiriladi, kulrangga o'tkaziladi, 3x3 yumshatiladi, Otsu çegarasi bilan ikki sinfga
 * bölinadi; markaz atrofidagi (~20%) piksellar ko'proq tegişli sinf «qog'oz» deb olinadi (yorqin yoki qorong'i).
 * Qog'oz sinfining eng katta bog'langan komponenti olinadi, ichki teşiklari to'ldiriladi va uning 4 ta ekstremal
 * nuqtasi (x+y va x−y ning eng kiçik/eng katta qiymati) burçak bö'ladi. Natija ishonçsiz bölsa — `null`.
 */
object ScanDetect {

    /** Ishlaş uçun kiçraytirilgan rasmning eng katta eni (piksel). */
    const val WORK_WIDTH = 240

    /** Qog'oz rasmning ştuncha bö'lagidan kam bölmasligi kerak. */
    const val MIN_FRACTION = 0.15f

    /** Qog'oz rasmning ştuncha bö'lagidan ko'p bölsa — butun rasm (qog'oz çegarasi topilmagan). */
    const val MAX_FRACTION = 0.99f

    /**
     * [bitmap] dagi qog'oz burçaklari (0..1 nisbiy; yuqori-çap, yuqori-öng, pastki-öng, pastki-çap) yoki topilmasa
     * `null`. [bitmap] ga tegilmaydi (recycle qilinmaydi).
     */
    fun detectCorners(bitmap: Bitmap): List<ScanPoint>? {
        if (bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8) return null
        return try {
            detectInternal(bitmap)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private fun detectInternal(bitmap: Bitmap): List<ScanPoint>? {
        val w: Int
        val h: Int
        val pixels: IntArray
        if (bitmap.width > WORK_WIDTH) {
            w = WORK_WIDTH
            h = (bitmap.height.toLong() * WORK_WIDTH / bitmap.width).toInt().coerceAtLeast(8)
            val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
            pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            if (small !== bitmap) small.recycle()
        } else {
            w = bitmap.width
            h = bitmap.height
            pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        }
        return detectOnPixels(pixels, w, h)
    }

    /** Sof qism: [pixels] — ARGB, [w] x [h]. Testlar uçun ham ochiq. */
    internal fun detectOnPixels(pixels: IntArray, w: Int, h: Int): List<ScanPoint>? {
        // Avval «oqlik» (R,G,B ning eng kiçigi): oq qog'oz yuqori, rangli stol (yog'och) past bö'ladi.
        // Topilmasa — oddiy kulrang bilan.
        return detectWith(pixels, w, h, true) ?: detectWith(pixels, w, h, false)
    }

    private fun detectWith(pixels: IntArray, w: Int, h: Int, whiteness: Boolean): List<ScanPoint>? {
        val n = w * h
        if (w < 8 || h < 8 || pixels.size < n) return null

        val gray = IntArray(n)
        for (i in 0 until n) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            gray[i] = if (whiteness) minOf(r, minOf(g, b)) else (299 * r + 587 * g + 114 * b) / 1000
        }
        val blurred = boxBlur(gray, w, h)

        // Otsu
        val hist = IntArray(256)
        for (v in blurred) hist[v.coerceIn(0, 255)]++
        val thr = ScanOp.otsu(hist)

        // markaz atrofi: qaysi sinf ko'p
        val x0 = (w * 0.3f).toInt()
        val x1 = (w * 0.7f).toInt().coerceAtLeast(x0 + 1)
        val y0 = (h * 0.3f).toInt()
        val y1 = (h * 0.7f).toInt().coerceAtLeast(y0 + 1)
        var brightCount = 0
        var total = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            if (blurred[y * w + x] > thr) brightCount++
            total++
        }
        val paperIsBright = brightCount * 2 >= total
        val mask = BooleanArray(n) { (blurred[it] > thr) == paperIsBright }

        // eng katta bog'langan komponent (4 qo'shnili)
        val label = IntArray(n)
        val queue = IntArray(n)
        var bestId = 0
        var bestSize = 0
        var nextId = 0
        for (start in 0 until n) {
            if (!mask[start] || label[start] != 0) continue
            nextId++
            var head = 0
            var tail = 0
            queue[tail++] = start
            label[start] = nextId
            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % w
                val cy = cur / w
                if (cx > 0 && mask[cur - 1] && label[cur - 1] == 0) {
                    label[cur - 1] = nextId; queue[tail++] = cur - 1
                }
                if (cx < w - 1 && mask[cur + 1] && label[cur + 1] == 0) {
                    label[cur + 1] = nextId; queue[tail++] = cur + 1
                }
                if (cy > 0 && mask[cur - w] && label[cur - w] == 0) {
                    label[cur - w] = nextId; queue[tail++] = cur - w
                }
                if (cy < h - 1 && mask[cur + w] && label[cur + w] == 0) {
                    label[cur + w] = nextId; queue[tail++] = cur + w
                }
            }
            if (tail > bestSize) {
                bestSize = tail
                bestId = nextId
            }
        }
        if (bestId == 0) return null

        // teşiklarni to'ldirish: çegaradan komponentga kirmaydigan piksellarni bosib çiqamiz, yetilmaganlar — ichki
        val outside = BooleanArray(n)
        var head = 0
        var tail = 0
        fun seed(i: Int) {
            if (label[i] != bestId && !outside[i]) {
                outside[i] = true
                queue[tail++] = i
            }
        }
        for (x in 0 until w) {
            seed(x)
            seed((h - 1) * w + x)
        }
        for (y in 0 until h) {
            seed(y * w)
            seed(y * w + w - 1)
        }
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % w
            val cy = cur / w
            if (cx > 0) seed(cur - 1)
            if (cx < w - 1) seed(cur + 1)
            if (cy > 0) seed(cur - w)
            if (cy < h - 1) seed(cur + w)
        }

        var filled = 0
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE
        var maxDiff = Int.MIN_VALUE
        var tlX = 0; var tlY = 0
        var brX = 0; var brY = 0
        var blX = 0; var blY = 0
        var trX = 0; var trY = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (outside[y * w + x]) continue
            filled++
            val s = x + y
            val d = x - y
            if (s < minSum) { minSum = s; tlX = x; tlY = y }
            if (s > maxSum) { maxSum = s; brX = x; brY = y }
            if (d > maxDiff) { maxDiff = d; trX = x; trY = y }
            if (d < minDiff) { minDiff = d; blX = x; blY = y }
        }
        val fraction = filled.toFloat() / n
        if (fraction < MIN_FRACTION || fraction >= MAX_FRACTION) return null

        val fw = w.toFloat()
        val fh = h.toFloat()
        // piksel markazi emas, qog'oz çetidagi nuqta: öng/pastki burçaklarga +1 piksel
        val corners = listOf(
            ScanPoint(tlX / fw, tlY / fh),
            ScanPoint((trX + 1) / fw, trY / fh),
            ScanPoint((brX + 1) / fw, (brY + 1) / fh),
            ScanPoint(blX / fw, (blY + 1) / fh),
        )
        val ordered = ScanOp.orderCorners(corners)
        if (!ScanOp.isValidQuad(ordered)) return null
        val quadArea = ScanOp.area(ordered)
        if (quadArea < MIN_FRACTION || quadArea >= MAX_FRACTION) return null
        return ordered
    }

    /** 3x3 o'rtacha (çetlari takrorlanadi). */
    private fun boxBlur(src: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            val ya = if (y > 0) y - 1 else 0
            val yb = if (y < h - 1) y + 1 else h - 1
            for (x in 0 until w) {
                val xa = if (x > 0) x - 1 else 0
                val xb = if (x < w - 1) x + 1 else w - 1
                var s = 0
                for (yy in intArrayOf(ya, y, yb)) {
                    s += src[yy * w + xa] + src[yy * w + x] + src[yy * w + xb]
                }
                out[y * w + x] = s / 9
            }
        }
        return out
    }
}
