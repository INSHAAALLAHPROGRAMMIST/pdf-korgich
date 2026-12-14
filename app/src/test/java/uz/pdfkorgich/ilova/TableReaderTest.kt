package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uz.pdfkorgich.ilova.engine.CellRef
import uz.pdfkorgich.ilova.engine.FileKind
import uz.pdfkorgich.ilova.engine.Sheet
import uz.pdfkorgich.ilova.engine.TableDoc
import uz.pdfkorgich.ilova.engine.TableReader
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TableReaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file(name: String, bytes: ByteArray): File = folder.newFile(name).apply { writeBytes(bytes) }

    private fun zip(name: String, entries: Map<String, String>): File {
        val f = folder.newFile(name)
        ZipOutputStream(f.outputStream()).use { z ->
            for ((path, text) in entries) {
                z.putNextEntry(ZipEntry(path))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        return f
    }

    @Test
    fun csvWithSemicolonQuotesAndDecimalComma() {
        val f = file("a.csv", "nom;narx;izoh\r\n\"Olma; qizil\";1,5;\"u \"\"yaxşi\"\"\nikki qator\"\r\nUzum;2,25;\r\n".toByteArray())
        assertEquals(FileKind.Csv, FileKind.detect(f, "a.csv"))
        val s = TableReader.read(f, FileKind.Csv).sheets.single()
        assertEquals(3, s.rows.size)
        assertEquals(listOf("Olma; qizil", "1,5", "u \"yaxşi\"\nikki qator"), s.rows[1])
        assertEquals(listOf("Uzum", "2,25"), s.rows[2])
        assertEquals(3, s.cols)
    }

    @Test
    fun oldCyrillicFileIsReadAsWindows1251() {
        val f = file("b.csv", "Имя,Город\nАли,Ташкент\n".toByteArray(Charset.forName("windows-1251")))
        assertEquals("Ташкент", TableReader.read(f, FileKind.Csv).sheets.single().cell(1, 1))
    }

    @Test
    fun xlsxSharedStringsNumbersDatesAndGaps() {
        val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val f = zip(
            "c.xlsx",
            mapOf(
                "xl/workbook.xml" to """<workbook xmlns="$main" xmlns:r="$rel"><sheets>
                    <sheet name="Hisob" sheetId="1" r:id="rId1"/></sheets></workbook>""",
                "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="x" Target="worksheets/sheet1.xml"/></Relationships>""",
                "xl/sharedStrings.xml" to """<sst xmlns="$main"><si><t>Sana</t></si><si><r><t>Ja</t></r><r><t>mi</t></r></si></sst>""",
                "xl/styles.xml" to """<styleSheet xmlns="$main"><cellStyleXfs><xf numFmtId="9"/></cellStyleXfs>
                    <cellXfs><xf numFmtId="0"/><xf numFmtId="14"/><xf numFmtId="4"/><xf numFmtId="9"/></cellXfs></styleSheet>""",
                "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$main"><sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="s"><v>1</v></c></row>
                    <row r="3"><c r="A3" s="1"><v>45658</v></c><c r="B3" s="2"><v>1234.5</v></c>
                    <c r="C3" s="3"><v>0.25</v></c><c r="D3"><f>A1</f><v>0.30000000000000004</v></c></row>
                    </sheetData></worksheet>""",
            ),
        )
        assertEquals(FileKind.Xlsx, FileKind.detect(f, "c.xlsx"))
        val s = TableReader.read(f, FileKind.Xlsx).sheets.single()
        assertEquals("Hisob", s.name)
        assertEquals(listOf("Sana", "", "Jami"), s.rows[0])
        assertEquals(emptyList<String>(), s.rows[1])
        // 45658 = 2025-01-01
        assertEquals(listOf("01.01.2025", "1234.50", "25%", "0.3"), s.rows[2])
    }

    @Test
    fun odsRepeatedEmptyCellsDoNotBlowUp() {
        val f = zip(
            "d.ods",
            mapOf(
                "mimetype" to "application/vnd.oasis.opendocument.spreadsheet",
                "content.xml" to """<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                    xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
                    xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:spreadsheet>
                    <table:table table:name="Bir"><table:table-row>
                    <table:table-cell><text:p>a</text:p></table:table-cell>
                    <table:table-cell table:number-columns-repeated="2"/>
                    <table:table-cell><text:p>b<text:s text:c="2"/>c</text:p><text:p>d</text:p></table:table-cell>
                    <table:table-cell table:number-columns-repeated="16000"/>
                    </table:table-row>
                    <table:table-row table:number-rows-repeated="1048000"><table:table-cell table:number-columns-repeated="16384"/></table:table-row>
                    </table:table></office:spreadsheet></office:body></office:document-content>""",
            ),
        )
        assertEquals(FileKind.Ods, FileKind.detect(f, "d.ods"))
        val s = TableReader.read(f, FileKind.Ods).sheets.single()
        assertEquals("Bir", s.name)
        assertEquals(1, s.rows.size)
        assertEquals(listOf("a", "", "", "b  c\nd"), s.rows[0])
    }

    @Test
    fun kindIsDecidedByContentBeforeName() {
        assertEquals(FileKind.Pdf, FileKind.detect(file("x.csv", "%PDF-1.7\n".toByteArray()), "x.csv"))
        assertEquals(FileKind.Legacy, FileKind.detect(file("y.xls", byteArrayOf(-48, -49, 17, -32, 0, 0)), "y.xls"))
        assertEquals(FileKind.Office, FileKind.detect(zip("z.docx", mapOf("word/document.xml" to "<a/>")), "z.docx"))
        assertEquals(FileKind.Text, FileKind.detect(file("n.txt", "salom".toByteArray()), "n.txt"))
        assertEquals(FileKind.Unknown, FileKind.detect(file("m.txt", byteArrayOf(1, 0, 2)), "m.txt"))
    }

    @Test
    fun columnLetters() {
        assertEquals(0, TableReader.columnIndex("A1"))
        assertEquals(26, TableReader.columnIndex("AA7"))
        assertEquals(54, TableReader.columnIndex("BC12"))
        assertEquals("BC12", CellRef(0, 11, 54).label)
    }

    @Test
    fun findIgnoresCaseAndApostropheKind() {
        val doc = TableDoc(listOf(Sheet("a", listOf(listOf("x", "Oʻzbek")), 2, false), Sheet("b", listOf(listOf("o'zbekiston")), 1, false)))
        assertEquals(listOf(CellRef(0, 0, 1), CellRef(1, 0, 0)), doc.find("o’ZBEK"))
    }
}
