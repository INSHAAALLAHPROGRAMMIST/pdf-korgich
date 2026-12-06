package uz.pdfkorgich.ilova.engine

import kotlin.math.abs

/**
 * OCR ba'zan bitta qatorni ikki bö'lakka ajratadi (soya çegarasida, qiyşiq suratda) va bö'laklarni boşqa qatorlardan
 * keyin beradi: nusxada "C:\Windows\spool\DR" bir necha qator ustma-ust, "VERS\x64\..." esa ularning ostida çiqadi.
 * Bu yerda bir qatordagi yaqin bö'laklar qayta birlashtiriladi. Ustunlar (katta oraliq) va oddiy bo'yiça ketma-ket
 * qatorlar o'zgarmaydi. Şuningdek, belgilar oralig'idagi juda kiçik "probel"lar (OCR qö'yan soxta bö'linişlar) olib tashlanadi.
 */
internal fun tidyWords(words: List<OcrWord>): List<OcrWord> {
    if (words.isEmpty()) return words
    val rows = ArrayList<TidyRow>()
    for (line in OcrLayer.splitLines(words)) {
        val cand = TidyRow(line.toMutableList())
        var host: TidyRow? = null
        for (i in rows.indices.reversed().take(HOST_WINDOW)) {
            val row = rows[i]
            val hh = maxOf(row.h, cand.h)
            if (abs(row.cy - cand.cy) > 0.5f * hh) continue
            val gap = when {
                cand.l >= row.r -> cand.l - row.r
                row.l >= cand.r -> row.l - cand.r
                else -> -1f // ustma-ust: bir qatorning bö'laklari emas
            }
            if (gap >= 0f && gap <= MAX_PIECE_GAP * hh) {
                host = row
                break
            }
        }
        if (host == null) {
            rows += cand
        } else {
            host.words.addAll(cand.words)
            host.words.sortBy { it.rect.l }
            host.refresh()
        }
    }

    val out = ArrayList<OcrWord>(words.size)
    for (row in rows) {
        val first = out.size
        var cur: OcrWord? = null
        for (w in row.words) {
            val c = cur
            if (c != null && w.rect.l - c.rect.r <= MAX_JOIN_GAP * row.h && w.rect.l - c.rect.r >= -0.3f * row.h) {
                cur = OcrWord(
                    c.text + w.text,
                    NRect(
                        minOf(c.rect.l, w.rect.l), minOf(c.rect.t, w.rect.t),
                        maxOf(c.rect.r, w.rect.r), maxOf(c.rect.b, w.rect.b),
                    ),
                    false,
                )
            } else {
                if (c != null) out += c.copy(endOfLine = false)
                cur = w.copy(endOfLine = false)
            }
        }
        cur?.let { out += it.copy(endOfLine = false) }
        if (out.size > first) out[out.lastIndex] = out.last().copy(endOfLine = true)
    }
    return out
}

private const val HOST_WINDOW = 40

/** Bö'laklar orasidagi eng katta bo'sh joy (qator balandligining ulüşi): undan katta bölsa, bu boşqa ustun. */
private const val MAX_PIECE_GAP = 0.5f

/** Bundan kiçik oraliq probel emas, OCR'ning soxta bö'linişi deb olinadi (oddiy probel ~0.25 balandlik). */
private const val MAX_JOIN_GAP = 0.1f

private class TidyRow(val words: MutableList<OcrWord>) {
    var cy = 0f
    var h = 0f
    var l = 0f
    var r = 0f

    init {
        refresh()
    }

    fun refresh() {
        cy = tidyMedian(words.map { (it.rect.t + it.rect.b) / 2f })
        h = tidyMedian(words.map { it.rect.b - it.rect.t })
        l = words.minOf { it.rect.l }
        r = words.maxOf { it.rect.r }
    }
}

private fun tidyMedian(xs: List<Float>): Float = xs.sorted()[xs.size / 2]
