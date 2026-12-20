package uz.pdfkorgich.ilova

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.NRect
import uz.pdfkorgich.ilova.engine.PageSize
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PageRenderer
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import uz.pdfkorgich.ilova.engine.ops.RedactArea
import uz.pdfkorgich.ilova.engine.ops.RedactOp
import uz.pdfkorgich.ilova.engine.ops.RedactParams
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RedactOpTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private val sink = object : ProgressSink {
        override fun step(done: Int, total: Int) {}
        override val cancelled: Boolean get() = false
    }

    /** Pdfium o'rnida: so'ralgan sahifa va o'lçamni yozib oladi, 8x8 oq bitmap qaytaradi. */
    private class FakeRenderer : PageRenderer {
        val requests = ArrayList<Triple<Int, Int, Int>>()
        val bitmaps = ArrayList<Bitmap>()
        var closed = false

        override fun open(file: File, password: String?) {}
        override fun pageCount(): Int = 0
        override fun size(index: Int): PageSize = PageSize(1f, 1f)
        override fun render(index: Int, width: Int, height: Int): Bitmap {
            requests.add(Triple(index, width, height))
            val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.WHITE)
            bitmaps.add(b)
            return b
        }

        override fun close() {
            closed = true
        }
    }

    private val labels = listOf("ALFA", "BETA", "GAMMA")

    /** Har sahifada özgaça matn; [rotations] — asl aylantirişlar; hamma sahifa 300 x 400. */
    private fun sample(rotations: List<Int> = listOf(0, 0, 0)): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            labels.forEachIndexed { i, text ->
                val p = PDPage(PDRectangle(300f, 400f))
                p.rotation = rotations[i]
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 18f)
                    cs.newLineAtOffset(50f, 200f)
                    cs.showText(text)
                    cs.endText()
                }
            }
            d.save(f)
        }
        return f
    }

    private fun area(page: Int, rect: NRect = NRect(0.1f, 0.1f, 0.6f, 0.4f)) = RedactArea(page, rect)

    private fun redact(
        src: File,
        areas: List<RedactArea>,
        r: FakeRenderer = FakeRenderer(),
        label: String = "kitob.pdf",
        params: (List<RedactArea>) -> RedactParams = { RedactParams(it) },
    ): File {
        val res = RedactOp.run(
            listOf(OpFile(src, label)),
            params(areas),
            tmp.newFolder(),
            OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) }, newRenderer = { r }),
            sink,
        )
        assertEquals(1, res.files.size)
        return res.files[0]
    }

    private fun texts(f: File): List<String> = PDDocument.load(f).use { d ->
        (1..d.numberOfPages).map { n ->
            val s = PDFTextStripper()
            s.startPage = n
            s.endPage = n
            s.getText(d).replace(Regex("\\s+"), "") // aylantirilgan sahifada harflar qatorlarga bölinadi
        }
    }

    @Test
    fun redactedPageLosesTextOthersKeepIt() {
        val src = sample()
        assertEquals(labels, texts(src)) // oracle: asl faylda matn bor
        val out = redact(src, listOf(area(1)))
        val t = texts(out)
        assertEquals(3, t.size)
        assertEquals("ALFA", t[0])
        assertEquals("", t[1])
        assertEquals("GAMMA", t[2])
        assertEquals("kitob-qoraytirilgan.pdf", out.name)
    }

    @Test
    fun redactedPageIsOneImageWithoutAnnotations() {
        val out = redact(sample(), listOf(area(0)))
        PDDocument.load(out).use { d ->
            val p = d.getPage(0)
            assertTrue(p.annotations.isEmpty())
            val names = p.resources.xObjectNames.toList()
            assertEquals(1, names.size)
            assertTrue(p.resources.isImageXObject(names[0]))
            assertTrue(p.resources.fontNames.none())
        }
    }

    @Test
    fun pageCountAndOrderArePreserved() {
        val out = redact(sample(), listOf(area(0), area(2)))
        val t = texts(out)
        assertEquals(listOf("", "BETA", ""), t)
    }

    @Test
    fun severalAreasOnOnePageRenderThePageOnce() {
        val r = FakeRenderer()
        val out = redact(sample(), listOf(area(1), area(1, NRect(0.5f, 0.5f, 0.9f, 0.9f)), area(1)), r)
        assertEquals(1, r.requests.size)
        assertEquals(1, r.requests[0].first)
        assertEquals(3, texts(out).size)
        assertEquals("1 sahifa rasmga aylantirildi. Tekşirildi: bu sahifalarda matn va faylda yashirin forma maydoni qolmadi.", note(sample(), listOf(area(1), area(1))))
    }

    private fun note(src: File, areas: List<RedactArea>): String? =
        RedactOp.run(
            listOf(OpFile(src, "kitob.pdf")),
            RedactParams(areas),
            tmp.newFolder(),
            OpContext(
                tmpDir = tmp.newFolder(),
                font = { ByteArrayInputStream(ByteArray(0)) },
                newRenderer = { FakeRenderer() },
            ),
            sink,
        ).note

    @Test
    fun pageSizeEqualsVisibleSize() {
        val src = sample(rotations = listOf(0, 90, 270))
        val r = FakeRenderer()
        val out = redact(src, listOf(area(0), area(1), area(2)), r)
        PDDocument.load(out).use { d ->
            // 0° — 300 x 400; 90° va 270° — köringan 400 x 300
            val sizes = (0 until 3).map { d.getPage(it).mediaBox.let { b -> b.width to b.height } }
            assertEquals(listOf(300f to 400f, 400f to 300f, 400f to 300f), sizes)
            assertTrue((0 until 3).all { d.getPage(it).rotation == 0 })
        }
        // rasm so'rovi ham köringan o'lçamda: 150 dpi
        assertEquals(Triple(0, 625, 833), r.requests[0])
        assertEquals(Triple(1, 833, 625), r.requests[1])
        assertEquals(Triple(2, 833, 625), r.requests[2])
    }

    @Test
    fun rotatedSourceLosesTextToo() {
        val out = redact(sample(rotations = listOf(0, 90, 0)), listOf(area(1)))
        assertEquals(listOf("ALFA", "", "GAMMA"), texts(out))
    }

    @Test
    fun everyBitmapIsRecycledAndRendererClosed() {
        val r = FakeRenderer()
        redact(sample(), listOf(area(0), area(1)), r)
        assertEquals(2, r.bitmaps.size)
        assertTrue(r.bitmaps.all { it.isRecycled })
        assertTrue(r.closed)
    }

    @Test
    fun sourceFileIsNotModified() {
        val src = sample()
        val before = src.readBytes()
        redact(src, listOf(area(0)))
        assertTrue(before.contentEquals(src.readBytes()))
        assertEquals(labels, texts(src))
    }

    @Test
    fun emptyAreasIsBadInput() {
        val r = FakeRenderer()
        try {
            redact(sample(), emptyList(), r)
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            assertFalse(e.message.isNullOrBlank())
        }
        assertTrue(r.requests.isEmpty())
    }

    @Test
    fun pageOutOfRangeAndEmptyRectAreBadInput() {
        for (bad in listOf(area(3), area(-1), area(0, NRect(0.3f, 0.3f, 0.3f, 0.8f)))) {
            try {
                redact(sample(), listOf(bad))
                fail("BadInput kutilgan edi: $bad")
            } catch (e: OpFail.BadInput) {
                // kutilgan
            }
        }
    }

    /**
     * Maxfiy matn sahifadan tashqarida ham turgan hujjat. 2-sahifa (BETA) qoraytiriladi deb faraz qilinadi:
     * unda forma maydoni (MAXFIY-1), unga olib boruvçi mundarija bandi (MAXFIY-2) va boşqa sahifadagi havola bor;
     * fayl xossalarida MAXFIY-3, XMP da MAXFIY-4. 1-sahifada qoladigan forma maydoni va mundarija bandi ham bor.
     */
    private fun secretSample(): File {
        val f = tmp.newFile()
        PDDocument().use { d ->
            val pages = labels.map { text ->
                val p = PDPage(PDRectangle(300f, 400f))
                d.addPage(p)
                PDPageContentStream(d, p).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 18f)
                    cs.newLineAtOffset(50f, 200f)
                    cs.showText(text)
                    cs.endText()
                }
                p
            }
            val form = PDAcroForm(d)
            fun field(name: String, value: String): Pair<PDTextField, PDAnnotationWidget> {
                val tf = PDTextField(form)
                tf.partialName = name
                tf.cosObject.setString(com.tom_roush.pdfbox.cos.COSName.V, value) // setValue() ko'rinişni çizadi, bizga kerak emas
                val w = PDAnnotationWidget()
                w.rectangle = PDRectangle(50f, 300f, 100f, 20f)
                tf.widgets = listOf(w)
                return tf to w
            }
            val (secretField, secretWidget) = field("gizli", "MAXFIY-1")
            val (keptField, keptWidget) = field("qoladi", "SAQLANADI-FORMA")
            form.fields = listOf(secretField, keptField)
            d.documentCatalog.acroForm = form
            // /CO (hisoblash tartibi): maxfiy maydonga qo'shimça havola, PdfBox shu havola tufayli uni faylga yozadi
            val co = com.tom_roush.pdfbox.cos.COSArray()
            co.add(secretField.cosObject)
            co.add(keptField.cosObject)
            form.cosObject.setItem(com.tom_roush.pdfbox.cos.COSName.getPDFName("CO"), co)
            pages[1].annotations = listOf(secretWidget)
            val link = PDAnnotationLink()
            link.rectangle = PDRectangle(10f, 10f, 50f, 20f)
            val toSecret = PDPageFitDestination()
            toSecret.setPage(pages[1])
            link.setDestination(toSecret)
            pages[0].annotations = listOf(keptWidget, link)

            fun item(title: String, page: PDPage): PDOutlineItem {
                val i = PDOutlineItem()
                i.title = title
                val dest = PDPageFitDestination()
                dest.setPage(page)
                i.setDestination(dest)
                return i
            }
            val outline = PDDocumentOutline()
            outline.addLast(item("SAQLANADI-BOLIM", pages[0]))
            outline.addLast(item("MAXFIY-2", pages[1]))
            outline.addLast(item("GAMMA-BOLIM", pages[2]))
            d.documentCatalog.documentOutline = outline

            // nomli manzil (MAXFIY-5) 2-sahifaga, tuzilma daraxtida /Alt (MAXFIY-6)
            fun n(s: String) = com.tom_roush.pdfbox.cos.COSName.getPDFName(s)
            val named = com.tom_roush.pdfbox.cos.COSArray()
            named.add(com.tom_roush.pdfbox.cos.COSString("MAXFIY-5"))
            named.add(toSecret.cosObject)
            val dests = com.tom_roush.pdfbox.cos.COSDictionary()
            dests.setItem(n("Names"), named)
            val names = com.tom_roush.pdfbox.cos.COSDictionary()
            names.setItem(n("Dests"), dests)
            d.documentCatalog.cosObject.setItem(n("Names"), names)
            val elem = com.tom_roush.pdfbox.cos.COSDictionary()
            elem.setItem(n("S"), n("Figure"))
            elem.setString(n("Alt"), "MAXFIY-6")
            val struct = com.tom_roush.pdfbox.cos.COSDictionary()
            struct.setItem(n("Type"), n("StructTreeRoot"))
            struct.setItem(n("K"), elem)
            d.documentCatalog.cosObject.setItem(n("StructTreeRoot"), struct)

            val info = PDDocumentInformation()
            info.title = "MAXFIY-3"
            d.documentInformation = info
            d.documentCatalog.metadata =
                PDMetadata(d, ByteArrayInputStream("<x:xmpmeta>MAXFIY-4</x:xmpmeta>".toByteArray()))
            d.save(f)
        }
        return f
    }

    /** Faylda [needle] umuman bormi: xom baytlarda ham, siqilgan oqimlarning yeçilgan matnida ham. */
    private fun fileMentions(f: File, needle: String): Boolean {
        if (String(f.readBytes(), Charsets.ISO_8859_1).contains(needle)) return true
        PDDocument.load(f).use { d ->
            for (o in d.document.objects) {
                val base = o.getObject()
                if (base is COSStream) {
                    val txt = runCatching { base.createInputStream().use { it.readBytes() } }.getOrNull() ?: continue
                    if (String(txt, Charsets.ISO_8859_1).contains(needle)) return true
                }
            }
        }
        return false
    }

    @Test
    fun secretSampleReallyHoldsTheSecretsBeforeRedaction() {
        // oracle: namunaning özida hamma maxfiy satr bor, aks holda keyingi testlar bo'şga o'tadi
        val src = secretSample()
        for (s in listOf("BETA", "MAXFIY-1", "MAXFIY-2", "MAXFIY-3", "MAXFIY-4", "MAXFIY-5", "MAXFIY-6")) {
            assertTrue("$s namunada yöq", fileMentions(src, s))
        }
    }

    @Test
    fun redactionLeavesNoSecretAnywhereInTheFile() {
        val out = redact(secretSample(), listOf(area(1)))
        for (s in listOf("BETA", "MAXFIY-1", "MAXFIY-2", "MAXFIY-3", "MAXFIY-4", "MAXFIY-5", "MAXFIY-6")) {
            assertFalse("$s qoraytirilgan faylda qoldi", fileMentions(out, s))
        }
        assertEquals(listOf("ALFA", "", "GAMMA"), texts(out))
    }

    @Test
    fun attachmentsAreReportedInTheNote() {
        val src = sample()
        val withFile = tmp.newFile()
        PDDocument.load(src).use { d ->
            fun n(s: String) = com.tom_roush.pdfbox.cos.COSName.getPDFName(s)
            val files = com.tom_roush.pdfbox.cos.COSDictionary()
            files.setItem(n("Names"), com.tom_roush.pdfbox.cos.COSArray())
            val names = com.tom_roush.pdfbox.cos.COSDictionary()
            names.setItem(n("EmbeddedFiles"), files)
            d.documentCatalog.cosObject.setItem(n("Names"), names)
            d.save(withFile)
        }
        assertTrue(note(withFile, listOf(area(1)))!!.contains("biriktirilgan fayllar"))
    }

    @Test
    fun calculationOrderKeepsOnlyKeptFields() {
        val out = redact(secretSample(), listOf(area(1)))
        PDDocument.load(out).use { d ->
            val form = d.documentCatalog.acroForm
            val co = form?.cosObject?.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("CO"))
                as? com.tom_roush.pdfbox.cos.COSArray
            assertTrue("/CO qolishi kerak (qoladigan maydon bor)", co != null && co.size() == 1)
        }
        assertEquals(0, RedactOp.orphanFields(out))
    }

    @Test
    fun orphanFieldIsDetected() {
        // oracle: sahifasiz maydon haqiqatan topiladi (/Fields dan olib taşlab, /CO da qoldiramiz)
        val src = secretSample()
        val broken = tmp.newFile()
        PDDocument.load(src).use { d ->
            val form = d.documentCatalog.acroForm!!
            val fields = form.cosObject.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.FIELDS)
                as com.tom_roush.pdfbox.cos.COSArray
            fields.remove(0)
            d.save(broken)
        }
        assertEquals(1, RedactOp.orphanFields(broken))
        assertEquals(0, RedactOp.orphanFields(src))
    }

    @Test
    fun keptPagesKeepTheirFormFieldsAndOutline() {
        val out = redact(secretSample(), listOf(area(1)))
        PDDocument.load(out).use { d ->
            assertEquals(listOf("qoladi"), d.documentCatalog.acroForm.fields.map { it.partialName })
            assertEquals(
                listOf("SAQLANADI-BOLIM", "GAMMA-BOLIM"),
                d.documentCatalog.documentOutline.children().map { it.title },
            )
        }
        assertTrue(fileMentions(out, "SAQLANADI-FORMA"))
    }

    @Test
    fun redactingEveryPageDropsFormAndOutlineCompletely() {
        val out = redact(secretSample(), listOf(area(0), area(1), area(2)))
        PDDocument.load(out).use { d ->
            assertTrue(d.documentCatalog.acroForm == null)
            assertTrue(d.documentCatalog.documentOutline == null)
        }
        assertFalse(fileMentions(out, "SAQLANADI-FORMA"))
    }

    @Test
    fun documentInfoCanBeKeptOnRequest() {
        val out = redact(secretSample(), listOf(area(1)), params = { RedactParams(it, scrubDocumentInfo = false) })
        assertTrue(fileMentions(out, "MAXFIY-3"))
        assertFalse(fileMentions(out, "MAXFIY-1")) // forma va mundarija baribir tozalanadi
    }

    @Test
    fun verificationFailsWhenTextSurvivesOnARedactedPage() {
        // oracle emas, tekşiruvning özi: matni bor sahifani «qoraytirilgan» deb ko'rsatsak, topishi kerak
        assertEquals(listOf(1), RedactOp.pagesWithText(sample(), listOf(1)))
        assertEquals(emptyList<Int>(), RedactOp.pagesWithText(redact(sample(), listOf(area(1))), listOf(1)))
    }

    @Test
    fun needsExactlyOneInput() {
        val f = OpFile(sample(), "kitob.pdf")
        try {
            RedactOp.run(
                listOf(f, f),
                RedactParams(listOf(area(0))),
                tmp.newFolder(),
                OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) }),
                sink,
            )
            fail("BadInput kutilgan edi")
        } catch (e: OpFail.BadInput) {
            // kutilgan
        }
    }
}
