package uz.pdfkorgich.ilova

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.ops.OpFiles
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Before
    fun init() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun safeNameRemovesForbiddenCharacters() {
        assertEquals("a_b_c.pdf", OpFiles.safeName("a/b:c.pdf"))
        assertEquals("hujjat", OpFiles.safeName("   "))
        assertEquals("hujjat", OpFiles.safeName("..."))
        assertTrue(OpFiles.safeName("x".repeat(300)).length <= 80)
    }

    @Test
    fun outNameInsertsSuffixBeforeExtension() {
        assertEquals("kitob-birlaşgan.pdf", OpFiles.outName("kitob.pdf", "birlaşgan", "pdf"))
        assertEquals("kitob.pdf", OpFiles.outName("kitob.pdf", "", "pdf"))
        assertEquals("kitob-1.png", OpFiles.outName("kitob.pdf", "1", "png"))
    }

    @Test
    fun uniqueInAvoidsExistingNames() {
        val dir = tmp.newFolder("out")
        File(dir, "a.pdf").writeText("x")
        File(dir, "a (2).pdf").writeText("x")
        assertEquals("a (3).pdf", OpFiles.uniqueIn(dir, "a.pdf").name)
        assertEquals("b.pdf", OpFiles.uniqueIn(dir, "b.pdf").name)
    }

    @Test
    fun zipKeepsAllFilesAndRenamesDuplicates() {
        val a = tmp.newFolder("a").let { File(it, "x.txt").apply { writeText("bir") } }
        val b = tmp.newFolder("b").let { File(it, "x.txt").apply { writeText("ikki") } }
        val zip = File(tmp.root, "out.zip")
        OpFiles.zip(listOf(a, b), zip)
        val seen = LinkedHashMap<String, String>()
        ZipInputStream(zip.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                seen[e.name] = z.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertEquals(listOf("x.txt", "x (2).txt"), seen.keys.toList())
        assertEquals("bir", seen["x.txt"])
        assertEquals("ikki", seen["x (2).txt"])
    }

    @Test
    fun loadDocOpensPdfInTempFileMode() {
        val src = tmp.newFile("src.pdf")
        PDDocument().use { d ->
            repeat(3) { d.addPage(PDPage(PDRectangle(300f, 400f))) }
            d.save(src)
        }
        val tmpDir = File(tmp.root, "pdfbox-tmp")
        OpFiles.loadDoc(src, null, tmpDir).use { d ->
            assertEquals(3, d.numberOfPages)
        }
        assertTrue(tmpDir.isDirectory)
    }

    @Test
    fun cleanAllRemovesEverything() {
        val files = OpFiles(File(tmp.root, "tools"))
        File(files.inDir, "a").writeText("1")
        File(files.outDir, "b").writeText("2")
        File(files.tmpDir, "c").writeText("3")
        files.cleanOut()
        assertFalse(File(files.root, "out").exists())
        assertTrue(File(files.inDir, "a").exists())
        files.cleanAll()
        assertFalse(files.root.exists())
    }
}
