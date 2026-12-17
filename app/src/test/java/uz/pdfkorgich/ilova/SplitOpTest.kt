package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRanges
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.SplitOp
import uz.pdfkorgich.ilova.engine.ops.SplitParams
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SplitOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private class Sink(var stopAfter: Int = Int.MAX_VALUE) : ProgressSink {
        val steps = ArrayList<Pair<Int, Int>>()
        override val cancelled: Boolean get() = steps.size >= stopAfter
        override fun step(done: Int, total: Int) {
            steps.add(done to total)
        }
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    /** [n] sahifali PDF: i-sahifada «P01», «P02»… yozuvi (ikki xonali, qisman moslik chiqmasin). */
    private fun source(n: Int, name: String = "src.pdf", password: String? = null): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            val font = fontFile.inputStream().use { PDType0Font.load(d, it, true) }
            for (i in 1..n) {
                val p = PDPage(PDRectangle(300f, 400f))
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(font, 24f)
                    cs.newLineAtOffset(50f, 200f)
                    cs.showText("P%02d".format(i))
                    cs.endText()
                }
            }
            if (password != null) {
                val policy = StandardProtectionPolicy(password, password, AccessPermission())
                policy.encryptionKeyLength = 128
                d.protect(policy)
            }
            d.save(f)
        }
        return f
    }

    /** Natijaning har sahifasidagi «Pxx» belgisi (tartibda). */
    private fun markers(f: File): List<String> = PDDocument.load(f).use { d ->
        (1..d.numberOfPages).map { i ->
            val s = PDFTextStripper()
            s.startPage = i
            s.endPage = i
            s.getText(d).trim()
        }
    }

    private fun ranges(text: String, total: Int): List<IntRange> =
        (PageRanges.parse(text, total) as PageRanges.Result.Ok).ranges

    @Test
    fun extractsRangesIntoOneFileInGivenOrder() {
        val src = source(10)
        val out = tmp.newFolder("out")
        val res = SplitOp.run(
            listOf(OpFile(src, "src.pdf")),
            SplitParams(ranges("7, 1-3", 10)),
            out, ctx(), Sink(),
        )
        assertEquals(1, res.files.size)
        assertEquals("src-7_1-3.pdf", res.files[0].name)
        assertEquals(listOf("P07", "P01", "P02", "P03"), markers(res.files[0]))
        assertEquals("4 sahifa", res.note)
        assertTrue(res.files[0].parentFile == out)
    }

    @Test
    fun duplicatePagesAreAllowed() {
        val src = source(5)
        val res = SplitOp.run(
            listOf(OpFile(src, "src.pdf")),
            SplitParams(ranges("3, 3, 2", 5)),
            tmp.newFolder("out"), ctx(), Sink(),
        )
        assertEquals(listOf("P03", "P03", "P02"), markers(res.files[0]))
    }

    @Test
    fun everyNMakesSeveralFilesWithRangeNames() {
        val src = source(10)
        val res = SplitOp.run(
            listOf(OpFile(src, "hisobot.pdf")),
            SplitParams(PageRanges.everyN(10, 4), separate = true),
            tmp.newFolder("out"), ctx(), Sink(),
        )
        assertEquals(listOf("hisobot-1-4.pdf", "hisobot-5-8.pdf", "hisobot-9-10.pdf"), res.files.map { it.name })
        assertEquals(listOf("P01", "P02", "P03", "P04"), markers(res.files[0]))
        assertEquals(listOf("P05", "P06", "P07", "P08"), markers(res.files[1]))
        assertEquals(listOf("P09", "P10"), markers(res.files[2]))
        assertEquals("3 ta fayl", res.note)
    }

    @Test
    fun separateRangesMakeOneFileEach() {
        val src = source(10)
        val res = SplitOp.run(
            listOf(OpFile(src, "a.pdf")),
            SplitParams(ranges("1-2, 7", 10), separate = true),
            tmp.newFolder("out"), ctx(), Sink(),
        )
        assertEquals(listOf("a-1-2.pdf", "a-7.pdf"), res.files.map { it.name })
        assertEquals(listOf("P07"), markers(res.files[1]))
    }

    @Test
    fun sourceFileIsNotModified() {
        val src = source(4)
        val before = src.readBytes()
        SplitOp.run(listOf(OpFile(src, "src.pdf")), SplitParams(listOf(0..1)), tmp.newFolder("out"), ctx(), Sink())
        assertTrue(before.contentEquals(src.readBytes()))
    }

    @Test
    fun rangeBeyondDocumentIsBadInput() {
        val src = source(3)
        try {
            SplitOp.run(listOf(OpFile(src, "src.pdf")), SplitParams(listOf(0..3)), tmp.newFolder("out"), ctx(), Sink())
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertTrue(e.message!!.contains("3 sahifa"))
        }
    }

    @Test
    fun emptyRangesAndWrongInputCountAreBadInput() {
        val src = source(3)
        val f = OpFile(src, "src.pdf")
        for (call in listOf<() -> Unit>(
            { SplitOp.run(listOf(f), SplitParams(emptyList()), tmp.newFolder(), ctx(), Sink()) },
            { SplitOp.run(emptyList(), SplitParams(listOf(0..0)), tmp.newFolder(), ctx(), Sink()) },
            { SplitOp.run(listOf(f, f), SplitParams(listOf(0..0)), tmp.newFolder(), ctx(), Sink()) },
        )) {
            try {
                call()
                fail("BadInput kutilgan edi")
            } catch (e: OpFail.BadInput) {
                // kutilgan
            }
        }
    }

    @Test
    fun passwordProtectedNeedsPasswordThenSplits() {
        val src = source(4, password = "sir123")
        val out = tmp.newFolder("out")
        try {
            SplitOp.run(listOf(OpFile(src, "sir.pdf")), SplitParams(listOf(0..1)), out, ctx(), Sink())
            fail("NeedPassword kutilgan edi")
        } catch (e: OpFail.NeedPassword) {
            assertEquals("sir.pdf", e.label)
        }
        try {
            SplitOp.run(listOf(OpFile(src, "sir.pdf", "xato")), SplitParams(listOf(0..1)), out, ctx(), Sink())
            fail("WrongPassword kutilgan edi")
        } catch (e: OpFail.WrongPassword) {
            // kutilgan
        }
        val res = SplitOp.run(listOf(OpFile(src, "sir.pdf", "sir123")), SplitParams(listOf(1..2)), out, ctx(), Sink())
        // natija parolsiz oçiladi
        assertEquals(listOf("P02", "P03"), markers(res.files[0]))
    }

    @Test
    fun brokenFileIsReported() {
        val bad = tmp.newFile("bad.pdf").apply { writeText("bu PDF emas") }
        try {
            SplitOp.run(listOf(OpFile(bad, "bad.pdf")), SplitParams(listOf(0..0)), tmp.newFolder("out"), ctx(), Sink())
            fail("Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertEquals("bad.pdf", e.label)
        }
    }

    @Test
    fun cancelStopsAndReportsProgress() {
        val src = source(6)
        try {
            SplitOp.run(
                listOf(OpFile(src, "src.pdf")),
                SplitParams(listOf(0..5)),
                tmp.newFolder("out"), ctx(), Sink(stopAfter = 3),
            )
            fail("Cancelled kutilgan edi")
        } catch (e: OpFail) {
            assertTrue(e === OpFail.Cancelled)
        }

        val sink = Sink()
        SplitOp.run(listOf(OpFile(src, "src.pdf")), SplitParams(listOf(0..5)), tmp.newFolder("out2"), ctx(), sink)
        assertEquals(6, sink.steps.last().first)
        assertEquals(6, sink.steps.last().second)
    }

    @Test
    fun linkAnnotationSurvivesButDoesNotDragSourceAlong() {
        val src = File(tmp.root, "links.pdf")
        PDDocument().use { d ->
            repeat(3) { d.addPage(PDPage(PDRectangle(300f, 400f))) }
            val link = PDAnnotationLink()
            link.rectangle = PDRectangle(10f, 10f, 100f, 30f)
            val dest = PDPageFitDestination()
            dest.page = d.getPage(2)
            link.destination = dest
            d.getPage(0).annotations = listOf<PDAnnotation>(link)
            d.save(src)
        }
        val res = SplitOp.run(listOf(OpFile(src, "links.pdf")), SplitParams(listOf(0..0)), tmp.newFolder("out"), ctx(), Sink())
        PDDocument.load(res.files[0]).use { d ->
            assertEquals(1, d.numberOfPages)
            val links = d.getPage(0).annotations.filterIsInstance<PDAnnotationLink>()
            assertTrue(links.isNotEmpty())
            assertNotNull(links[0].rectangle)
        }
        assertFalse(res.files[0].length() == 0L)
    }
}
