package uz.pdfkorgich.ilova.engine.ops

/**
 * Sahifa oraliği: «1-3, 7, 9-». Foydalanuvçi sahifalarni 1 dan sanaydi; ichkarida 0 dan.
 * Xato xabarlari töğridan-töğri foydalanuvçiga körsatiladi.
 */
object PageRanges {

    sealed class Result {
        /** [ranges] — yozilgan tartibda, 0 dan sanalgan, ikkala uçi kiritilgan oraliqlar. */
        data class Ok(val ranges: List<IntRange>) : Result() {
            /** Sahifalar yozilgan tartibda (takrorlar saqlanadi). */
            val pages: List<Int> get() = ranges.flatMap { it.toList() }
        }

        data class Error(val message: String) : Result()
    }

    private val TOKEN = Regex("""^(\d+)?-(\d+)?$|^(\d+)$""")

    /** [total] — hujjatdagi sahifalar soni (kamida 1). */
    fun parse(text: String, total: Int): Result {
        val normalized = text
            .replace('–', '-')
            .replace('—', '-')
            .replace('‑', '-')
            .replace('−', '-')
            .replace(';', ',')
            .trim()
        if (normalized.isEmpty()) return Result.Error("Sahifa oraliğini kiriting. Masalan: 1-3, 7")

        val out = ArrayList<IntRange>()
        for (raw in normalized.split(',')) {
            val tok = raw.replace(" ", "").replace("\t", "")
            if (tok.isEmpty()) continue
            if (tok.any { !(it.isDigit() || it == '-') }) {
                return Result.Error("«$tok»: faqat raqam, vergul va tire")
            }
            val m = TOKEN.matchEntire(tok) ?: return Result.Error("«$tok»: faqat raqam, vergul va tire")
            val range: IntRange
            if (m.groupValues[3].isNotEmpty()) {
                val n = m.groupValues[3].toIntOrNull() ?: return Result.Error("«$tok»: hujjatda $total sahifa bor")
                if (n < 1 || n > total) return Result.Error("«$tok»: hujjatda $total sahifa bor")
                range = (n - 1)..(n - 1)
            } else {
                val a = m.groupValues[1]
                val b = m.groupValues[2]
                if (a.isEmpty() && b.isEmpty()) return Result.Error("«$tok»: raqam yetişmaydi")
                val from = if (a.isEmpty()) 1 else a.toIntOrNull() ?: return Result.Error("«$tok»: hujjatda $total sahifa bor")
                val to = if (b.isEmpty()) total else b.toIntOrNull() ?: return Result.Error("«$tok»: hujjatda $total sahifa bor")
                if (from > to) return Result.Error("«$tok»: boşi oxiridan katta")
                if (from < 1 || to > total) return Result.Error("«$tok»: hujjatda $total sahifa bor")
                range = (from - 1)..(to - 1)
            }
            out.add(range)
        }
        if (out.isEmpty()) return Result.Error("Sahifa oraliğini kiriting. Masalan: 1-3, 7")
        return Result.Ok(out)
    }

    /** «Har [n] sahifada»: [total] sahifa [n] tadan bölaklarga bölinadi (oxirgisi qisqaroq bölişi mumkin). */
    fun everyN(total: Int, n: Int): List<IntRange> {
        require(total >= 1 && n >= 1)
        val out = ArrayList<IntRange>()
        var start = 0
        while (start < total) {
            val end = minOf(start + n, total) - 1
            out.add(start..end)
            start = end + 1
        }
        return out
    }

    /** Oraliqni foydalanuvçi uçun yozadi: 0..2 → «1-3», 6..6 → «7». */
    fun label(r: IntRange): String = if (r.first == r.last) "${r.first + 1}" else "${r.first + 1}-${r.last + 1}"
}
