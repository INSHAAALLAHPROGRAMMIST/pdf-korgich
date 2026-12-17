package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.HtmlMarkdown
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.SheetOrientation
import uz.pdfkorgich.ilova.engine.ops.SheetToPdfOp
import uz.pdfkorgich.ilova.engine.ops.SheetToPdfParams
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SheetToPdfOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private class Sink(private val cancelled0: Boolean = false) : ProgressSink {
        override val cancelled: Boolean get() = cancelled0
        override fun step(done: Int, total: Int) = Unit
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    private fun file(bytes: ByteArray): File = tmp.newFile().apply { writeBytes(bytes) }

    private fun run(
        src: File,
        label: String,
        params: SheetToPdfParams = SheetToPdfParams(),
        sink: ProgressSink = Sink(),
    ): File {
        val out = tmp.newFolder()
        val r = SheetToPdfOp.run(listOf(OpFile(src, label)), params, out, ctx(), sink)
        assertEquals(1, r.files.size)
        assertTrue(r.files[0].exists())
        return r.files[0]
    }

    private fun textOf(pdf: File): String =
        PDDocument.load(pdf).use { PDFTextStripper().getText(it) }.replace(Regex("\\s+"), "")

    private fun pagesOf(pdf: File): Int = PDDocument.load(pdf).use { it.numberOfPages }

    private fun failure(block: () -> Unit): OpFail {
        try {
            block()
        } catch (e: OpFail) {
            return e
        }
        fail("OpFail kutilgan edi")
        throw IllegalStateException()
    }

    @Test
    fun csvWithBomAndSemicolon() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val body = "Mahsulot;Narxi\nÖzbek çoy;1,5\nКитоб;7\n".toByteArray(Charsets.UTF_8)
        val out = run(file(bom + body), "narxlar.csv")
        assertEquals("narxlar.pdf", out.name)
        val text = textOf(out)
        assertTrue(text, text.contains("MahsulotNarxi"))
        assertTrue(text, text.contains("Özbekçoy1,5"))
        assertTrue(text, text.contains("Китоб7"))
        assertFalse(text, text.contains("﻿"))
    }

    @Test
    fun manyRowsMakeSeveralPagesAndRepeatHeader() {
        val sb = StringBuilder("Sarlavha,Qiymat\n")
        repeat(200) { sb.append("qator$it,$it\n") }
        val src = file(sb.toString().toByteArray())
        val out = run(src, "katta.csv")
        val pages = pagesOf(out)
        assertTrue("sahifalar: $pages", pages >= 2)
        val text = textOf(out)
        assertEquals(pages, Regex("SarlavhaQiymat").findAll(text).count())
        assertTrue(text.contains("qator199199"))

        val plain = run(src, "katta.csv", SheetToPdfParams(repeatHeader = false))
        assertEquals(1, Regex("SarlavhaQiymat").findAll(textOf(plain)).count())
    }

    @Test
    fun autoOrientationFollowsColumnCount() {
        val wide = file("a,b,c,d,e,f,g\n1,2,3,4,5,6,7\n".toByteArray())
        val narrow = file("a,b,c\n1,2,3\n".toByteArray())
        PDDocument.load(run(wide, "keng.csv")).use {
            assertTrue(it.getPage(0).mediaBox.width > it.getPage(0).mediaBox.height)
        }
        PDDocument.load(run(narrow, "tor.csv")).use {
            assertTrue(it.getPage(0).mediaBox.width < it.getPage(0).mediaBox.height)
        }
        PDDocument.load(run(narrow, "tor2.csv", SheetToPdfParams(orientation = SheetOrientation.Landscape))).use {
            assertTrue(it.getPage(0).mediaBox.width > it.getPage(0).mediaBox.height)
        }
    }

    @Test
    fun longCellsWrapInsteadOfCuttingOff() {
        val long = (1..60).joinToString(" ") { "so'z$it" }
        val out = run(file("Izoh,Son\n\"$long\",5\n".toByteArray()), "uzun.csv")
        val text = textOf(out)
        assertTrue(text, text.contains("so'z1"))
        assertTrue(text, text.contains("so'z60"))
    }

    @Test
    fun htmlEntitiesAndScriptRemoval() {
        val html = """<!DOCTYPE html><html><head><title>Sarl</title><style>p{color:red}</style></head>
            <body><script>alert('XSS')</script><!-- izoh -->
            <h1>Salom &amp; xayr</h1><p>5 &lt; 7&nbsp;ok &#1050;&#x44B; <a href="http://a.b">havola matni</a></p>
            <ul><li>Bir</li><li>Ikki</li></ul>
            <table><tr><th>A</th><th>B</th></tr><tr><td>1</td><td>2</td></tr></table>
            <pre>x = 1;
y = 2;</pre></body></html>"""
        val out = run(file(html.toByteArray()), "sahifa.html")
        assertEquals("sahifa.pdf", out.name)
        val text = textOf(out)
        assertTrue(text, text.contains("Salom&xayr"))
        assertTrue(text, text.contains("5<7okКы"))
        assertTrue(text, text.contains("havolamatni"))
        assertTrue(text, text.contains("Bir"))
        assertTrue(text, text.contains("Ikki"))
        assertTrue(text, text.contains("x=1;"))
        assertFalse(text, text.contains("XSS"))
        assertFalse(text, text.contains("alert"))
        assertFalse(text, text.contains("color"))
        assertFalse(text, text.contains("izoh"))
        assertFalse(text, text.contains("Sarl"))
    }

    @Test
    fun htmlToMarkdownStructure() {
        val md = HtmlMarkdown.toMarkdown(
            "<h2>Sarlavha</h2><p>Bir <b>qalin</b> so'z *yulduz*</p><ol><li>Bir</li><li>Ikki<ul><li>Ichki</li></ul></li></ol>" +
                "<table><tr><td>A</td><td>B | C</td></tr><tr><td>1</td></tr></table>",
        )
        assertTrue(md, md.contains("## Sarlavha"))
        assertTrue(md, md.contains("Bir qalin so'z \\*yulduz\\*"))
        assertTrue(md, md.contains("1. Bir\n2. Ikki"))
        assertTrue(md, md.contains("  - Ichki"))
        assertTrue(md, md.contains("| A | B \\| C |"))
        assertTrue(md, md.contains("| --- | --- |"))
        assertTrue(md, md.contains("| 1 |  |"))
    }

    @Test
    fun entitiesAreDecodedOnlyOnce() {
        assertEquals("&lt; & < — &unknown; &#0;", HtmlMarkdown.decode("&amp;lt; &amp; &lt; &mdash; &unknown; &#0;"))
    }

    @Test
    fun xlsxIsRead() {
        val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val entries = mapOf(
            "xl/workbook.xml" to """<workbook xmlns="$main" xmlns:r="$rel"><sheets>
                <sheet name="Hisob" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="x" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/sharedStrings.xml" to """<sst xmlns="$main"><si><t>Mijoz</t></si><si><t>Summa</t></si><si><t>Bahodir</t></si></sst>""",
            "xl/styles.xml" to """<styleSheet xmlns="$main"><cellXfs><xf numFmtId="0"/></cellXfs></styleSheet>""",
            "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$main"><sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                <row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2"><v>1250</v></c></row>
                </sheetData></worksheet>""",
        )
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            for ((path, text) in entries) {
                z.putNextEntry(ZipEntry(path))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        val out = run(f, "hisobot.xlsx")
        val text = textOf(out)
        assertTrue(text, text.contains("MijozSumma"))
        assertTrue(text, text.contains("Bahodir1250"))
    }

    @Test
    fun sourceDetectionByExtension() {
        assertEquals(SheetToPdfOp.Source.Table, SheetToPdfOp.sourceOf("a.CSV"))
        assertEquals(SheetToPdfOp.Source.Table, SheetToPdfOp.sourceOf("a.xlsx"))
        assertEquals(SheetToPdfOp.Source.Html, SheetToPdfOp.sourceOf("a.htm"))
        assertEquals(SheetToPdfOp.Source.Html, SheetToPdfOp.sourceOf("a.html"))
        assertNull(SheetToPdfOp.sourceOf("a.docx"))
        assertNull(SheetToPdfOp.sourceOf("a"))
    }

    @Test
    fun errorPaths() {
        val csv = file("a,b\n1,2\n".toByteArray())

        assertTrue(
            failure {
                SheetToPdfOp.run(emptyList(), SheetToPdfParams(), tmp.newFolder(), ctx(), Sink())
            } is OpFail.BadInput,
        )
        assertTrue(
            failure {
                SheetToPdfOp.run(
                    listOf(OpFile(csv, "a.csv"), OpFile(csv, "b.csv")),
                    SheetToPdfParams(), tmp.newFolder(), ctx(), Sink(),
                )
            } is OpFail.BadInput,
        )
        assertTrue(failure { run(csv, "a.docx") } is OpFail.Unsupported)
        assertTrue(failure { run(file("  \n\n".toByteArray()), "bos.csv") } is OpFail.BadInput)
        assertTrue(failure { run(file("<html><body><script>x()</script></body></html>".toByteArray()), "bos.html") } is OpFail.BadInput)
        assertTrue(failure { run(file(byteArrayOf(0, 1, 2, 3, 0, 5)), "buzuq.csv") } is OpFail.Broken)
        assertTrue(failure { run(csv, "a.csv", sink = Sink(cancelled0 = true)) } === OpFail.Cancelled)

        val big = StringBuilder("x,y\n")
        repeat(20_001) { big.append("$it,$it\n") }
        assertTrue(failure { run(file(big.toString().toByteArray()), "katta.csv") } is OpFail.TooBig)
    }
}
