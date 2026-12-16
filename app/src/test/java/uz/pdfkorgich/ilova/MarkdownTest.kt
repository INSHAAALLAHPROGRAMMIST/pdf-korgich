package uz.pdfkorgich.ilova

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.pdfkorgich.ilova.engine.Block
import uz.pdfkorgich.ilova.engine.Markdown
import uz.pdfkorgich.ilova.engine.MarkdownPdf
import uz.pdfkorgich.ilova.engine.Span

class MarkdownTest {
    private fun inline(s: String) = Markdown.inline(s)

    @Test
    fun inlineStylesAndLinks() {
        assertEquals(
            listOf(Span("a "), Span("qalin", bold = true), Span(" va "), Span("qiya", italic = true), Span(" "), Span("x*y", code = true)),
            inline("a **qalin** va *qiya* `x*y`"),
        )
        assertEquals(listOf(Span("sayt", link = "https://example.com")), inline("[sayt](https://example.com)"))
        // ichki havola bosilmaydi, matni qoladi
        assertEquals(listOf(Span("pastga")), inline("[pastga](#jadval)"))
        assertEquals(listOf(Span("o'chir", strike = true)), inline("~~o'chir~~"))
    }

    @Test
    fun underscoresAndStarsInsidePlainTextStay() {
        assertEquals(listOf(Span("fayl_nomi_bor va 2 * 3 * 4")), inline("fayl_nomi_bor va 2 * 3 * 4"))
        assertEquals(listOf(Span("**yopilmagan")), inline("**yopilmagan"))
    }

    @Test
    fun blocksAreRecognised() {
        val blocks = Markdown.parse(
            "# Bosh\n\nbirinchi\nqator\n\n- bir\n  - ichki\n1. raqam\n- [x] tayyor\n\n> iqtibos\n\n```py\n# izoh\n```\n\n---\n\n| A | B |\n|:--|--:|\n| 1 | 2 |\n",
        )
        assertEquals(Block.Heading(1, listOf(Span("Bosh"))), blocks[0])
        assertEquals(Block.Paragraph(listOf(Span("birinchi qator"))), blocks[1])
        assertEquals(Block.Item(0, "•", null, listOf(Span("bir"))), blocks[2])
        assertEquals(Block.Item(1, "•", null, listOf(Span("ichki"))), blocks[3])
        assertEquals(Block.Item(0, "1.", null, listOf(Span("raqam"))), blocks[4])
        assertEquals(Block.Item(0, "•", true, listOf(Span("tayyor"))), blocks[5])
        assertEquals(Block.Quote(listOf(Block.Paragraph(listOf(Span("iqtibos"))))), blocks[6])
        assertEquals(Block.Code(listOf("# izoh")), blocks[7])
        assertEquals(Block.Rule, blocks[8])
        val table = blocks[9] as Block.Table
        assertEquals(listOf(-1, 1), table.align)
        assertEquals(listOf(Span("2")), table.rows[1][1])
    }

    @Test
    fun yearAtLineStartIsNotAList() {
        assertEquals(1, Markdown.parse("Bu voqea\n1984. yilda bo'lgan").size)
    }

    // har belgi eni 1
    private fun wrap(spans: List<Span>, max: Float) = MarkdownPdf.wrapSpans(spans, max) { it.text.length.toFloat() }

    @Test
    fun wrapsStyledWords() {
        assertEquals(
            listOf(listOf(Span("bir")), listOf(Span("ik"), Span("ki", bold = true))),
            wrap(listOf(Span("bir ik"), Span("ki", bold = true)), 6f),
        )
        assertEquals(listOf(listOf(Span("abcd")), listOf(Span("ef"))), wrap(listOf(Span("abcdef")), 4f))
        assertEquals(listOf(listOf(Span("a")), listOf(Span("b"))), wrap(listOf(Span("a\nb")), 9f))
    }

    @Test
    fun wideColumnsShareTheRest() {
        assertEquals(listOf(10f, 45f, 45f), MarkdownPdf.columns(listOf(10f, 80f, 90f), 100f))
    }
}
