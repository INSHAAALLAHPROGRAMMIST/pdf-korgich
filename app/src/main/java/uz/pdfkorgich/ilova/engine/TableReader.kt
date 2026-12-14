package uz.pdfkorgich.ilova.engine

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory

/** Bitta varaq: qatorlar va kataklar (oxiridagi boş kataklar saqlanmaydi). [cols] — eng uzun qator. */
data class Sheet(val name: String, val rows: List<List<String>>, val cols: Int, val truncated: Boolean) {
    fun cell(r: Int, c: Int): String = rows.getOrNull(r)?.getOrNull(c).orEmpty()
}

data class TableDoc(val sheets: List<Sheet>) {
    /** [query] (apostrof turlari va katta-kiçik harf farqsiz) uçraydigan kataklar, varaq/qator/ustun tartibida. */
    fun find(query: String, limit: Int = 1000): List<CellRef> {
        val q = normalizeApostrophes(query)
        val out = ArrayList<CellRef>()
        if (q.isEmpty()) return out
        for ((s, sheet) in sheets.withIndex()) {
            for ((r, row) in sheet.rows.withIndex()) {
                for ((c, text) in row.withIndex()) {
                    if (normalizeApostrophes(text).contains(q, ignoreCase = true)) {
                        out.add(CellRef(s, r, c))
                        if (out.size >= limit) return out
                    }
                }
            }
        }
        return out
    }
}

data class CellRef(val sheet: Int, val row: Int, val col: Int) {
    /** «B3» ko'rinişida. */
    val label: String get() {
        var n = col + 1
        var letters = ""
        while (n > 0) {
            letters = ('A' + (n - 1) % 26) + letters
            n = (n - 1) / 26
        }
        return "$letters${row + 1}"
    }
}

/** CSV/TSV, XLSX va ODS'ni faqat öqiş uçun. Bezak, diagramma va rasm öqilmaydi; formulaning saqlangan natijasi olinadi. */
object TableReader {
    const val MAX_ROWS = 20_000
    const val MAX_COLS = 256
    private const val MAX_CELLS = 300_000
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
    private const val MAX_CSV_BYTES = 8 * 1024 * 1024

    fun read(file: File, kind: FileKind): TableDoc = when (kind) {
        FileKind.Csv -> readCsv(file, null)
        FileKind.Tsv -> readCsv(file, '\t')
        FileKind.Xlsx -> ZipFile(file).use { readXlsx(it) }
        FileKind.Ods -> ZipFile(file).use { readOds(it) }
        else -> error("Jadval emas")
    }

    // ================================================================ matn kodlaşi

    /** BOM bölsa şunga qarab; bölmasa UTF-8, u xato bersa Windows-1251 (eski kirill fayllar). */
    fun decodeText(bytes: ByteArray): String {
        fun bom(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
        if (bom(0xEF, 0xBB, 0xBF)) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        if (bom(0xFF, 0xFE)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (bom(0xFE, 0xFF)) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1251"))
        }
    }

    /** Faylning boşidan eng ko'pi [limit] bayt; kesilsa, oxirgi butun qatorgaça (harf yarmidan uzilmasin). */
    fun readHead(file: File, limit: Int): Pair<ByteArray, Boolean> {
        val size = file.length()
        if (size <= limit) return file.readBytes() to false
        val buf = ByteArray(limit)
        var read = 0
        file.inputStream().use { input ->
            while (read < limit) {
                val r = input.read(buf, read, limit - read)
                if (r < 0) break
                read += r
            }
        }
        var end = read
        while (end > 0 && buf[end - 1] != '\n'.code.toByte()) end--
        return buf.copyOf(if (end > 0) end else read) to true
    }

    // ================================================================ CSV

    private fun readCsv(file: File, delimiter: Char?): TableDoc {
        val (bytes, cut) = readHead(file, MAX_CSV_BYTES)
        val text = decodeText(bytes)
        val d = delimiter ?: sniffDelimiter(text)
        val b = Builder()
        parseCsv(text, d, b)
        return TableDoc(listOf(b.build("CSV", cut)))
    }

    /** Birinçi qatorlarda eng barqaror uçraydigan ajratgiç (qoştirnoq içidagilar hisoblanmaydi). */
    fun sniffDelimiter(text: String): Char {
        val candidates = charArrayOf(';', ',', '\t', '|')
        val lines = ArrayList<IntArray>()
        var counts = IntArray(candidates.size)
        var quoted = false
        var length = 0
        for (ch in text) {
            if (ch == '"') quoted = !quoted
            if (!quoted && ch == '\n') {
                if (length > 0) lines.add(counts)
                counts = IntArray(candidates.size)
                length = 0
                if (lines.size >= 10) break
                continue
            }
            if (ch != '\r') length++
            if (!quoted) {
                val i = candidates.indexOf(ch)
                if (i >= 0) counts[i]++
            }
        }
        if (length > 0 && lines.size < 10) lines.add(counts)
        var best = ','
        var bestMin = 0
        var bestSum = 0
        for ((i, c) in candidates.withIndex()) {
            val min = lines.minOfOrNull { it[i] } ?: 0
            val sum = lines.sumOf { it[i] }
            if (min > bestMin || (min == bestMin && sum > bestSum)) {
                best = c
                bestMin = min
                bestSum = sum
            }
        }
        return best
    }

    private fun parseCsv(text: String, delimiter: Char, out: Builder) {
        val field = StringBuilder()
        var row = ArrayList<String>()
        var quoted = false
        var i = 0
        fun endField() {
            row.add(field.toString())
            field.setLength(0)
        }
        while (i < text.length && !out.full) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    field.append(c)
                }
            } else if (c == '"' && field.isEmpty()) {
                quoted = true
            } else if (c == delimiter) {
                endField()
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                endField()
                out.add(row)
                row = ArrayList()
            } else {
                field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            endField()
            out.add(row)
        }
    }

    // ================================================================ XLSX

    private class XlsxSheet(val name: String, val rid: String)

    private fun readXlsx(zip: ZipFile): TableDoc {
        val sheets = ArrayList<XlsxSheet>()
        val hidden = HashSet<String>()
        var date1904 = false
        parse(zip, "xl/workbook.xml", object : Handler() {
            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                when (localName) {
                    "workbookPr" -> date1904 = a.plain("date1904").let { it == "1" || it == "true" }
                    "sheet" -> {
                        var rid = ""
                        for (i in 0 until a.length) {
                            if (a.getLocalName(i) == "id" && a.getURI(i).endsWith("relationships")) rid = a.getValue(i)
                        }
                        sheets.add(XlsxSheet(a.plain("name").orEmpty(), rid))
                        if (a.plain("state")?.contains("idden") == true) hidden.add(rid)
                    }
                }
            }
        })
        val targets = HashMap<String, String>()
        parse(zip, "xl/_rels/workbook.xml.rels", object : Handler() {
            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                if (localName == "Relationship") {
                    val t = a.plain("Target") ?: return
                    targets[a.plain("Id").orEmpty()] = if (t.startsWith("/")) t.removePrefix("/") else "xl/$t"
                }
            }
        })
        val shared = readSharedStrings(zip)
        val formats = readFormats(zip)

        val visible = sheets.filter { it.rid !in hidden }.ifEmpty { sheets }
        var cellsLeft = MAX_CELLS
        val result = ArrayList<Sheet>()
        for (s in visible) {
            val path = targets[s.rid] ?: continue
            if (zip.getEntry(path) == null) continue // diagramma varaği va h.k.
            val b = Builder(cellsLeft)
            readXlsxSheet(zip, path, shared, formats, date1904, b)
            val sheet = b.build(s.name, false)
            cellsLeft = (cellsLeft - b.cells).coerceAtLeast(0)
            result.add(sheet)
        }
        if (result.isEmpty()) error("Varaq topilmadi")
        return TableDoc(result)
    }

    private fun readSharedStrings(zip: ZipFile): List<String> {
        val out = ArrayList<String>()
        if (zip.getEntry("xl/sharedStrings.xml") == null) return out
        parse(zip, "xl/sharedStrings.xml", object : Handler() {
            val text = StringBuilder()
            var inText = false
            var phonetic = 0
            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                when (localName) {
                    "si" -> text.setLength(0)
                    "rPh" -> phonetic++
                    "t" -> inText = phonetic == 0
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText) text.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (localName) {
                    "t" -> inText = false
                    "rPh" -> phonetic--
                    "si" -> out.add(text.toString())
                }
            }
        })
        return out
    }

    /** Katak uslubi (s="N") → raqam formati matni. */
    private fun readFormats(zip: ZipFile): List<String> {
        val custom = HashMap<Int, String>()
        val xfs = ArrayList<Int>()
        if (zip.getEntry("xl/styles.xml") == null) return emptyList()
        parse(zip, "xl/styles.xml", object : Handler() {
            var inCellXfs = false
            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                when (localName) {
                    "numFmt" -> a.plain("numFmtId")?.toIntOrNull()?.let { custom[it] = a.plain("formatCode").orEmpty() }
                    "cellXfs" -> inCellXfs = true
                    "xf" -> if (inCellXfs) xfs.add(a.plain("numFmtId")?.toIntOrNull() ?: 0)
                }
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                if (localName == "cellXfs") inCellXfs = false
            }
        })
        return xfs.map { custom[it] ?: builtinFormat(it) }
    }

    private fun builtinFormat(id: Int): String = when (id) {
        1 -> "0"
        2, 4 -> "0.00"
        9 -> "0%"
        10 -> "0.00%"
        in 14..17, in 27..31, 36, in 50..54, 57, 58 -> "dd.mm.yyyy"
        in 18..21, in 32..35, in 45..47, 55, 56 -> "hh:mm"
        22 -> "dd.mm.yyyy hh:mm"
        else -> "General"
    }

    private fun readXlsxSheet(
        zip: ZipFile,
        path: String,
        shared: List<String>,
        formats: List<String>,
        date1904: Boolean,
        out: Builder,
    ) {
        parse(zip, path, object : Handler() {
            val value = StringBuilder()
            var row = ArrayList<String>()
            var type = ""
            var style = 0
            var col = 0
            var capture = false
            var rowNumber = 0

            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                when (localName) {
                    "row" -> {
                        val n = a.plain("r")?.toIntOrNull() ?: (rowNumber + 1)
                        // tuşirib qoldirilgan boş qatorlar
                        while (rowNumber + 1 < n && !out.full) {
                            out.add(emptyList())
                            rowNumber++
                        }
                        rowNumber = n
                        row = ArrayList()
                        if (out.full) {
                            out.truncated = true
                            throw Stop()
                        }
                    }
                    "c" -> {
                        type = a.plain("t").orEmpty()
                        style = a.plain("s")?.toIntOrNull() ?: 0
                        col = a.plain("r")?.let { columnIndex(it) } ?: row.size
                        value.setLength(0)
                    }
                    "v", "t" -> capture = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (capture) value.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                when (localName) {
                    "v", "t" -> capture = false
                    "c" -> {
                        if (value.isEmpty()) return
                        if (col >= MAX_COLS) {
                            out.truncated = true
                            return
                        }
                        val raw = value.toString()
                        val text = when (type) {
                            "s" -> shared.getOrNull(raw.trim().toIntOrNull() ?: -1).orEmpty()
                            "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                            "str", "inlineStr", "e", "d" -> raw
                            else -> formatNumber(raw, formats.getOrElse(style) { "General" }, date1904)
                        }
                        while (row.size < col) row.add("")
                        if (row.size == col) row.add(text) else row[col] = text
                    }
                    "row" -> out.add(row)
                }
            }
        })
    }

    /** "BC12" → 54 (0 dan). */
    fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch !in 'A'..'Z') break
            n = (n * 26 + (ch - 'A' + 1)).coerceAtMost(1_000_000)
        }
        return (n - 1).coerceAtLeast(0)
    }

    fun formatNumber(raw: String, format: String, date1904: Boolean): String {
        val v = raw.trim().toBigDecimalOrNull() ?: return raw
        // qoştirnoqdagi matn, [rang] va \x belgilarisiz birinçi bo'lim
        val code = format.replace(Regex("\"[^\"]*\"|\\[[^\\]]*]|\\\\."), "").substringBefore(';')
        if (!code.equals("General", ignoreCase = true) && code.any { it.lowercaseChar() in "ydhms" }) {
            formatDate(v.toDouble(), code, date1904)?.let { return it }
        }
        val percent = '%' in code
        val x = if (percent) v.multiply(BigDecimal(100)) else v
        val decimals = Regex("\\.(0+)").find(code)?.groupValues?.get(1)?.length
        val text = if (decimals != null && x.abs() < BigDecimal("1E15")) {
            x.setScale(decimals, RoundingMode.HALF_UP).toPlainString()
        } else {
            plain(x)
        }
        return if (percent) "$text%" else text
    }

    private fun plain(v: BigDecimal): String {
        if (v.signum() == 0) return "0"
        val r = v.round(MathContext(15)).stripTrailingZeros()
        return if (r.scale() > 40 || r.scale() < -40) r.toString() else r.toPlainString()
    }

    private fun formatDate(serial: Double, code: String, date1904: Boolean): String? {
        if (serial < 0 || serial > 2_958_465) return null
        var days = serial.toLong()
        var seconds = Math.round((serial - days) * 86_400)
        if (seconds >= 86_400) {
            seconds = 0
            days++
        }
        val time = "%02d:%02d".format(seconds / 3600, seconds / 60 % 60) +
            if (seconds % 60 != 0L) ":%02d".format(seconds % 60) else ""
        val hasDate = code.any { it.lowercaseChar() in "yd" }
        if (!hasDate && code.any { it.lowercaseChar() in "hs" }) return time
        val base = if (date1904) LocalDate.of(1904, 1, 1) else LocalDate.of(1899, 12, 30)
        val d = base.plusDays(days)
        val date = "%02d.%02d.%04d".format(d.dayOfMonth, d.monthValue, d.year)
        return if (seconds == 0L) date else "$date $time"
    }

    // ================================================================ ODS

    private fun readOds(zip: ZipFile): TableDoc {
        val result = ArrayList<Sheet>()
        var cellsLeft = MAX_CELLS
        parse(zip, "content.xml", object : Handler() {
            var out: Builder? = null
            var sheetName = ""
            var row = ArrayList<String>()
            var emptyCells = 0
            var emptyRows = 0
            var rowRepeat = 1
            var cellRepeat = 1
            val cell = StringBuilder()
            var inCell = false
            var paragraph = 0
            var paragraphs = 0
            var annotation = 0

            override fun startElement(uri: String, localName: String, qName: String, a: Attributes) {
                if (localName == "annotation") annotation++
                if (annotation > 0) return
                when {
                    localName == "table" && uri.endsWith(":table:1.0") -> {
                        sheetName = a.local("name").orEmpty()
                        out = Builder(cellsLeft)
                        emptyRows = 0
                    }
                    localName == "table-row" -> {
                        rowRepeat = a.local("number-rows-repeated")?.toIntOrNull() ?: 1
                        row = ArrayList()
                        emptyCells = 0
                    }
                    localName == "table-cell" || localName == "covered-table-cell" -> {
                        cellRepeat = a.local("number-columns-repeated")?.toIntOrNull() ?: 1
                        cell.setLength(0)
                        paragraphs = 0
                        inCell = true
                    }
                    !inCell -> Unit
                    localName == "p" -> {
                        if (paragraphs++ > 0) cell.append('\n')
                        paragraph++
                    }
                    localName == "s" -> repeat((a.local("c")?.toIntOrNull() ?: 1).coerceIn(0, 1000)) { cell.append(' ') }
                    localName == "tab" -> cell.append('\t')
                    localName == "line-break" -> cell.append('\n')
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (paragraph > 0 && annotation == 0) cell.append(ch, start, length)
            }

            override fun endElement(uri: String, localName: String, qName: String) {
                if (localName == "annotation") {
                    annotation--
                    return
                }
                if (annotation > 0) return
                when {
                    localName == "p" && inCell -> paragraph--
                    localName == "table-cell" || localName == "covered-table-cell" -> {
                        inCell = false
                        if (cell.isEmpty()) {
                            // boş kataklar faqat ulardan keyin töla katak kelsa yoziladi (millionlab takror bölişi mumkin)
                            emptyCells = (emptyCells + cellRepeat).coerceAtMost(MAX_COLS + 1)
                        } else {
                            repeat(emptyCells) { if (row.size < MAX_COLS) row.add("") }
                            emptyCells = 0
                            val text = cell.toString()
                            repeat(cellRepeat.coerceAtMost(MAX_COLS + 1)) {
                                if (row.size < MAX_COLS) row.add(text) else out?.truncated = true
                            }
                        }
                    }
                    localName == "table-row" -> {
                        val b = out ?: return
                        if (row.isEmpty()) {
                            emptyRows = (emptyRows + rowRepeat).coerceAtMost(MAX_ROWS + 1)
                        } else {
                            repeat(emptyRows) { b.add(emptyList()) }
                            emptyRows = 0
                            var i = 0
                            while (i < rowRepeat && !b.full) {
                                b.add(row)
                                i++
                            }
                            if (i < rowRepeat) b.truncated = true
                        }
                    }
                    localName == "table" && uri.endsWith(":table:1.0") -> {
                        val b = out ?: return
                        result.add(b.build(sheetName, false))
                        cellsLeft = (cellsLeft - b.cells).coerceAtLeast(0)
                        out = null
                    }
                }
            }
        })
        if (result.isEmpty()) error("Varaq topilmadi")
        return TableDoc(result)
    }

    // ================================================================ yordamçi

    private class Builder(private val maxCells: Int = MAX_CELLS) {
        private val rows = ArrayList<List<String>>()
        var cells = 0
            private set
        var truncated = false
        val full: Boolean get() = rows.size >= MAX_ROWS || cells >= maxCells

        fun add(row: List<String>) {
            if (full) {
                truncated = true
                return
            }
            if (row.size > MAX_COLS) truncated = true
            var end = minOf(row.size, MAX_COLS)
            while (end > 0 && row[end - 1].isEmpty()) end--
            rows.add(ArrayList(row.subList(0, end)))
            cells += maxOf(end, 1)
        }

        fun build(name: String, cut: Boolean): Sheet {
            var end = rows.size
            while (end > 0 && rows[end - 1].isEmpty()) end--
            val kept = ArrayList(rows.subList(0, end))
            return Sheet(name, kept, kept.maxOfOrNull { it.size } ?: 0, truncated || cut)
        }
    }

    /** SAX'ni erta to'xtatiş (varaq juda katta bölsa). */
    private class Stop : SAXException("to'xtatildi")

    private open class Handler : DefaultHandler() {
        /** Taşqi mazmun (XXE) yuklanmaydi. */
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))

        fun Attributes.plain(name: String): String? = getValue("", name)

        /** Nom fazosidan qat'i nazar, mahalliy nomi bo'yiça. */
        fun Attributes.local(name: String): String? {
            for (i in 0 until length) if (getLocalName(i) == name) return getValue(i)
            return null
        }
    }

    private fun parse(zip: ZipFile, path: String, handler: DefaultHandler) {
        val entry = zip.getEntry(path) ?: error("Faylda $path yöq")
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        Limited(zip.getInputStream(entry), MAX_ENTRY_BYTES).use { input ->
            try {
                factory.newSAXParser().parse(input, handler)
            } catch (e: Stop) {
                // kerakli qismi öqildi
            }
        }
    }

    /** Juda katta (yoki «zip bomba») yozuvni öqimaslik uçun. */
    private class Limited(input: InputStream, private var left: Long) : FilterInputStream(input) {
        override fun read(): Int {
            val r = super.read()
            if (r >= 0 && --left < 0) error("Fayl juda katta")
            return r
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val r = super.read(b, off, len)
            if (r > 0) {
                left -= r
                if (left < 0) error("Fayl juda katta")
            }
            return r
        }
    }
}
