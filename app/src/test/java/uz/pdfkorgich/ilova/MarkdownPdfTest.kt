package uz.pdfkorgich.ilova

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uz.pdfkorgich.ilova.engine.FileKind
import uz.pdfkorgich.ilova.engine.MarkdownPdf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarkdownPdfTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun rendersTextWithoutMarkupAndKeepsLinks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        val src = tmp.newFile("a.md")
        src.writeText(
            "# Sarlavha\n\n**qalin** o'zbek shahri, [sayt](https://example.com)\n\n- [ ] band\n\n> iqtibos\n\n" +
                "```\nprint(\"ş\")\n```\n\n| Nom | Qiymat |\n|---|---|\n| Alfa | 1 |\n\n" + "uzun xatboshi. ".repeat(900),
        )
        assertEquals(FileKind.Markdown, FileKind.detect(src, "a.md"))

        val dst = tmp.newFile("a.pdf")
        MarkdownPdf.convert(src, dst) { context.assets.open("fonts/NotoSans-Regular.ttf") }

        PDDocument.load(dst).use { doc ->
            val text = PDFTextStripper().getText(doc)
            for (word in listOf("Sarlavha", "qalin", "sayt", "band", "iqtibos", "print", "Alfa", "xatboshi")) {
                assertTrue(word, text.contains(word))
            }
            for (mark in listOf("**", "](", "# Sarlavha", "|---")) assertFalse(mark, text.contains(mark))
            assertTrue(doc.numberOfPages > 1)
            val link = doc.getPage(0).annotations.filterIsInstance<PDAnnotationLink>().single()
            assertEquals("https://example.com", (link.action as PDActionURI).uri)
        }
    }
}
