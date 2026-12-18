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
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.CompareOp
import uz.pdfkorgich.ilova.engine.ops.CompareParams
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.OpOutput
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CompareOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fontFile = File("src/main/assets/fonts/NotoSans-Regular.ttf")

    private class Sink(private val cancelAfter: Int = Int.MAX_VALUE) : ProgressSink {
        var steps = 0
        override val cancelled: Boolean get() = steps >= cancelAfter
        override fun step(done: Int, total: Int) {
            steps = done
        }
    }

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { fontFile.inputStream() })

    /** Har element — bitta sahifa; sahifa matni bir qatorda. Bö'ş qator — matnsiz sahifa. */
    private fun pdf(name: String, vararg pages: String, password: String? = null): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            val font = fontFile.inputStream().use { PDType0Font.load(d, it, true) }
            for (text in pages) {
                val p = PDPage(PDRectangle(600f, 800f))
                d.addPage(p)
                if (text.isNotEmpty()) {
                    PDPageContentStream(d, p).use { cs ->
                        cs.beginText()
                        cs.setFont(font, 10f)
                        cs.newLineAtOffset(40f, 700f)
                        cs.showText(text)
                        cs.endText()
                    }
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

    private fun compare(
        old: File,
        new: File,
        params: CompareParams = CompareParams(),
        sink: ProgressSink = Sink(),
        out: File = tmp.newFolder(),
    ): OpOutput = CompareOp.run(
        listOf(OpFile(old, "eski.pdf"), OpFile(new, "yangi.pdf")),
        params,
        out,
        ctx(),
        sink,
    )

    private fun text(f: File): String = PDDocument.load(f).use { PDFTextStripper().getText(it) }

    private fun pageCount(f: File): Int = PDDocument.load(f).use { it.numberOfPages }

    @Test
    fun sameTextGivesSamePage() {
        val r = compare(pdf("a.pdf", "bir ikki uch", "tort besh"), pdf("b.pdf", "bir ikki uch", "tort besh"))
        assertEquals(1, r.files.size)
        assertEquals("yangi-farq.pdf", r.files[0].name)
        assertEquals("Fayllar matni bir xil", r.note)
        assertEquals(1, pageCount(r.files[0]))
        assertTrue(text(r.files[0]).contains("bir xil"))
    }

    @Test
    fun addedAndRemovedWordsAreCountedByHand() {
        // eski: a b c d e f ; yangi: a X c d Y Z f  =>  b öçirildi, e öçirildi; X, Y, Z qö'şildi
        val r = compare(pdf("a.pdf", "aa bb cc dd ee ff"), pdf("b.pdf", "aa XX cc dd YY ZZ ff"))
        assertEquals("+3 −2 so'z", r.note)
        val t = text(r.files[0]).replace(Regex("\\s+"), " ")
        assertTrue(t, t.contains("3 so'z q"))
        assertTrue(t, t.contains("2 so'z "))
        assertTrue(t, t.contains("1 sahifa"))
        for (w in listOf("aa", "bb", "XX", "YY", "ZZ", "ff")) assertTrue("$w: $t", t.contains(w))
    }

    @Test
    fun onlyAdditionAndOnlyRemoval() {
        val add = compare(pdf("a.pdf", "bir ikki"), pdf("b.pdf", "bir ikki uch tort"))
        assertEquals("+2 −0 so'z", add.note)
        val del = compare(pdf("c.pdf", "bir ikki uch tort"), pdf("d.pdf", "bir tort"))
        assertEquals("+0 −2 so'z", del.note)
    }

    @Test
    fun pageSplitChangeDoesNotCreateFalseDifferences() {
        // bir xil so'zlar, boshqa sahifa bö'linişi
        val one = compare(pdf("a.pdf", "aa bb cc dd ee ff gg"), pdf("b.pdf", "aa bb cc", "dd ee", "ff gg"))
        assertEquals("Fayllar matni bir xil", one.note)
        // shu bö'linişda bitta so'z qö'şilgan
        val two = compare(pdf("c.pdf", "aa bb cc dd ee ff gg"), pdf("d.pdf", "aa bb cc", "dd NEW ee", "ff gg"))
        assertEquals("+1 −0 so'z", two.note)
        assertTrue(text(two.files[0]).contains("NEW"))
    }

    @Test
    fun changesOnlyOnOneOfThreePagesReportOnePage() {
        val r = compare(
            pdf("a.pdf", "p1a p1b", "p2a p2b", "p3a p3b"),
            pdf("b.pdf", "p1a p1b", "p2a QQ p2b", "p3a p3b"),
        )
        assertEquals("+1 −0 so'z", r.note)
        val t = text(r.files[0]).replace(Regex("\\s+"), " ")
        assertTrue(t, t.contains("1 sahifa"))
        assertTrue(t, t.contains("QQ"))
        assertFalse(t, t.contains("p1a"))
        assertFalse(t, t.contains("p3b"))
    }

    @Test
    fun differenceSkeletonMatchesIndependentLcs() {
        // mustaqil oracle: so'zlar soni - LCS; qö'şildi = new - lcs, öçirildi = old - lcs
        val oldW = "q w e r t y u i o p a s d f g h j k l".split(" ")
        val newW = "q e w r t u y i p o a d s f h g j l k z".split(" ")
        val lcs = Array(oldW.size + 1) { IntArray(newW.size + 1) }
        for (i in oldW.indices) for (j in newW.indices) {
            lcs[i + 1][j + 1] = if (oldW[i] == newW[j]) lcs[i][j] + 1 else maxOf(lcs[i][j + 1], lcs[i + 1][j])
        }
        val common = lcs[oldW.size][newW.size]
        val r = compare(pdf("a.pdf", oldW.joinToString(" ")), pdf("b.pdf", newW.joinToString(" ")))
        assertEquals("+${newW.size - common} −${oldW.size - common} so'z", r.note)
    }

    @Test
    fun pdfWithoutTextIsReported() {
        val r = compare(pdf("a.pdf", ""), pdf("b.pdf", ""))
        assertEquals("Skanerlangan fayl: matn yöq", r.note)
        assertEquals(1, pageCount(r.files[0]))
        val one = compare(pdf("c.pdf", ""), pdf("d.pdf", "bir ikki"))
        assertEquals("+2 −0 so'z", one.note)
    }

    @Test
    fun passwordProtectedInputNeedsPassword() {
        val locked = pdf("a.pdf", "bir ikki", password = "sir")
        try {
            compare(locked, pdf("b.pdf", "bir ikki"))
            fail("NeedPassword kutilgan edi")
        } catch (e: OpFail.NeedPassword) {
            assertEquals("eski.pdf", e.label)
        }
        // parol berilsa ishlaydi
        val r = CompareOp.run(
            listOf(OpFile(locked, "eski.pdf", "sir"), OpFile(pdf("c.pdf", "bir ikki"), "yangi.pdf")),
            CompareParams(),
            tmp.newFolder(),
            ctx(),
            Sink(),
        )
        assertEquals("Fayllar matni bir xil", r.note)
    }

    @Test
    fun needsExactlyTwoFiles() {
        val f = pdf("a.pdf", "bir")
        for (list in listOf(emptyList(), listOf(OpFile(f, "a.pdf")), List(3) { OpFile(f, "a.pdf") })) {
            try {
                CompareOp.run(list, CompareParams(), tmp.newFolder(), ctx(), Sink())
                fail("BadInput kutilgan edi")
            } catch (e: OpFail.BadInput) {
                assertTrue(e.message!!.contains("Ikki fayl"))
            }
        }
    }

    @Test
    fun tooManyWordsFailsWithTooBig() {
        try {
            compare(
                pdf("a.pdf", "bir ikki uch tort besh"),
                pdf("b.pdf", "bir ikki uch tort besh"),
                CompareParams(maxWords = 8),
            )
            fail("TooBig kutilgan edi")
        } catch (e: OpFail.TooBig) {
            assertTrue(e.message!!.contains("juda katta"))
        }
    }

    @Test
    fun cancelledLeavesNoOutput() {
        val out = tmp.newFolder()
        try {
            compare(pdf("a.pdf", "bir", "ikki"), pdf("b.pdf", "bir", "uch"), sink = Sink(cancelAfter = 1), out = out)
            fail("bekor qilinişi kerak edi")
        } catch (e: OpFail) {
            assertSame(OpFail.Cancelled, e)
        }
        assertEquals(0, out.listFiles()?.size ?: 0)
    }

    @Test
    fun originalsAreNotChanged() {
        val a = pdf("a.pdf", "bir ikki")
        val b = pdf("b.pdf", "bir uch")
        val ba = a.readBytes()
        val bb = b.readBytes()
        compare(a, b)
        assertTrue(ba.contentEquals(a.readBytes()))
        assertTrue(bb.contentEquals(b.readBytes()))
    }
}
