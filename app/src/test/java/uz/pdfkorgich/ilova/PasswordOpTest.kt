package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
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
import uz.pdfkorgich.ilova.engine.ops.OpContext
import uz.pdfkorgich.ilova.engine.ops.OpFail
import uz.pdfkorgich.ilova.engine.ops.OpFile
import uz.pdfkorgich.ilova.engine.ops.PasswordOp
import uz.pdfkorgich.ilova.engine.ops.PasswordParams
import uz.pdfkorgich.ilova.engine.ops.ProgressSink
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PasswordOpTest {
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

    private fun ctx() = OpContext(tmpDir = tmp.newFolder(), font = { ByteArrayInputStream(ByteArray(0)) })

    private fun plainPdf(name: String, text: String): File {
        val f = File(tmp.root, name)
        PDDocument().use { d ->
            val p = PDPage(PDRectangle.A4)
            d.addPage(p)
            PDPageContentStream(d, p).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText(text)
                cs.endText()
            }
            d.save(f)
        }
        return f
    }

    private fun textOf(f: File, password: String = ""): String = PDDocument.load(f, password).use { d ->
        PDFTextStripper().getText(d).replace(Regex("\\s+"), "")
    }

    private fun setPw(src: File, label: String, pw: String, srcPw: String? = null, strong: Boolean = false): File {
        val out = tmp.newFolder()
        val res = PasswordOp.run(listOf(OpFile(src, label, srcPw)), PasswordParams(false, pw, strong), out, ctx(), sink)
        assertEquals(1, res.files.size)
        return res.files[0]
    }

    @Test
    fun setPasswordOpensWithPasswordAndKeepsText() {
        val src = plainPdf("a.pdf", "Salom dunyo")
        val res = setPw(src, "hisobot.pdf", "sir123")
        assertEquals("hisobot-parolli.pdf", res.name)
        assertEquals("Salomdunyo", textOf(res, "sir123"))
        PDDocument.load(res, "sir123").use { assertTrue(it.isEncrypted) }
    }

    @Test
    fun setPasswordRejectsOpeningWithoutOrWithWrongPassword() {
        val res = setPw(plainPdf("a.pdf", "x"), "a.pdf", "sir123")
        try {
            PDDocument.load(res).close()
            fail("parolsiz oçilmasligi kerak")
        } catch (_: InvalidPasswordException) {
        }
        try {
            PDDocument.load(res, "boshqa").close()
            fail("noto'ğri parol bilan oçilmasligi kerak")
        } catch (_: InvalidPasswordException) {
        }
    }

    @Test
    fun defaultIsAes128() {
        val res = setPw(plainPdf("a.pdf", "Salom"), "a.pdf", "sir123")
        PDDocument.load(res, "sir123").use { d ->
            assertEquals(4, d.encryption.version) // V4 = AES-128
            assertEquals(128, d.encryption.length)
        }
    }

    @Test
    fun strongOptionGivesAes256ThatRoundTrips() {
        val src = plainPdf("a.pdf", "Salom dunyo")
        val res = setPw(src, "a.pdf", "sir123", strong = true)
        PDDocument.load(res, "sir123").use { d ->
            assertEquals(5, d.encryption.version) // V5 = AES-256
            assertEquals(256, d.encryption.length)
        }
        assertEquals("Salomdunyo", textOf(res, "sir123"))
        for (bad in listOf("", "boshqa", "SIR123")) {
            try {
                PDDocument.load(res, bad).close()
                fail("«$bad» bilan oçilmasligi kerak")
            } catch (_: InvalidPasswordException) {
            }
        }
    }

    @Test
    fun strongPasswordCanBeRemovedAgain() {
        val locked = setPw(plainPdf("a.pdf", "Maxfiy matn"), "kitob.pdf", "sir123", strong = true)
        val f = PasswordOp.run(
            listOf(OpFile(locked, "kitob-parolli.pdf", "sir123")),
            PasswordParams(true),
            tmp.newFolder(),
            ctx(),
            sink,
        ).files.single()
        PDDocument.load(f).use { assertFalse(it.isEncrypted) }
        assertEquals("Maxfiymatn", textOf(f))
    }

    /** Namuna fayllar: CI artefakt qiladi, egasi ularni boşqa körgiçlarda (Sumatra, Chrome, Adobe, telefon) oçib körişi uçun. */
    @Test
    fun writeEncryptionSamples() {
        val out = File("build/ocr-samples").apply { mkdirs() }
        val src = plainPdf("namuna.pdf", "Parol: sinov")
        setPw(src, "aes128-sinov.pdf", "sinov").copyTo(File(out, "aes128-sinov.pdf"), overwrite = true)
        setPw(src, "aes256-sinov.pdf", "sinov", strong = true).copyTo(File(out, "aes256-sinov.pdf"), overwrite = true)
    }

    @Test
    fun emptyPasswordIsRejected() {
        val src = plainPdf("a.pdf", "x")
        try {
            PasswordOp.run(listOf(OpFile(src, "a.pdf")), PasswordParams(false, ""), tmp.newFolder(), ctx(), sink)
            fail("bö'ş parol qabul qilinmasligi kerak")
        } catch (e: OpFail.BadInput) {
            assertFalse(e.message.orEmpty().contains("sir"))
        }
    }

    @Test
    fun removePasswordGivesOpenableUnencryptedFile() {
        val locked = setPw(plainPdf("a.pdf", "Maxfiy matn"), "kitob.pdf", "sir123")
        val out = tmp.newFolder()
        val res = PasswordOp.run(
            listOf(OpFile(locked, "kitob-parolli.pdf", "sir123")),
            PasswordParams(true),
            out,
            ctx(),
            sink,
        )
        val f = res.files.single()
        assertEquals("kitob-parolli-parolsiz.pdf", f.name)
        PDDocument.load(f).use { assertFalse(it.isEncrypted) }
        assertEquals("Maxfiymatn", textOf(f))
    }

    @Test
    fun wrongPasswordOnRemoveIsReported() {
        val locked = setPw(plainPdf("a.pdf", "x"), "a.pdf", "sir123")
        try {
            PasswordOp.run(listOf(OpFile(locked, "a.pdf", "xato")), PasswordParams(true), tmp.newFolder(), ctx(), sink)
            fail("WrongPassword kutilgan")
        } catch (e: OpFail.WrongPassword) {
            assertFalse(e.message.orEmpty().contains("xato"))
        }
    }

    @Test
    fun missingPasswordOnRemoveNeedsPassword() {
        val locked = setPw(plainPdf("a.pdf", "x"), "a.pdf", "sir123")
        try {
            PasswordOp.run(listOf(OpFile(locked, "a.pdf")), PasswordParams(true), tmp.newFolder(), ctx(), sink)
            fail("NeedPassword kutilgan")
        } catch (_: OpFail.NeedPassword) {
        }
    }

    @Test
    fun removeOnUnencryptedFileFails() {
        val src = plainPdf("a.pdf", "x")
        try {
            PasswordOp.run(listOf(OpFile(src, "a.pdf")), PasswordParams(true), tmp.newFolder(), ctx(), sink)
            fail("BadInput kutilgan")
        } catch (_: OpFail.BadInput) {
        }
    }

    @Test
    fun changePasswordOfEncryptedInput() {
        val locked = setPw(plainPdf("a.pdf", "Eski parol"), "a.pdf", "eski1")
        val res = setPw(locked, "a.pdf", "yangi2", srcPw = "eski1")
        assertEquals("Eskiparol", textOf(res, "yangi2"))
        try {
            PDDocument.load(res, "eski1").close()
            fail("eski parol endi ishlamasligi kerak")
        } catch (_: InvalidPasswordException) {
        }
    }

    @Test
    fun toStringHidesPassword() {
        assertFalse(PasswordParams(false, "sir123").toString().contains("sir123"))
    }
}
