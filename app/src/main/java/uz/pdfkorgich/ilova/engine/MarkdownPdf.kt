package uz.pdfkorgich.ilova.engine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream

/**
 * Markdown faylni bezakli A4 PDF'ga aylantiradi. Ilovada bitta şrift (Noto Sans) bor, şuning uçun
 * qalin — harfni çiziq bilan yo'ğonlaştiriş, qiya — ogdiriş, kod — standart Courier (siğmagan harfli
 * qator Noto Sans'da qoladi).
 */
object MarkdownPdf {
    private const val MARGIN = 40f
    private const val SIZE = 10.5f
    private const val CODE_SIZE = 9.5f
    private const val INDENT = 16f
    private const val PAD = 5f

    private val TEXT = intArrayOf(27, 27, 27)
    private val MUTED = intArrayOf(96, 96, 96)
    private val LINK = intArrayOf(26, 86, 176)
    private val SHADE = intArrayOf(242, 242, 244)
    private val LINE = intArrayOf(196, 196, 200)

    fun convert(src: File, dst: File, font: () -> InputStream) {
        val (bytes, cut) = TableReader.readHead(src, TextPdf.MAX_BYTES)
        var text = TableReader.decodeText(bytes)
        if (cut) text += "\n\n[Fayl juda katta: faqat boşlanişi körsatildi]"

        PDDocument().use { doc ->
            val noto = font().use { PDType0Font.load(doc, it, true) }
            Renderer(doc, noto).render(Markdown.parse(text))
            doc.save(dst)
        }
    }

    /** Sahifadagi bitta gorizontal tasma; sahifa faqat tasmalar orasidan bö'linadi. */
    private class Row(
        val height: Float,
        val space: Boolean = false,
        val keep: Boolean = false, // keyingi tasma bilan bir sahifada qolsin
        val draw: (PDPageContentStream, PDPage, Float) -> Unit = { _, _, _ -> },
    )

    private class Renderer(private val doc: PDDocument, private val noto: PDFont) {
        private val widths = HashMap<Int, Float?>()
        private fun notoWidth(cp: Int): Float? = widths.getOrPut(cp) {
            try {
                noto.getStringWidth(String(Character.toChars(cp))) / 1000f
            } catch (e: Exception) {
                null
            }
        }

        private fun courier(text: String) = text.all { it.code in 0x20..0x7E || (it.code in 0xA1..0xFF && it.code != 0xAD) }

        private fun fontOf(s: Span): PDFont = if (s.code && courier(s.text)) PDType1Font.COURIER else noto
        private fun sizeOf(s: Span, size: Float) = if (s.code) size * 0.92f else size

        private fun width(s: Span, size: Float): Float {
            if (s.code && courier(s.text)) return s.text.length * 0.6f * sizeOf(s, size)
            var w = 0f
            var i = 0
            while (i < s.text.length) {
                val cp = s.text.codePointAt(i)
                i += Character.charCount(cp)
                w += notoWidth(cp) ?: 0f
            }
            return w * sizeOf(s, size)
        }

        /** Şriftda yöq belgilar almaştiriladi; qatorni bö'luvçi "\n" saqlanadi. */
        private fun clean(spans: List<Span>): List<Span> = spans.map { s ->
            s.copy(text = s.text.split('\n').joinToString("\n") { part -> TextPdf.clean(part) { notoWidth(it) != null } })
        }

        private fun wrap(spans: List<Span>, max: Float, size: Float): List<List<Span>> =
            wrapSpans(clean(spans), max) { piece -> width(piece, size) }

        fun render(blocks: List<Block>) {
            val page = PDRectangle.A4
            val rows = layout(blocks, MARGIN, page.width - 2 * MARGIN, TEXT)
            var current: PDPage? = null
            var cs: PDPageContentStream? = null
            var y = 0f
            var atTop = true
            fun newPage() {
                cs?.close()
                val p = PDPage(page)
                doc.addPage(p)
                current = p
                cs = PDPageContentStream(doc, p)
                y = page.height - MARGIN
                atTop = true
            }
            newPage()
            try {
                for ((n, row) in rows.withIndex()) {
                    var need = row.height
                    var k = n
                    while (rows[k].keep && k + 1 < rows.size) need += rows[++k].height
                    if (y - need < MARGIN && !atTop) newPage()
                    if (atTop && row.space) continue
                    row.draw(cs!!, current!!, y)
                    y -= row.height
                    atTop = false
                }
            } finally {
                cs?.close()
            }
        }

        private fun layout(blocks: List<Block>, x: Float, w: Float, color: IntArray): List<Row> {
            val rows = ArrayList<Row>()
            var previous: Block? = null
            for (block in blocks) {
                if (previous != null) {
                    val gap = when {
                        block is Block.Heading -> 12f
                        previous is Block.Heading -> 4f
                        block is Block.Item && previous is Block.Item -> 2f
                        else -> 8f
                    }
                    rows.add(Row(gap, space = true, keep = previous is Block.Heading))
                }
                when (block) {
                    is Block.Heading -> heading(rows, block, x, w, color)
                    is Block.Paragraph -> text(rows, block.spans, x, w, SIZE, color)
                    is Block.Item -> item(rows, block, x, w, color)
                    is Block.Quote -> for (r in layout(block.blocks, x + INDENT, w - INDENT, MUTED)) {
                        rows.add(
                            Row(r.height, r.space, r.keep) { cs, p, top ->
                                fill(cs, x + 2f, top - r.height, 3f, r.height, LINE)
                                r.draw(cs, p, top)
                            },
                        )
                    }
                    is Block.Code -> code(rows, block.lines, x, w)
                    is Block.Table -> table(rows, block, x, w, color)
                    Block.Rule -> rows.add(Row(10f) { cs, _, top -> line(cs, x, top - 5f, x + w, top - 5f) })
                }
                previous = block
            }
            return rows
        }

        private fun text(
            rows: MutableList<Row>,
            spans: List<Span>,
            x: Float,
            w: Float,
            size: Float,
            color: IntArray,
            keep: Boolean = false,
            first: ((PDPageContentStream, Float) -> Unit)? = null,
        ) {
            wrap(spans, w, size).forEachIndexed { n, line ->
                rows.add(
                    Row(size * 1.45f, keep = keep) { cs, page, top ->
                        val base = top - size * 1.05f
                        if (n == 0) first?.invoke(cs, base)
                        draw(cs, page, line, x, base, size, color)
                    },
                )
            }
        }

        private fun heading(rows: MutableList<Row>, h: Block.Heading, x: Float, w: Float, color: IntArray) {
            val size = when (h.level) {
                1 -> 19f
                2 -> 15.5f
                3 -> 13f
                else -> 11f
            }
            text(rows, h.spans.map { it.copy(bold = true) }, x, w, size, color, keep = true)
            if (h.level <= 2) rows.add(Row(5f, keep = true) { cs, _, top -> line(cs, x, top - 2f, x + w, top - 2f) })
        }

        private fun item(rows: MutableList<Row>, item: Block.Item, x: Float, w: Float, color: IntArray) {
            val left = x + INDENT * minOf(item.depth, 6)
            val marker = if (item.task != null) "" else item.marker
            val hang = maxOf(INDENT, width(Span("$marker "), SIZE) + 2f)
            text(rows, item.spans, left + hang, w - (left - x) - hang, SIZE, color) { cs, base ->
                val done = item.task
                if (done == null) {
                    if (marker.isNotEmpty()) show(cs, Span(marker), left + 2f, base, SIZE, color)
                } else { // katakça
                    stroke(cs, color)
                    cs.setLineWidth(0.8f)
                    cs.addRect(left + 1f, base - 0.5f, 8f, 8f)
                    cs.stroke()
                    if (done) {
                        cs.setLineWidth(1.4f)
                        cs.moveTo(left + 2.5f, base + 3.5f)
                        cs.lineTo(left + 4.5f, base + 1.5f)
                        cs.lineTo(left + 7.5f, base + 6f)
                        cs.stroke()
                    }
                }
            }
        }

        private fun code(rows: MutableList<Row>, source: List<String>, x: Float, w: Float) {
            val lines = source.flatMap { raw ->
                val clean = TextPdf.clean(raw) { notoWidth(it) != null }
                val mono = courier(clean)
                TextPdf.wrap(clean, w - 2 * PAD) { cp ->
                    // aralaş qator bö'lagi Courier'da çizilişi ham mumkin: kengroği olinadi
                    (if (mono) 0.6f else maxOf(0.6f, notoWidth(cp) ?: 0f)) * CODE_SIZE * 0.92f
                }
            }.ifEmpty { listOf("") }
            lines.forEachIndexed { n, text ->
                val top = if (n == 0) 3f else 0f
                val bottom = if (n == lines.lastIndex) 3f else 0f
                rows.add(
                    Row(CODE_SIZE * 1.4f + top + bottom) { cs, _, y ->
                        val height = CODE_SIZE * 1.4f + top + bottom
                        fill(cs, x, y - height, w, height, SHADE)
                        if (text.isNotEmpty()) {
                            val span = Span(text, code = true)
                            show(cs, span, x + PAD, y - top - CODE_SIZE, sizeOf(span, CODE_SIZE), TEXT)
                        }
                    },
                )
            }
        }

        private fun table(rows: MutableList<Row>, table: Block.Table, x: Float, w: Float, color: IntArray) {
            val cols = table.align.size
            val size = SIZE - 0.5f
            if (cols * 28f > w) { // juda keng jadval: oddiy qatorlar
                for (r in table.rows) {
                    text(rows, r.flatMapIndexed { c, cell -> if (c == 0) cell else listOf(Span(" | ")) + cell }, x, w, size, color)
                }
                return
            }
            val cells = table.rows.mapIndexed { n, r ->
                r.map { cell -> clean(if (n == 0) cell.map { it.copy(bold = true) } else cell) }
            }
            val natural = List(cols) { c -> cells.maxOf { r -> r[c].sumOf { width(it, size).toDouble() }.toFloat() } + 2 * PAD + 1f }
            val column = columns(natural, w)
            val total = column.sum()
            val step = size * 1.4f

            cells.forEachIndexed { n, r ->
                val wrapped = r.mapIndexed { c, cell -> wrapSpans(cell, column[c] - 2 * PAD) { width(it, size) } }
                val count = wrapped.maxOf { it.size }
                for (k in 0 until count) {
                    val top = if (k == 0) 2f else 0f
                    val bottom = if (k == count - 1) 3f else 0f
                    rows.add(
                        Row(step + top + bottom, keep = n == 0) { cs, page, y ->
                            val height = step + top + bottom
                            if (n == 0) fill(cs, x, y - height, total, height, SHADE)
                            var left = x
                            for (c in 0 until cols) {
                                val piece = wrapped[c].getOrNull(k)
                                if (piece != null) {
                                    val used = piece.sumOf { width(it, size).toDouble() }.toFloat()
                                    val free = column[c] - 2 * PAD - used
                                    val shift = when (table.align[c]) {
                                        0 -> free / 2
                                        1 -> free
                                        else -> 0f
                                    }
                                    draw(cs, page, piece, left + PAD + maxOf(0f, shift), y - top - size, size, color)
                                }
                                line(cs, left, y, left, y - height)
                                left += column[c]
                            }
                            line(cs, left, y, left, y - height)
                            if (k == 0) line(cs, x, y, left, y)
                            if (k == count - 1) line(cs, x, y - height, left, y - height)
                        },
                    )
                }
            }
        }

        private fun draw(
            cs: PDPageContentStream,
            page: PDPage,
            line: List<Span>,
            x: Float,
            base: Float,
            size: Float,
            color: IntArray,
        ) {
            var left = x
            for (span in line) {
                if (span.text.isEmpty()) continue
                val w = width(span, size)
                val own = sizeOf(span, size)
                val ink = if (span.link != null) LINK else color
                if (span.code) fill(cs, left - 1f, base - own * 0.28f, w + 2f, own * 1.25f, SHADE)
                show(cs, span, left, base, own, ink)
                if (span.strike) fill(cs, left, base + own * 0.28f, w, 0.7f, ink)
                if (span.link != null) {
                    fill(cs, left, base - 1.8f, w, 0.6f, ink)
                    val annotation = PDAnnotationLink()
                    annotation.rectangle = PDRectangle(left, base - 3f, w, own + 4f)
                    annotation.action = PDActionURI().apply { uri = span.link }
                    annotation.borderStyle = PDBorderStyleDictionary().apply { width = 0f }
                    page.annotations.add(annotation)
                }
                left += w
            }
        }

        private fun show(cs: PDPageContentStream, span: Span, x: Float, y: Float, size: Float, color: IntArray) {
            cs.setNonStrokingColor(color[0], color[1], color[2])
            if (span.bold) {
                stroke(cs, color)
                cs.setLineWidth(size * 0.03f)
            }
            cs.beginText()
            cs.setFont(fontOf(span), size)
            if (span.bold) cs.setRenderingMode(RenderingMode.FILL_STROKE)
            cs.setTextMatrix(Matrix(1f, 0f, if (span.italic) 0.2f else 0f, 1f, x, y))
            cs.showText(span.text)
            if (span.bold) cs.setRenderingMode(RenderingMode.FILL)
            cs.endText()
        }

        private fun stroke(cs: PDPageContentStream, color: IntArray) = cs.setStrokingColor(color[0], color[1], color[2])

        private fun fill(cs: PDPageContentStream, x: Float, y: Float, w: Float, h: Float, color: IntArray) {
            cs.setNonStrokingColor(color[0], color[1], color[2])
            cs.addRect(x, y, w, h)
            cs.fill()
        }

        private fun line(cs: PDPageContentStream, x1: Float, y1: Float, x2: Float, y2: Float) {
            stroke(cs, LINE)
            cs.setLineWidth(0.7f)
            cs.moveTo(x1, y1)
            cs.lineTo(x2, y2)
            cs.stroke()
        }
    }

    /** Ustun enlari: tor ustunlar ö'z enini oladi, qolgan joy keng ustunlarga teng bö'linadi. */
    internal fun columns(natural: List<Float>, max: Float): List<Float> {
        val out = natural.toMutableList()
        var left = max
        var count = natural.size
        for (c in natural.indices.sortedBy { natural[it] }) {
            out[c] = minOf(natural[c], left / count)
            left -= out[c]
            count--
        }
        return out
    }

    /**
     * Bezakli matnni [max] enga bö'ladi: probeldan, so'z siğmasa içidan. So'z bir neça bezakdan iborat
     * bö'lişi mumkin. "\n" — majburiy yangi qator. Kamida bitta (bö'ş bö'lsa ham) qator qaytadi.
     */
    internal fun wrapSpans(spans: List<Span>, max: Float, width: (Span) -> Float): List<List<Span>> {
        val lines = ArrayList<List<Span>>()
        var line = ArrayList<Span>()
        var used = 0f
        val word = ArrayList<Span>()
        val gap = ArrayList<Span>()

        fun add(s: Span) {
            val last = line.lastOrNull()
            if (last != null && last.copy(text = "") == s.copy(text = "")) {
                line[line.size - 1] = last.copy(text = last.text + s.text)
            } else {
                line.add(s)
            }
            used += width(s)
        }
        fun newLine() {
            lines.add(line)
            line = ArrayList()
            used = 0f
        }
        fun flushWord() {
            if (word.isEmpty()) return
            val wordWidth = word.sumOf { width(it).toDouble() }.toFloat()
            if (line.isNotEmpty() && used + gap.sumOf { width(it).toDouble() }.toFloat() + wordWidth > max) {
                newLine()
            } else if (line.isNotEmpty()) {
                gap.forEach(::add)
            }
            gap.clear()
            if (used + wordWidth <= max) {
                word.forEach(::add)
            } else { // qatordan uzun so'z (manzil kabi): belgi-belgi
                for (piece in word) {
                    var i = 0
                    while (i < piece.text.length) {
                        val n = Character.charCount(piece.text.codePointAt(i))
                        val one = piece.copy(text = piece.text.substring(i, i + n))
                        if (line.isNotEmpty() && used + width(one) > max) newLine()
                        add(one)
                        i += n
                    }
                }
            }
            word.clear()
        }

        for (span in spans) {
            var start = 0
            val t = span.text
            for (i in 0..t.length) {
                val c = if (i < t.length) t[i] else null
                if (c != null && c != ' ' && c != '\n') continue
                if (i > start) word.add(span.copy(text = t.substring(start, i)))
                start = i + 1
                if (c == ' ') {
                    flushWord()
                    gap.add(span.copy(text = " "))
                } else if (c == '\n') {
                    flushWord()
                    gap.clear()
                    newLine()
                }
            }
        }
        flushWord()
        if (line.isNotEmpty() || lines.isEmpty()) lines.add(line)
        return lines
    }
}
