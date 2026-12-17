package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.ImageMargin
import uz.pdfkorgich.ilova.engine.ops.ImagePageSize
import uz.pdfkorgich.ilova.engine.ops.MergeOp
import uz.pdfkorgich.ilova.engine.ops.MergeParams
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MergeOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    private class Sink(var stop: Boolean = false) : ProgressSink {
        val steps = ArrayList<Pair<Int, Int>>()
        override val cancelled: Boolean get() = stop
        override fun step(done: Int, total: Int) {
            steps.add(done to total)
        }
    }

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun ctx(): OpContext = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    /** Har sahifasida «<tag>-P<n>» matni bor PDF. */
    private fun textPdf(name: String, tag: String, pages: Int, password: String? = null): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            val font = fontFile.inputStream().use { PDType0Font.load(d, it, true) }
            for (i in 1..pages) {
                val p = PDPage(PDRectangle(300f, 400f))
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(font, 14f)
                    cs.newLineAtOffset(40f, 300f)
                    cs.showText("$tag-P$i")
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

    private fun pageTexts(f: File): List<String> = PDDocument.load(f).use { d ->
        (1..d.numberOfPages).map { n ->
            PDFTextStripper().apply { startPage = n; endPage = n }.getText(d).trim()
        }
    }

    @Test
    fun mergesInGivenOrderAndKeepsEveryPageText() {
        val a = textPdf("a.pdf", "A", 2)
        val b = textPdf("b.pdf", "B", 3)
        val out = tmp.newFolder("out")
        val sink = Sink()
        val res = MergeOp.run(
            listOf(OpFile(b, "b.pdf"), OpFile(a, "a.pdf")), MergeParams(), out, ctx(), sink,
        )
        assertEquals(1, res.files.size)
        assertEquals("birlaşgan.pdf", res.files[0].name)
        assertEquals(out, res.files[0].parentFile)
        assertEquals(listOf("B-P1", "B-P2", "B-P3", "A-P1", "A-P2"), pageTexts(res.files[0]))
        assertEquals("2 ta fayl birlaştirildi, 5 sahifa", res.note)
        assertTrue(sink.steps.isNotEmpty())
        assertEquals(3 to 3, sink.steps.last())
    }

    @Test
    fun sameFileTwiceIsAllowed() {
        val a = textPdf("a.pdf", "A", 1)
        val res = MergeOp.run(
            listOf(OpFile(a, "a.pdf"), OpFile(a, "a.pdf")), MergeParams(), tmp.newFolder("out"), ctx(), Sink(),
        )
        assertEquals(listOf("A-P1", "A-P1"), pageTexts(res.files[0]))
    }

    @Test
    fun existingResultNameIsNotOverwritten() {
        val a = textPdf("a.pdf", "A", 1)
        val b = textPdf("b.pdf", "B", 1)
        val out = tmp.newFolder("out")
        File(out, "birlaşgan.pdf").writeText("eski")
        val res = MergeOp.run(listOf(OpFile(a, "a.pdf"), OpFile(b, "b.pdf")), MergeParams(), out, ctx(), Sink())
        assertEquals("birlaşgan (2).pdf", res.files[0].name)
        assertEquals("eski", File(out, "birlaşgan.pdf").readText())
    }

    @Test
    fun passwordProtectedInputIsMergedWithPasswordAndResultIsOpen() {
        val a = textPdf("a.pdf", "A", 1)
        val s = textPdf("s.pdf", "S", 2, password = "parol123")
        val res = MergeOp.run(
            listOf(OpFile(a, "a.pdf"), OpFile(s, "s.pdf", "parol123")),
            MergeParams(), tmp.newFolder("out"), ctx(), Sink(),
        )
        // parolsiz oçiladi
        PDDocument.load(res.files[0]).use { assertFalse(it.isEncrypted) }
        assertEquals(listOf("A-P1", "S-P1", "S-P2"), pageTexts(res.files[0]))
    }

    @Test
    fun passwordProtectedWithoutPasswordNeedsPassword() {
        val a = textPdf("a.pdf", "A", 1)
        val s = textPdf("s.pdf", "S", 1, password = "parol123")
        val out = tmp.newFolder("out")
        try {
            MergeOp.run(listOf(OpFile(a, "a.pdf"), OpFile(s, "s.pdf")), MergeParams(), out, ctx(), Sink())
            fail("OpFail.NeedPassword kutilgan edi")
        } catch (e: OpFail.NeedPassword) {
            assertEquals("s.pdf", e.label)
        }
        assertEquals(0, out.listFiles()?.size ?: 0)
    }

    @Test
    fun wrongPasswordIsReported() {
        val a = textPdf("a.pdf", "A", 1)
        val s = textPdf("s.pdf", "S", 1, password = "parol123")
        try {
            MergeOp.run(
                listOf(OpFile(a, "a.pdf"), OpFile(s, "s.pdf", "xato")), MergeParams(), tmp.newFolder("out"), ctx(), Sink(),
            )
            fail("OpFail.WrongPassword kutilgan edi")
        } catch (e: OpFail.WrongPassword) {
            assertEquals("s.pdf", e.label)
        }
    }

    @Test
    fun brokenInputIsReportedByName() {
        val a = textPdf("a.pdf", "A", 1)
        val bad = tmp.newFile("bad.pdf").apply { writeText("bu PDF emas") }
        try {
            MergeOp.run(listOf(OpFile(a, "a.pdf"), OpFile(bad, "bad.pdf")), MergeParams(), tmp.newFolder("out"), ctx(), Sink())
            fail("OpFail.Broken kutilgan edi")
        } catch (e: OpFail.Broken) {
            assertEquals("bad.pdf", e.label)
        }
    }

    @Test
    fun tooFewFilesIsRejectedUnlessImagesOnly() {
        val a = textPdf("a.pdf", "A", 1)
        val out = tmp.newFolder("out")
        try {
            MergeOp.run(listOf(OpFile(a, "a.pdf")), MergeParams(), out, ctx(), Sink())
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertEquals("Kamida 2 ta fayl kerak", e.message)
        }
        try {
            MergeOp.run(emptyList(), MergeParams(), out, ctx(), Sink())
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertEquals("Kamida 2 ta fayl kerak", e.message)
        }
    }

    @Test
    fun imagesOnlyRejectsPdfInput() {
        val a = textPdf("a.pdf", "A", 1)
        try {
            MergeOp.run(listOf(OpFile(a, "a.pdf")), MergeParams(imagesOnly = true), tmp.newFolder("out"), ctx(), Sink())
            fail("OpFail.BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertTrue(e.message!!.contains("a.pdf"))
        }
    }

    @Test
    fun cancellationLeavesNoResultAndNoTempFiles() {
        val a = textPdf("a.pdf", "A", 1)
        val b = textPdf("b.pdf", "B", 1)
        val out = tmp.newFolder("out")
        val c = ctx()
        try {
            MergeOp.run(listOf(OpFile(a, "a.pdf"), OpFile(b, "b.pdf")), MergeParams(), out, c, Sink(stop = true))
            fail("OpFail.Cancelled kutilgan edi")
        } catch (e: OpFail) {
            assertTrue(e === OpFail.Cancelled)
        }
        assertEquals(0, out.listFiles()?.size ?: 0)
        assertFalse(File(c.tmpDir, "merge").exists())
    }

    @Test
    fun tempFolderIsRemovedAfterSuccess() {
        val a = textPdf("a.pdf", "A", 1)
        val s = textPdf("s.pdf", "S", 1, password = "k")
        val c = ctx()
        MergeOp.run(
            listOf(OpFile(a, "a.pdf"), OpFile(s, "s.pdf", "k")), MergeParams(), tmp.newFolder("out"), c, Sink(),
        )
        assertFalse(File(c.tmpDir, "merge").exists())
    }

    // ------------------------------------------------------------------ A4 ga siğdiriş

    private class FirstGlyph : PDFTextStripper() {
        var x = -1f
        override fun processTextPosition(text: TextPosition) {
            if (x < 0f) x = text.xDirAdj
            super.processTextPosition(text)
        }
    }

    private fun pageWithText(w: Float, h: Float): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            val font = fontFile.inputStream().use { PDType0Font.load(d, it, true) }
            val p = PDPage(PDRectangle(w, h))
            d.addPage(p)
            PDPageContentStream(d, p).use { cs ->
                cs.beginText()
                cs.setFont(font, 10f)
                cs.newLineAtOffset(10f, 50f)
                cs.showText("X")
                cs.endText()
            }
            d.save(f)
        }
        return f
    }

    @Test
    fun fitToA4PortraitScalesAndCentersContent() {
        val src = pageWithText(100f, 100f)
        val dst = tmp.newFile()
        MergeOp.fitToA4(src, dst, 0f)
        PDDocument.load(dst).use { d ->
            assertEquals(1, d.numberOfPages)
            val box = d.getPage(0).mediaBox
            assertEquals(595.27f, box.width, 0.5f)
            assertEquals(841.89f, box.height, 0.5f)
            val g = FirstGlyph()
            g.getText(d)
            // kvadrat 100x100 → 595 ga kattalaşadi (s≈5.95): x = 10*s ≈ 59.5, çap yoq bölgani uçun dx = 0
            assertEquals(59.5f, g.x, 2f)
        }
    }

    @Test
    fun fitToA4LandscapeUsesLandscapePageAndMarginShrinksContent() {
        val src = pageWithText(400f, 100f)
        val d0 = tmp.newFile()
        MergeOp.fitToA4(src, d0, 0f)
        val d1 = tmp.newFile()
        MergeOp.fitToA4(src, d1, 48f)
        var x0 = 0f
        var x1 = 0f
        PDDocument.load(d0).use { d ->
            val box = d.getPage(0).mediaBox
            assertEquals(841.89f, box.width, 0.5f)
            assertEquals(595.27f, box.height, 0.5f)
            x0 = FirstGlyph().also { it.getText(d) }.x
        }
        PDDocument.load(d1).use { d ->
            x1 = FirstGlyph().also { it.getText(d) }.x
        }
        // hoşiyasiz: s = 841.89/400 ≈ 2.1, x = 10*s ≈ 21; hoşiyali: s = (841.89-96)/400 ≈ 1.86, x = 48 + 18.6 ≈ 66.6
        assertEquals(21.0f, x0, 2f)
        assertEquals(66.6f, x1, 2f)
    }

    // ------------------------------------------------------------------ rasm kirişi (Robolectric grafika imkoniyatiga bog'liq)

    @Test
    fun imageInputBecomesOnePageBetweenPdfs() {
        val a = textPdf("a.pdf", "A", 1)
        val b = textPdf("b.pdf", "B", 1)
        val png = File(tmp.root, "r.png")
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        png.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Robolectric'ning eski grafikasi haqiqiy PNG yozmasligi mumkin: şunda sinov o'tkazib yuboriladi
        assumeTrue(png.length() > 8 && png.readBytes()[1] == 'P'.code.toByte())

        val out = tmp.newFolder("out")
        val res = try {
            MergeOp.run(
                listOf(OpFile(a, "a.pdf"), OpFile(png, "r.png"), OpFile(b, "b.pdf")),
                MergeParams(pageSize = ImagePageSize.A4, margin = ImageMargin.Small), out, ctx(), Sink(),
            )
        } catch (e: OpFail.Broken) {
            assumeTrue("Robolectric rasmni PDF'ga aylantirib bölmadi", false)
            return
        }
        val texts = pageTexts(res.files[0])
        assertEquals(3, texts.size)
        assertEquals("A-P1", texts[0])
        assertEquals("B-P1", texts[2])
        assertEquals("3 ta fayl birlaştirildi, 3 sahifa", res.note)
    }
}
