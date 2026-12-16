package uz.pdfkorgich.ilova.engine

/** Bir xil bezakli matn bö'lagi. */
data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val strike: Boolean = false,
    val link: String? = null,
)

sealed class Block {
    data class Heading(val level: Int, val spans: List<Span>) : Block()
    data class Paragraph(val spans: List<Span>) : Block()

    /** Röyxat bandi: [marker] "•" yoki "3."; [task] — katakça (null: oddiy band). */
    data class Item(val depth: Int, val marker: String, val task: Boolean?, val spans: List<Span>) : Block()
    data class Quote(val blocks: List<Block>) : Block()
    data class Code(val lines: List<String>) : Block()

    /** [rows] ning birinçisi sarlavha; [align]: -1 çapda, 0 ö'rtada, 1 ö'ngda. */
    data class Table(val rows: List<List<List<Span>>>, val align: List<Int>) : Block()
    object Rule : Block()
}

/** Markdown'ning kundalik qismi: sarlavha, röyxat, jadval, iqtibos, kod, bezak va havolalar. */
object Markdown {
    private val FENCE = Regex("^(\\s*)(`{3,}|~{3,})(.*)$")
    private val HEADING = Regex("^ {0,3}(#{1,6})(?:\\s+(.*))?$")
    private val RULE = Regex("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$")
    private val QUOTE = Regex("^ {0,3}> ?(.*)$")
    private val ITEM = Regex("^( *)([-*+]|\\d{1,9}[.)])(?: +(.*))?$")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-+:?\\s*(?:\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
    private val SETEXT = Regex("^ {0,3}(=+|-{2,})\\s*$")
    private val TASK = Regex("^\\[([ xX])\\](?:\\s+(.*))?$")
    private const val MAX_DEPTH = 6

    /** Juft belgi shundan uzoqda yopilsa, oddiy matn deb olinadi (buzuq faylda ham tez işlaydi). */
    private const val WINDOW = 2000

    fun parse(text: String): List<Block> {
        val lines = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n').split('\n')
            .map { it.replace("\t", "    ") }
        return blocks(lines, 0)
    }

    private fun blocks(lines: List<String>, depth: Int): List<Block> {
        val out = ArrayList<Block>()
        val indents = ArrayList<Int>() // oçiq röyxat darajalari
        var i = 0

        // Fayl boşidagi "---" orasidagi sozlamalar kod bö'lib körsatiladi
        if (depth == 0 && lines.firstOrNull()?.trimEnd() == "---") {
            val end = (1 until lines.size).firstOrNull { lines[it].trimEnd() == "---" }
            if (end != null) {
                out.add(Block.Code(lines.subList(1, end)))
                i = end + 1
            }
        }

        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) {
                i++
                continue
            }
            val indent = line.indexOfFirst { it != ' ' }

            val fence = FENCE.matchEntire(line)
            if (fence != null && (indent < 4 || indents.isNotEmpty())) {
                val mark = fence.groupValues[2]
                val body = ArrayList<String>()
                i++
                while (i < lines.size) {
                    val t = lines[i].trim()
                    if (t.startsWith(mark) && t.all { it == mark[0] }) break
                    body.add(lines[i].drop(minOf(indent, lines[i].takeWhile { it == ' ' }.length)))
                    i++
                }
                i++
                out.add(Block.Code(body))
                continue
            }

            if (line.trimStart().startsWith("<!--")) {
                var end = i
                while (end < lines.size && !lines[end].contains("-->")) end++
                val rest = lines.getOrNull(end)?.substringAfter("-->")?.trim().orEmpty()
                if (rest.isNotEmpty()) out.add(Block.Paragraph(inline(rest)))
                i = end + 1
                continue
            }

            val heading = HEADING.matchEntire(line)
            if (heading != null) {
                indents.clear()
                val title = heading.groupValues[2].trim().replace(Regex("(^|\\s+)#+$"), "")
                out.add(Block.Heading(heading.groupValues[1].length, inline(title)))
                i++
                continue
            }

            if (RULE.matches(line)) {
                indents.clear()
                out.add(Block.Rule)
                i++
                continue
            }

            if (tableStarts(lines, i)) {
                indents.clear()
                val align = cells(lines[i + 1]).map {
                    val left = it.startsWith(":")
                    val right = it.endsWith(":")
                    if (left && right) 0 else if (right) 1 else -1
                }
                val rows = ArrayList<List<String>>()
                rows.add(cells(line))
                i += 2
                while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) rows.add(cells(lines[i++]))
                val cols = rows[0].size
                out.add(
                    Block.Table(
                        rows.map { r -> List(cols) { inline(r.getOrElse(it) { "" }) } },
                        List(cols) { align.getOrElse(it) { -1 } },
                    ),
                )
                continue
            }

            if (depth < MAX_DEPTH && QUOTE.matches(line)) {
                indents.clear()
                val inner = ArrayList<String>()
                while (i < lines.size) {
                    val q = QUOTE.matchEntire(lines[i]) ?: break
                    inner.add(q.groupValues[1])
                    i++
                }
                out.add(Block.Quote(blocks(inner, depth + 1)))
                continue
            }

            val item = ITEM.matchEntire(line)
            if (item != null) {
                val at = item.groupValues[1].length
                while (indents.isNotEmpty() && at < indents.last()) indents.removeAt(indents.size - 1)
                if (indents.isEmpty() || at > indents.last()) indents.add(at)
                var content = item.groupValues[3]
                val task = TASK.matchEntire(content)
                if (task != null) content = task.groupValues[2]
                val parts = arrayListOf(content)
                i++
                while (i < lines.size && lines[i].isNotBlank() && !startsBlock(lines, i) && ITEM.matchEntire(lines[i]) == null) {
                    parts.add(lines[i++])
                }
                val marker = item.groupValues[2].let { if (it[0].isDigit()) it else "•" }
                out.add(Block.Item(indents.size - 1, marker, task?.let { it.groupValues[1] != " " }, inline(join(parts))))
                continue
            }

            if (indent >= 2 && indents.isNotEmpty()) { // banddan keyingi xatboşi
                val parts = ArrayList<String>()
                while (i < lines.size && lines[i].isNotBlank() && !startsBlock(lines, i) && ITEM.matchEntire(lines[i]) == null) {
                    parts.add(lines[i++])
                }
                if (parts.isEmpty()) parts.add(lines[i++])
                out.add(Block.Item(indents.size - 1, "", null, inline(join(parts))))
                continue
            }
            indents.clear()

            if (indent >= 4) {
                val body = ArrayList<String>()
                while (i < lines.size && (lines[i].isBlank() || lines[i].startsWith("    "))) body.add(lines[i++].drop(4))
                while (body.isNotEmpty() && body.last().isBlank()) body.removeAt(body.size - 1)
                out.add(Block.Code(body))
                continue
            }

            val parts = arrayListOf(line)
            var level = 0
            i++
            while (i < lines.size && lines[i].isNotBlank()) {
                val under = SETEXT.matchEntire(lines[i])
                if (under != null) {
                    level = if (under.groupValues[1][0] == '=') 1 else 2
                    i++
                    break
                }
                if (startsBlock(lines, i) || interrupts(lines[i])) break
                parts.add(lines[i++])
            }
            val spans = inline(join(parts))
            out.add(if (level > 0) Block.Heading(level, spans) else Block.Paragraph(spans))
        }
        return out
    }

    private fun tableStarts(lines: List<String>, i: Int): Boolean {
        val next = lines.getOrNull(i + 1) ?: return false
        return lines[i].contains('|') && next.contains('|') && TABLE_SEP.matches(next) &&
            cells(lines[i]).size == cells(next).size
    }

    private fun startsBlock(lines: List<String>, i: Int): Boolean {
        val l = lines[i]
        return FENCE.matches(l) || HEADING.matches(l) || RULE.matches(l) || QUOTE.matches(l) || tableStarts(lines, i)
    }

    /** Xatboşini bö'ladigan röyxat: raqamlisi faqat 1 dan boşlansa ("1984. yil" bö'lmasin). */
    private fun interrupts(line: String): Boolean {
        val m = ITEM.matchEntire(line) ?: return false
        val marker = m.groupValues[2]
        return m.groupValues[3].isNotEmpty() && (!marker[0].isDigit() || marker.dropLast(1) == "1")
    }

    /** Qatorlar probel bilan ulanadi; oxirida ikki probel yoki "\" bö'lsa yangi qator. */
    private fun join(parts: List<String>): String {
        val sb = StringBuilder()
        parts.forEachIndexed { n, raw ->
            val hard = n < parts.size - 1 && (raw.endsWith("  ") || raw.endsWith("\\"))
            sb.append(raw.trim().let { if (hard) it.removeSuffix("\\") else it })
            if (n < parts.size - 1) sb.append(if (hard) '\n' else ' ')
        }
        return sb.toString()
    }

    private fun cells(line: String): List<String> {
        var s = line.trim().removePrefix("|")
        if (s.endsWith("|") && !s.endsWith("\\|")) s = s.dropLast(1)
        val out = ArrayList<String>()
        val cell = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && s.getOrNull(i + 1) == '|') {
                cell.append('|')
                i += 2
                continue
            }
            if (s[i] == '|') {
                out.add(cell.toString().trim())
                cell.setLength(0)
            } else {
                cell.append(s[i])
            }
            i++
        }
        out.add(cell.toString().trim())
        return out
    }

    fun inline(s: String): List<Span> {
        val out = ArrayList<Span>()
        scan(s, Span(""), out, 0)
        return out
    }

    private fun scan(s: String, style: Span, out: MutableList<Span>, depth: Int) {
        val plain = StringBuilder()
        fun flush() {
            if (plain.isNotEmpty()) out.add(style.copy(text = plain.toString()))
            plain.setLength(0)
        }
        fun nested(inner: String, next: Span) {
            flush()
            if (depth < MAX_DEPTH) scan(inner, next, out, depth + 1) else out.add(next.copy(text = inner))
        }

        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length && s[i + 1] in "\\`*_{}[]()#+-.!|<>~") {
                plain.append(s[i + 1])
                i += 2
                continue
            }
            if (c == '`') {
                val n = run(s, i, '`')
                val end = closingTicks(s, i + n, n)
                if (end >= 0) {
                    flush()
                    var code = s.substring(i + n, end).replace('\n', ' ')
                    if (code.length > 2 && code.startsWith(' ') && code.endsWith(' ')) code = code.substring(1, code.length - 1)
                    out.add(style.copy(text = code, code = true))
                    i = end + n
                } else {
                    plain.append(s, i, i + n)
                    i += n
                }
                continue
            }
            if (c == '!' && s.getOrNull(i + 1) == '[') {
                val link = link(s, i + 1)
                if (link != null) {
                    flush()
                    out.add(style.copy(text = if (link.label.isBlank()) "[rasm]" else "[rasm: ${link.label}]", italic = true))
                    i = link.end
                    continue
                }
            }
            if (c == '[') {
                val link = link(s, i)
                if (link != null) {
                    nested(link.label, style.copy(link = web(link.url) ?: style.link))
                    i = link.end
                    continue
                }
            }
            if (c == '<') {
                val end = find(s, ">", i + 1)
                if (end > 0) {
                    val tag = s.substring(i + 1, end)
                    val url = web(tag)
                    when {
                        url != null && ' ' !in tag -> {
                            flush()
                            out.add(style.copy(text = tag, link = url))
                        }
                        tag.equals("br", true) || tag.equals("br/", true) || tag.equals("br /", true) -> plain.append('\n')
                        tag.startsWith("!--") -> Unit
                        else -> plain.append(s, i, end + 1)
                    }
                    i = end + 1
                    continue
                }
            }
            if (c == 'h' && style.link == null && (s.startsWith("https://", i) || s.startsWith("http://", i))) {
                var end = i
                while (end < s.length && !s[end].isWhitespace() && s[end] != '<') end++
                while (end > i && s[end - 1] in ".,;:!?)»\"'") end--
                val url = s.substring(i, end)
                flush()
                out.add(style.copy(text = url, link = url))
                i = end
                continue
            }
            if (c == '*' || c == '_' || c == '~') {
                val n = minOf(run(s, i, c), if (c == '~') 2 else 3)
                if (c != '~' || n == 2) {
                    val end = closing(s, i, c, n)
                    if (end >= 0) {
                        val next = when {
                            c == '~' -> style.copy(strike = true)
                            n == 3 -> style.copy(bold = true, italic = true)
                            n == 2 -> style.copy(bold = true)
                            else -> style.copy(italic = true)
                        }
                        nested(s.substring(i + n, end), next)
                        i = end + n
                        continue
                    }
                }
                val all = run(s, i, c)
                repeat(all) { plain.append(c) }
                i += all
                continue
            }
            plain.append(c)
            i++
        }
        flush()
    }

    private fun run(s: String, at: Int, c: Char): Int {
        var n = 0
        while (at + n < s.length && s[at + n] == c) n++
        return n
    }

    private fun find(s: String, what: String, from: Int): Int {
        val last = minOf(s.length - what.length, from + WINDOW)
        for (j in from..last) if (s.startsWith(what, j)) return j
        return -1
    }

    private fun closingTicks(s: String, from: Int, n: Int): Int {
        var j = from
        while (j < s.length && j - from <= WINDOW) {
            if (s[j] == '`') {
                val m = run(s, j, '`')
                if (m == n) return j
                j += m
            } else {
                j++
            }
        }
        return -1
    }

    /** [n] ta [c] bilan oçilgan bezakning yopilişi; "_" so'z içida (snake_case) hisoblanmaydi. */
    private fun closing(s: String, open: Int, c: Char, n: Int): Int {
        val first = s.getOrNull(open + n) ?: return -1
        if (first.isWhitespace()) return -1
        if (c == '_' && open > 0 && s[open - 1].isLetterOrDigit()) return -1
        var j = open + n
        while (j < s.length && j - open <= WINDOW) {
            if (s[j] == '\\') {
                j += 2
                continue
            }
            if (s[j] != c) {
                j++
                continue
            }
            val m = run(s, j, c)
            val fits = if (n == 1) m == 1 || m == 3 else m >= n
            val at = j + m - n // "**a *b***": tashqi belgi qatorning oxirgi belgilaridan olinadi
            val after = s.getOrNull(j + m)
            if (fits && at > open + n && !s[j - 1].isWhitespace() && !(c == '_' && after?.isLetterOrDigit() == true)) return at
            j += m
        }
        return -1
    }

    private class Link(val label: String, val url: String, val end: Int)

    /** "[matn](manzil)" — [at] "[" turgan joy. */
    private fun link(s: String, at: Int): Link? {
        var depth = 0
        var j = at
        while (j < s.length && j - at <= WINDOW) {
            when (s[j]) {
                '\\' -> j++
                '[' -> depth++
                ']' -> if (--depth == 0) break
            }
            j++
        }
        if (depth != 0 || s.getOrNull(j + 1) != '(') return null
        var round = 0
        var k = j + 1
        while (k < s.length && k - j <= WINDOW) {
            if (s[k] == '(') round++
            if (s[k] == ')' && --round == 0) break
            k++
        }
        if (round != 0 || k >= s.length) return null
        val url = s.substring(j + 2, k).trim().substringBefore(' ').removePrefix("<").removeSuffix(">")
        return Link(s.substring(at + 1, j), url, k + 1)
    }

    /** Faqat taşqi manzillar bosiladigan bö'ladi. */
    private fun web(url: String): String? =
        url.takeIf { u -> listOf("http://", "https://", "mailto:", "tel:").any { u.startsWith(it, ignoreCase = true) } }
}
