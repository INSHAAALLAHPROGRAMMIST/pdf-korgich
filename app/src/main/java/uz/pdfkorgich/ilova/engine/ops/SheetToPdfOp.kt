package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import uz.pdfkorgich.ilova.engine.FileKind
import uz.pdfkorgich.ilova.engine.MarkdownPdf
import uz.pdfkorgich.ilova.engine.Sheet
import uz.pdfkorgich.ilova.engine.TableReader
import uz.pdfkorgich.ilova.engine.TextPdf
import java.io.File
import kotlin.math.max
import kotlin.math.min

enum class SheetOrientation { Auto, Portrait, Landscape }

enum class SheetFontSize(val pt: Float) { Small(7.5f), Medium(9.5f) }

/** [repeatHeader] — birinçi qator har sahifada takrorlanadi; [grid] — katak çiziqlari. HTML uçun ikkalasi ahamiyatsiz. */
data class SheetToPdfParams(
    val orientation: SheetOrientation = SheetOrientation.Auto,
    val fontSize: SheetFontSize = SheetFontSize.Medium,
    val repeatHeader: Boolean = true,
    val grid: Boolean = true,
)

/**
 * «HTML va jadvaldan PDF»: CSV/TSV/XLSX/ODS kataklarini to'rli jadval qilib, HTML'ni soddalaştirilgan matn
 * (Markdown) qilib A4 PDF'ga çiqaradi. Kiriş — bitta fayl. HTML uçun WebView ishlatilmaydi.
 */
object SheetToPdfOp : PdfOp<SheetToPdfParams> {
    const val MAX_ROWS = TableReader.MAX_ROWS
    private const val MAX_HTML_BYTES = 8 * 1024 * 1024
    private const val MARGIN = 28f
    private const val PAD_X = 4f
    private const val PAD_Y = 3f
    private const val MIN_COL = 48f
    private const val HEADER_LINES = 6

    enum class Source { Table, Html }

    /** Fayl turi nomining kengaytmasidan; qöllab-quvvatlanmasa `null`. */
    fun sourceOf(label: String): Source? = when (label.substringAfterLast('.', "").lowercase()) {
        "csv", "tsv", "tab", "xlsx", "ods" -> Source.Table
        "html", "htm", "xhtml" -> Source.Html
        else -> null
    }

    override fun run(
        inputs: List<OpFile>,
        params: SheetToPdfParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Bitta fayl tanlang")
        val source = sourceOf(input.label)
            ?: throw OpFail.Unsupported("Bu fayl turi qöllab-quvvatlanmaydi. CSV, XLSX yoki HTML tanlang.")
        progress.step(0, 1)
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "", "pdf"))
        val note = when (source) {
            Source.Html -> html(input, dst, ctx, progress)
            Source.Table -> table(input, params, dst, ctx, progress)
        }
        progress.check()
        progress.step(1, 1)
        return OpOutput(listOf(dst), note)
    }

    // ================================================================ HTML

    private fun html(input: OpFile, dst: File, ctx: OpContext, progress: ProgressSink): String {
        if (input.file.length() > MAX_HTML_BYTES) throw OpFail.TooBig("HTML fayl juda katta (8 MB'dan oşmasin)")
        val text = try {
            TableReader.decodeText(input.file.readBytes())
        } catch (e: java.io.IOException) {
            throw OpFail.Broken(input.label)
        }
        val md = HtmlMarkdown.toMarkdown(text)
        if (md.isBlank()) throw OpFail.BadInput("HTML'da matn topilmadi")
        progress.check()
        ctx.tmpDir.mkdirs()
        val mdFile = File(ctx.tmpDir, "html-matn.md")
        mdFile.writeText(md, Charsets.UTF_8)
        try {
            MarkdownPdf.convert(mdFile, dst, ctx.font)
        } finally {
            mdFile.delete()
        }
        val cut = md.toByteArray(Charsets.UTF_8).size > TextPdf.MAX_BYTES
        return "Sodda körinişda: rasm va murakkab dizayn saqlanmaydi." + if (cut) " Faqat boşlanişi çiqdi." else ""
    }

    // ================================================================ jadval

    private fun table(input: OpFile, params: SheetToPdfParams, dst: File, ctx: OpContext, progress: ProgressSink): String {
        val kind = try {
            FileKind.detect(input.file, input.label)
        } catch (e: java.io.IOException) {
            throw OpFail.Broken(input.label)
        }
        when (kind) {
            FileKind.Csv, FileKind.Tsv, FileKind.Xlsx, FileKind.Ods -> Unit
            FileKind.Office, FileKind.Legacy -> throw OpFail.Unsupported("Bu fayl turi qöllab-quvvatlanmaydi")
            else -> throw OpFail.Broken(input.label)
        }
        val doc = try {
            TableReader.read(input.file, kind)
        } catch (e: Exception) {
            throw OpFail.Broken(input.label)
        }
        progress.check()
        val sheets = doc.sheets.filter { it.rows.any { r -> r.any { c -> c.isNotBlank() } } }
        if (sheets.isEmpty()) throw OpFail.BadInput("Jadval bö'ş")
        val total = sheets.sumOf { it.rows.size }
        if (sheets.any { it.truncated } || total >= MAX_ROWS) {
            throw OpFail.TooBig("Jadval juda katta: $MAX_ROWS qatordan oşmasin")
        }
        var pages = 0
        PDDocument().use { pdf ->
            val font = ctx.font().use { PDType0Font.load(pdf, it, true) }
            TableRenderer(pdf, font, params, sheets.size > 1, progress, total).also { r ->
                for (s in sheets) r.render(s)
            }
            pages = pdf.numberOfPages
            pdf.save(dst)
        }
        return "$total qator, $pages sahifa."
    }

    private class TableRenderer(
        private val pdf: PDDocument,
        private val font: PDFont,
        private val params: SheetToPdfParams,
        private val titles: Boolean,
        private val progress: ProgressSink,
        private val totalRows: Int,
    ) {
        private val size = params.fontSize.pt
        private val lead = size * 1.3f
        private val widths = HashMap<Int, Float>() // belgi → eni; -1 — şriftda yöq

        private fun cw(cp: Int): Float = widths.getOrPut(cp) {
            try {
                font.getStringWidth(String(Character.toChars(cp))) / 1000f * size
            } catch (e: Exception) {
                -1f
            }
        }

        private fun has(cp: Int) = cw(cp) >= 0f
        private fun wf(cp: Int) = max(cw(cp), 0f)

        private fun lineWidth(s: String): Float {
            var w = 0f
            var i = 0
            val c = TextPdf.clean(s) { cp -> has(cp) }
            while (i < c.length) {
                val cp = c.codePointAt(i)
                w += wf(cp)
                i += Character.charCount(cp)
            }
            return w
        }

        private fun linesOf(text: String, w: Float, limit: Int): List<String> {
            val all = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
                .flatMap { line -> TextPdf.wrap(TextPdf.clean(line) { cp -> has(cp) }, w) { cp -> wf(cp) } }
            if (all.size <= limit) return all
            return all.take(limit - 1) + (all[limit - 1].trimEnd() + "...")
        }

        private var cs: PDPageContentStream? = null
        private var y = 0f
        private var done = 0

        private fun closePage() {
            cs?.close()
            cs = null
        }

        private fun newPage(page: PDRectangle) {
            closePage()
            val p = PDPage(page)
            pdf.addPage(p)
            cs = PDPageContentStream(pdf, p)
            y = page.height - MARGIN
        }

        fun render(sheet: Sheet) {
            try {
                renderSheet(sheet)
            } finally {
                closePage()
            }
        }

        private fun renderSheet(sheet: Sheet) {
            val cols = max(sheet.cols, 1)
            val landscape = when (params.orientation) {
                SheetOrientation.Landscape -> true
                SheetOrientation.Portrait -> false
                SheetOrientation.Auto -> cols >= 6
            }
            val a4 = PDRectangle.A4
            val page = if (landscape) PDRectangle(a4.height, a4.width) else a4
            val avail = page.width - 2 * MARGIN

            val natural = FloatArray(cols) { 2 * PAD_X + size }
            for (row in sheet.rows.take(500)) {
                for (c in 0 until min(cols, row.size)) {
                    val w = row[c].replace("\r\n", "\n").replace('\r', '\n').split('\n').maxOf { lineWidth(it) } + 2 * PAD_X + 1f
                    if (w > natural[c]) natural[c] = w
                }
            }
            val nat = natural.toList()
            for (group in groupsOf(nat, avail)) {
                val w = MarkdownPdf.columns(group.map { nat[it] }, avail)
                renderGroup(sheet, group, w, page)
            }
        }

        /** Hamma ustun siğmasa (bittasi juda tor qolsa), ustunlar guruhlarga bö'linadi: har guruh alohida sahifalarda. */
        private fun groupsOf(natural: List<Float>, avail: Float): List<List<Int>> {
            val all = natural.indices.toList()
            val w = MarkdownPdf.columns(natural, avail)
            if (all.all { w[it] >= min(natural[it], MIN_COL) }) return listOf(all)
            val out = ArrayList<List<Int>>()
            var cur = ArrayList<Int>()
            var sum = 0f
            for (c in all) {
                val n = min(natural[c], avail * 0.5f)
                if (cur.isNotEmpty() && sum + n > avail) {
                    out.add(cur)
                    cur = ArrayList()
                    sum = 0f
                }
                cur.add(c)
                sum += n
            }
            if (cur.isNotEmpty()) out.add(cur)
            return out
        }

        private fun renderGroup(sheet: Sheet, group: List<Int>, w: List<Float>, page: PDRectangle) {
            val titleH = if (titles) size + 10f else 0f
            val bodyLimit = (((page.height - 2 * MARGIN - titleH - HEADER_LINES * lead - 2 * PAD_Y) / lead).toInt() - 1)
                .coerceAtLeast(1)

            fun cellsOf(r: Int, limit: Int): List<List<String>> =
                group.mapIndexed { i, c -> linesOf(sheet.cell(r, c), w[i] - 2 * PAD_X, limit) }

            fun heightOf(cells: List<List<String>>) = cells.maxOf { it.size } * lead + 2 * PAD_Y

            val header = cellsOf(0, HEADER_LINES)
            val headerH = heightOf(header)

            newPage(page)
            if (titles) {
                drawTitle(sheet.name)
                y -= titleH
            }
            for (r in sheet.rows.indices) {
                val cells = if (r == 0) header else cellsOf(r, bodyLimit)
                val h = if (r == 0) headerH else heightOf(cells)
                if (y - h < MARGIN) {
                    newPage(page)
                    if (params.repeatHeader && r > 0) {
                        drawRow(header, w, headerH, true)
                        y -= headerH
                    }
                }
                drawRow(cells, w, h, r == 0)
                y -= h
                done++
                if (done % 50 == 0) {
                    progress.check()
                    progress.step(done, totalRows)
                }
            }
            progress.check()
        }

        private fun drawTitle(name: String) {
            val s = TextPdf.clean(name) { cp -> has(cp) }
            if (s.isBlank()) return
            val out = cs ?: return
            out.beginText()
            out.setNonStrokingColor(30, 30, 30)
            out.setFont(font, size + 2f)
            out.newLineAtOffset(MARGIN, y - size - 2f)
            out.showText(s)
            out.endText()
        }

        private fun drawRow(cells: List<List<String>>, w: List<Float>, h: Float, shade: Boolean) {
            val out = cs ?: return
            var x = MARGIN
            for (i in cells.indices) {
                if (shade) {
                    out.setNonStrokingColor(235, 235, 240)
                    out.addRect(x, y - h, w[i], h)
                    out.fill()
                }
                if (params.grid) {
                    out.setStrokingColor(140, 140, 146)
                    out.setLineWidth(0.5f)
                    out.addRect(x, y - h, w[i], h)
                    out.stroke()
                }
                out.setNonStrokingColor(27, 27, 27)
                cells[i].forEachIndexed { k, line ->
                    if (line.isNotEmpty()) {
                        out.beginText()
                        out.setFont(font, size)
                        out.newLineAtOffset(x + PAD_X, y - PAD_Y - size - k * lead + (lead - size) / 2f)
                        out.showText(line)
                        out.endText()
                    }
                }
                x += w[i]
            }
        }
    }
}

/** HTML'ni soddalaştirilgan Markdown'ga aylantiradi: sarlavhalar, xatboşi, röyxat, jadval, pre; skript va uslub tashlanadi. */
internal object HtmlMarkdown {
    private val OPT = setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val DECL = Regex("<![^>]*>|<\\?.*?\\?>", RegexOption.DOT_MATCHES_ALL)
    private val HIDDEN = Regex("<(script|style|head|noscript|template|svg)\\b[^>]*>.*?</\\1\\s*>", OPT)
    private val HIDDEN_OPEN = Regex("<(script|style)\\b[^>]*>.*\\z", OPT)
    private val TAG = Regex("<(/?)([a-zA-Z][a-zA-Z0-9:-]*)((?:\"[^\"]*\"|'[^']*'|[^>\"'])*)>")
    private val ENTITY = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z][a-zA-Z0-9]{1,31});")
    private val SPACES = Regex("\\s+")
    private val MARKER_LINE = Regex("^ *(?:- |\\d+\\. )?$")
    private val DIGIT_START = Regex("^(\\d+)([.)])")
    private val BLOCKS = setOf(
        "p", "div", "section", "article", "header", "footer", "main", "nav", "aside", "form", "figure",
        "figcaption", "address", "dl", "dt", "dd", "fieldset", "details", "summary", "blockquote", "center",
    )
    private val NAMED = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "laquo" to "«", "raquo" to "»", "mdash" to "—", "ndash" to "–", "hellip" to "…", "copy" to "©",
        "reg" to "®", "trade" to "™", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "bull" to "•", "middot" to "·", "euro" to "€", "deg" to "°", "times" to "×", "minus" to "−",
        "sect" to "§", "para" to "¶", "larr" to "←", "rarr" to "→",
    )

    fun decode(s: String): String {
        if ('&' !in s) return s
        return ENTITY.replace(s) { m ->
            val g = m.groupValues[1]
            if (g[0] == '#') {
                val cp = if (g[1] == 'x' || g[1] == 'X') g.substring(2).toIntOrNull(16) else g.substring(1).toIntOrNull()
                if (cp != null && cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) String(Character.toChars(cp)) else m.value
            } else {
                NAMED[g] ?: m.value
            }
        }
    }

    private fun escape(t: String, lineStart: Boolean): String {
        val s = StringBuilder()
        for (i in t.indices) {
            val c = t[i]
            when {
                c in "\\`*[]<>~|" -> s.append('\\').append(c)
                c == '_' -> {
                    val inWord = i > 0 && i + 1 < t.length && t[i - 1].isLetterOrDigit() && t[i + 1].isLetterOrDigit()
                    if (!inWord) s.append('\\')
                    s.append(c)
                }
                (c == '#' || c == '+' || c == '-') && lineStart && i == 0 -> s.append('\\').append(c)
                else -> s.append(c)
            }
        }
        val r = s.toString()
        return if (lineStart) DIGIT_START.replaceFirst(r, "$1\\\\$2") else r
    }

    fun toMarkdown(source: String): String {
        var html = source.removePrefix("﻿")
        html = COMMENT.replace(html, "")
        html = HIDDEN.replace(html, "")
        html = HIDDEN_OPEN.replace(html, "")
        html = DECL.replace(html, "")

        val out = StringBuilder()
        var pre = false
        val lists = ArrayList<IntArray>() // [tartiblimi (1/0), hisoblagiç]
        var tableDepth = 0
        var rows = ArrayList<List<String>>()
        var row: ArrayList<String>? = null
        var cell: StringBuilder? = null

        fun sb(): StringBuilder = cell ?: out

        fun lineStart(b: StringBuilder): Boolean {
            val nl = b.lastIndexOf("\n")
            return MARKER_LINE.matches(b.substring(nl + 1))
        }

        fun ensureNewline() {
            val b = sb()
            if (b.isEmpty() || b.last() == '\n' || lineStart(b)) return
            b.append('\n')
        }

        fun breakBlock() {
            val c = cell
            if (c != null) {
                if (c.isNotEmpty() && !c.last().isWhitespace()) c.append(' ')
                return
            }
            if (out.isEmpty()) return
            if (lists.isNotEmpty()) {
                ensureNewline()
                return
            }
            while (!out.endsWith("\n\n")) out.append('\n')
        }

        fun addText(raw: String) {
            if (raw.isEmpty()) return
            val b = sb()
            val decoded = decode(raw)
            if (pre) {
                b.append(decoded.replace("\r\n", "\n").replace('\r', '\n'))
                return
            }
            val t0 = decoded.replace(' ', ' ').replace(SPACES, " ")
            if (t0.isBlank()) {
                if (b.isNotEmpty() && !b.last().isWhitespace()) b.append(' ')
                return
            }
            val t = if (b.isEmpty() || b.last().isWhitespace()) t0.trimStart() else t0
            b.append(escape(t, lineStart(b)))
        }

        fun finishCell() {
            val c = cell ?: return
            row?.add(c.toString().trim())
            cell = null
        }

        fun finishRow() {
            finishCell()
            val r = row
            if (r != null && r.isNotEmpty()) rows.add(r)
            row = null
        }

        fun emitTable() {
            finishRow()
            if (rows.isNotEmpty()) {
                val n = rows.maxOf { it.size }
                fun line(r: List<String>) =
                    "| " + (0 until n).joinToString(" | ") { r.getOrElse(it) { "" }.replace("\n", " ") } + " |"
                out.append(line(rows[0])).append('\n')
                out.append("| ").append((0 until n).joinToString(" | ") { "---" }).append(" |\n")
                for (i in 1 until rows.size) out.append(line(rows[i])).append('\n')
                out.append('\n')
            }
            rows = ArrayList()
        }

        var last = 0
        for (m in TAG.findAll(html)) {
            addText(html.substring(last, m.range.first))
            last = m.range.last + 1
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()

            if (pre && name != "pre") {
                if (name == "br") out.append('\n')
                continue
            }
            when {
                name == "br" -> if (cell != null) sb().append(' ') else out.append("  \n")
                name in BLOCKS -> breakBlock()
                name.length == 2 && name[0] == 'h' && name[1] in '1'..'6' -> {
                    breakBlock()
                    if (!closing && cell == null) out.append("#".repeat(min(name[1] - '0', 3))).append(' ')
                }
                name == "ul" || name == "ol" -> {
                    if (!closing) {
                        if (lists.isEmpty()) breakBlock() else ensureNewline()
                        lists.add(intArrayOf(if (name == "ol") 1 else 0, 0))
                    } else {
                        if (lists.isNotEmpty()) lists.removeAt(lists.size - 1)
                        if (lists.isEmpty()) breakBlock() else ensureNewline()
                    }
                }
                name == "li" -> {
                    if (!closing) {
                        if (cell != null) {
                            sb().append(" • ")
                        } else {
                            if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
                            val top = lists.lastOrNull()
                            val marker = if (top != null && top[0] == 1) "${++top[1]}. " else "- "
                            out.append("  ".repeat(max(lists.size - 1, 0))).append(marker)
                        }
                    } else if (cell == null) {
                        ensureNewline()
                    }
                }
                name == "pre" && cell == null -> {
                    if (!closing) {
                        breakBlock()
                        out.append("```\n")
                        pre = true
                    } else {
                        pre = false
                        if (!out.endsWith("\n")) out.append('\n')
                        out.append("```")
                        breakBlock()
                    }
                }
                name == "hr" -> {
                    breakBlock()
                    if (cell == null) {
                        out.append("***")
                        breakBlock()
                    }
                }
                name == "table" -> {
                    if (!closing) {
                        if (tableDepth == 0) {
                            breakBlock()
                            rows = ArrayList()
                        }
                        tableDepth++
                    } else if (tableDepth > 0) {
                        tableDepth--
                        if (tableDepth == 0) emitTable()
                    }
                }
                name == "tr" && tableDepth == 1 -> if (closing) finishRow() else {
                    finishRow()
                    row = ArrayList()
                }
                (name == "td" || name == "th") && tableDepth == 1 -> if (closing) finishCell() else {
                    finishCell()
                    if (row == null) row = ArrayList()
                    cell = StringBuilder()
                }
                (name == "td" || name == "th" || name == "tr") && tableDepth > 1 -> breakBlock()
                else -> Unit
            }
        }
        addText(html.substring(last))
        if (pre) {
            pre = false
            if (!out.endsWith("\n")) out.append('\n')
            out.append("```\n")
        }
        if (tableDepth > 0) emitTable()
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
