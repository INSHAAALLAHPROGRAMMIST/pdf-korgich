package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.IOException

/** [maxWords] — ikkala fayldagi so'zlarning jami çegarasi; oşsa [OpFail.TooBig]. */
data class CompareParams(val maxWords: Int = CompareOp.MAX_WORDS)

/**
 * «Soliştiriş»: ikki PDF'ning matnini so'zma-so'z soliştiradi va farqni yangi PDF hisobotga yozadi.
 * Kiriş tartibi muhim: 1-element — eski, 2-element — yangi. Matn bir uzluksiz oqim sifatida soliştiriladi
 * (sahifa bölinişi özgarsa ham so'z farqi töğri çiqadi). Farq — Myers algoritmi (chiziqli xotira, bo'lib tashlab);
 * ish hajmi çegaradan oşsa, o'sha bö'lak «hammasi öçirildi + hammasi qö'şildi» deb olinadi (natija töğri, ammo
 * eng qisqa bölmasligi mumkin).
 */
object CompareOp : PdfOp<CompareParams> {

    const val MAX_WORDS = 200_000

    /** Bir bö'lakdagi farq qidirişining qadamlar çegarasi (xotira va vaqtni çegaralaydi). */
    private const val WORK_BUDGET = 80_000_000L

    internal const val EQ = 0
    internal const val DEL = 1
    internal const val INS = 2

    override fun run(
        inputs: List<OpFile>,
        params: CompareParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (inputs.size != 2) throw OpFail.BadInput("Ikki fayl kerak: eski va yangi")
        val oldF = inputs[0]
        val newF = inputs[1]
        outDir.mkdirs()

        val vocab = ArrayList<String>()
        val index = HashMap<String, Int>()
        val old = extract(oldF, ctx, vocab, index, 0, params.maxWords, progress) { d, t -> progress.step(d, t + 2) }
        val new = extract(newF, ctx, vocab, index, old.ids.size, params.maxWords, progress) { d, t ->
            progress.step(old.pageCount + d, old.pageCount + t + 2)
        }
        val total = old.pageCount + new.pageCount + 2
        progress.check()

        val a = old.ids.toArray()
        val b = new.ids.toArray()
        val script = WordDiff(a, b, progress, WORK_BUDGET).run()
        progress.step(total - 1, total)

        // 1-o'tish: sanoqlar
        var added = 0
        var removed = 0
        val changedGroups = HashSet<Int>()
        val byOld = b.isEmpty()
        val pagesA = old.pages.toArray()
        val pagesB = new.pages.toArray()
        walk(script, a, b, pagesA, pagesB, byOld) { kind, _, group ->
            if (kind == INS) added++
            if (kind == DEL) removed++
            if (kind != EQ) changedGroups.add(group)
        }
        val same = added == 0 && removed == 0
        val noText = a.isEmpty() && b.isEmpty()

        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(newF.label, "farq", "pdf"))
        var ok = false
        try {
            PDDocument().use { doc ->
                val font = ctx.font().use { PDType0Font.load(doc, it, true) }
                val w = ReportWriter(doc, font)
                try {
                    w.paragraph(listOf(Tok("Soliştiriş hisoboti", EQ)), 16f, 6f)
                    w.paragraph(listOf(Tok("Eski: ${oldF.label}", EQ)), 10f, 0f)
                    w.paragraph(listOf(Tok("Yangi: ${newF.label}", EQ)), 10f, 8f)
                    when {
                        noText -> {
                            w.paragraph(listOf(Tok("Skanerlangan fayl: matn yöq", EQ)), 12f, 4f)
                            w.paragraph(
                                listOf(Tok("Ikkala faylda ham matn qatlami yöq: soliştirib bölmaydi.", EQ)),
                                10f,
                                0f,
                            )
                        }
                        same -> w.paragraph(listOf(Tok("Fayllar matni bir xil", EQ)), 12f, 0f)
                        else -> {
                            w.paragraph(
                                listOf(
                                    Tok("$added so'z qö'şildi, $removed so'z öçirildi, ${changedGroups.size} sahifa özgardi", EQ),
                                ),
                                11f,
                                4f,
                            )
                            w.paragraph(
                                listOf(Tok("Belgilar:", EQ), Tok("qö'şilgan", INS), Tok("öçirilgan", DEL), Tok("özgarmagan", EQ)),
                                9f,
                                10f,
                            )
                            if (a.isEmpty() || b.isEmpty()) {
                                val who = if (a.isEmpty()) oldF.label else newF.label
                                w.paragraph(listOf(Tok("Skanerlangan fayl: matn yöq ($who)", EQ)), 10f, 8f)
                            }
                            writeGroups(w, script, vocab, a, b, pagesA, pagesB, byOld, changedGroups, progress)
                        }
                    }
                } finally {
                    w.close()
                }
                progress.check()
                OpFiles.save(doc, dst)
            }
            progress.step(total, total)
            ok = true
        } finally {
            if (!ok) dst.delete()
        }
        val note = when {
            noText -> "Skanerlangan fayl: matn yöq"
            same -> "Fayllar matni bir xil"
            else -> "+$added −$removed so'z"
        }
        return OpOutput(listOf(dst), note)
    }

    // ---------------------------------------------------------------- matnni olish

    private class Extracted(val ids: IntList, val pages: IntList, val pageCount: Int)

    /**
     * [f] ning har sahifasini matnga aylantirib, so'zlarga bö'ladi. So'zlar [vocab] da takrorsiz saqlanadi,
     * ketma-ketlik esa so'z raqamlari bilan. [before] — oldingi fayldagi so'zlar soni (umumiy çegara uçun).
     */
    private fun extract(
        f: OpFile,
        ctx: OpContext,
        vocab: ArrayList<String>,
        index: HashMap<String, Int>,
        before: Int,
        maxWords: Int,
        progress: ProgressSink,
        step: (Int, Int) -> Unit,
    ): Extracted {
        val ids = IntList()
        val pages = IntList()
        OpFiles.open(f, ctx.tmpDir).use { doc ->
            val n = doc.numberOfPages
            val stripper = PDFTextStripper()
            for (p in 1..n) {
                progress.check()
                val text = try {
                    stripper.startPage = p
                    stripper.endPage = p
                    stripper.getText(doc)
                } catch (e: IOException) {
                    throw OpFail.Broken(f.label)
                }
                tokenize(text, p - 1, ids, pages, vocab, index)
                if (before + ids.size > maxWords) {
                    throw OpFail.TooBig("Fayllar juda katta: ikkalasida jami ${spaced(maxWords)} so'zdan köp. Kiçikroq fayl tanlang.")
                }
                step(p, n)
            }
            return Extracted(ids, pages, n)
        }
    }

    private fun spaced(n: Int): String = n.toString().reversed().chunked(3).joinToString(" ").reversed()

    private fun isSpace(c: Char): Boolean = c.isWhitespace() || c == '﻿' || c == ' ' || c == ' '

    private fun tokenize(
        text: String,
        page: Int,
        ids: IntList,
        pages: IntList,
        vocab: ArrayList<String>,
        index: HashMap<String, Int>,
    ) {
        var i = 0
        val n = text.length
        while (i < n) {
            while (i < n && isSpace(text[i])) i++
            val start = i
            while (i < n && !isSpace(text[i])) i++
            if (i > start) {
                val w = text.substring(start, i)
                val id = index.getOrPut(w) {
                    vocab.add(w)
                    vocab.size - 1
                }
                ids.add(id)
                pages.add(page)
            }
        }
    }

    // ---------------------------------------------------------------- skript bo'ylab yürişi

    /**
     * Skript bo'ylab har so'zni [block] ga beradi: (tur, so'z raqami, guruh). Guruh — hisobotdagi sahifa:
     * yangi fayl sahifasi (öçirilgan so'z oxirgi körilgan yangi sahifaga tegişli); yangi faylda matn bölmasa ([byOld])
     * eski fayl sahifasi.
     */
    private fun walk(
        script: Script,
        a: IntArray,
        b: IntArray,
        pagesA: IntArray,
        pagesB: IntArray,
        byOld: Boolean,
        block: (Int, Int, Int) -> Unit,
    ) {
        var ia = 0
        var ib = 0
        var curNew = 0
        for (r in 0 until script.kinds.size) {
            val kind = script.kinds[r]
            val n = script.counts[r]
            for (k in 0 until n) {
                when (kind) {
                    EQ -> {
                        curNew = pagesB[ib]
                        block(EQ, b[ib], if (byOld) pagesA[ia] else curNew)
                        ia++
                        ib++
                    }
                    DEL -> {
                        block(DEL, a[ia], if (byOld) pagesA[ia] else curNew)
                        ia++
                    }
                    else -> {
                        curNew = pagesB[ib]
                        block(INS, b[ib], curNew)
                        ib++
                    }
                }
            }
        }
    }

    /** Farq bor guruhlarning (sahifalarning) matnini hisobotga yozadi. */
    private fun writeGroups(
        w: ReportWriter,
        script: Script,
        vocab: ArrayList<String>,
        a: IntArray,
        b: IntArray,
        pagesA: IntArray,
        pagesB: IntArray,
        byOld: Boolean,
        changed: Set<Int>,
        progress: ProgressSink,
    ) {
        var group = -1
        var tokens = ArrayList<Tok>()
        fun flush() {
            if (group >= 0 && group in changed) {
                w.paragraph(listOf(Tok("${group + 1}-sahifa (${if (byOld) "eski" else "yangi"})", EQ)), 12f, 2f, gapBefore = 10f)
                w.paragraph(tokens, 10f, 0f)
            }
            tokens = ArrayList()
        }
        walk(script, a, b, pagesA, pagesB, byOld) { kind, id, g ->
            if (g != group) {
                flush()
                progress.check()
                group = g
            }
            if (group in changed) tokens.add(Tok(vocab[id], kind))
        }
        flush()
    }

    // ---------------------------------------------------------------- hisobotni yozish

    internal class Tok(val text: String, val kind: Int)

    /** A4 sahifalarga so'zlarni qatorlarga bö'lib joylaydi; qö'şilgan — yaşil fon, öçirilgan — qizil fon + çizilgan. */
    private class ReportWriter(private val doc: PDDocument, private val font: PDFont) {
        private val pageBox = PDRectangle.A4
        private val margin = 40f
        private val maxW = pageBox.width - 2 * margin
        private var cs: PDPageContentStream? = null
        private var y = 0f
        private val cleaned = HashMap<String, String>()
        private val unitWidths = HashMap<String, Float>()

        private class Item(val text: String, val kind: Int, val x: Float, val w: Float)

        private fun unit(s: String): Float = unitWidths.getOrPut(s) { font.getStringWidth(s) / 1000f }

        private fun clean(raw: String): String = cleaned.getOrPut(raw) { MarkSupport.clean(font, raw) }

        private fun newPage() {
            cs?.close()
            val p = PDPage(pageBox)
            doc.addPage(p)
            cs = PDPageContentStream(doc, p)
            y = pageBox.height - margin
        }

        fun close() {
            cs?.close()
            cs = null
        }

        /** [tokens] ni bir abzats qilib yozadi; abzatsdan keyin [gapAfter], oldin [gapBefore] oraliq. */
        fun paragraph(tokens: List<Tok>, size: Float, gapAfter: Float, gapBefore: Float = 0f) {
            if (tokens.isEmpty()) return
            if (cs == null) newPage() else y -= gapBefore
            val space = unit(" ") * size
            val line = ArrayList<Item>()
            var x = margin
            for (t in tokens) {
                val text = clean(t.text)
                if (text.isEmpty()) continue
                for (piece in pieces(text, size)) {
                    val pw = unit(piece) * size
                    if (line.isNotEmpty() && x + space + pw > margin + maxW) {
                        flushLine(line, size, space)
                        x = margin
                    }
                    val px = if (line.isEmpty()) margin else x + space
                    line.add(Item(piece, t.kind, px, pw))
                    x = px + pw
                }
            }
            if (line.isNotEmpty()) flushLine(line, size, space)
            y -= gapAfter
        }

        /** Satrga siğmaydigan uzun so'zni bö'laklarga ajratadi. */
        private fun pieces(text: String, size: Float): List<String> {
            if (unit(text) * size <= maxW) return listOf(text)
            val out = ArrayList<String>()
            val sb = StringBuilder()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val ch = String(Character.toChars(cp))
                if (sb.isNotEmpty() && unit(sb.toString() + ch) * size > maxW) {
                    out.add(sb.toString())
                    sb.setLength(0)
                }
                sb.append(ch)
                i += Character.charCount(cp)
            }
            if (sb.isNotEmpty()) out.add(sb.toString())
            return out
        }

        private fun flushLine(line: ArrayList<Item>, size: Float, space: Float) {
            val lead = size * 1.4f
            if (cs == null || y - lead < margin) newPage()
            val stream = cs!!
            val base = y - size
            // fon va çizilgan çiziq
            for ((i, it) in line.withIndex()) {
                if (it.kind == EQ) continue
                val joinNext = i + 1 < line.size && line[i + 1].kind == it.kind
                val bw = if (joinNext) it.w + space else it.w
                if (it.kind == INS) stream.setNonStrokingColor(200, 235, 200) else stream.setNonStrokingColor(245, 200, 200)
                stream.addRect(it.x, base - size * 0.25f, bw, size * 1.25f)
                stream.fill()
                if (it.kind == DEL) {
                    stream.setNonStrokingColor(150, 0, 0)
                    stream.addRect(it.x, base + size * 0.28f, bw, 0.7f)
                    stream.fill()
                }
            }
            for (it in line) {
                when (it.kind) {
                    INS -> stream.setNonStrokingColor(0, 90, 0)
                    DEL -> stream.setNonStrokingColor(150, 0, 0)
                    else -> stream.setNonStrokingColor(0, 0, 0)
                }
                stream.beginText()
                stream.setFont(font, size)
                stream.setTextMatrix(Matrix.getTranslateInstance(it.x, base))
                stream.showText(it.text)
                stream.endText()
            }
            line.clear()
            y -= lead
        }
    }
}

/** Ösuvçi Int royxati (boxing'siz). */
internal class IntList {
    private var data = IntArray(256)
    var size = 0
        private set

    fun add(v: Int) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
    }

    operator fun get(i: Int): Int = data[i]

    operator fun set(i: Int, v: Int) {
        data[i] = v
    }

    fun toArray(): IntArray = data.copyOf(size)
}

/** Tahrir skripti: [kinds] (EQ/DEL/INS) va har biri uçun ketma-ket so'zlar soni [counts]. */
internal class Script(val kinds: IntList, val counts: IntList)

/**
 * Myers O(ND) farqi, chiziqli xotirada ("middle snake" bilan ikkiga bö'lib). Birinçi/oxirgi umumiy so'zlar
 * olib taşlanadi; ish hajmi [budget] dan oşsa, bö'lak «hammasi öçirildi, hammasi qö'şildi» deb olinadi.
 */
internal class WordDiff(
    private val a: IntArray,
    private val b: IntArray,
    private val progress: ProgressSink,
    private val budget: Long,
) {
    private val kinds = IntList()
    private val counts = IntList()
    private var work = 0L

    fun run(): Script {
        diff(0, a.size, 0, b.size)
        return Script(kinds, counts)
    }

    private fun emit(kind: Int, n: Int) {
        if (n <= 0) return
        val last = kinds.size - 1
        if (last >= 0 && kinds[last] == kind) {
            counts[last] = counts[last] + n
        } else {
            kinds.add(kind)
            counts.add(n)
        }
    }

    private fun diff(a0: Int, a1: Int, b0: Int, b1: Int) {
        progress.check()
        var s = a0
        var t = b0
        var e = a1
        var f = b1
        while (s < e && t < f && a[s] == b[t]) {
            s++
            t++
        }
        emit(CompareOp.EQ, s - a0)
        while (e > s && f > t && a[e - 1] == b[f - 1]) {
            e--
            f--
        }
        val suffix = a1 - e
        if (s == e) {
            emit(CompareOp.INS, f - t)
        } else if (t == f) {
            emit(CompareOp.DEL, e - s)
        } else {
            val split = bisect(s, e, t, f)
            val n = e - s
            val m = f - t
            if (split == null || (split[0] == 0 && split[1] == 0) || (split[0] == n && split[1] == m)) {
                emit(CompareOp.DEL, n)
                emit(CompareOp.INS, m)
            } else {
                diff(s, s + split[0], t, t + split[1])
                diff(s + split[0], e, t + split[1], f)
            }
        }
        emit(CompareOp.EQ, suffix)
    }

    /** [s,e) va [t,f) bö'laklari uçun «middle snake» bö'lish nuqtasi (x, y) yoki `null`. */
    private fun bisect(s: Int, e: Int, t: Int, f: Int): IntArray? {
        val n = e - s
        val m = f - t
        val maxD = (n + m + 1) / 2
        val off = maxD
        val vlen = 2 * maxD + 2
        val v1 = IntArray(vlen) { -1 }
        val v2 = IntArray(vlen) { -1 }
        v1[off + 1] = 0
        v2[off + 1] = 0
        val delta = n - m
        val front = delta % 2 != 0
        var k1start = 0
        var k1end = 0
        var k2start = 0
        var k2end = 0
        for (d in 0 until maxD) {
            progress.check()
            if (work > budget) return null

            var k1 = -d + k1start
            while (k1 <= d - k1end) {
                val k1Off = off + k1
                var x1 = if (k1 == -d || (k1 != d && v1[k1Off - 1] < v1[k1Off + 1])) v1[k1Off + 1] else v1[k1Off - 1] + 1
                var y1 = x1 - k1
                val from1 = x1
                while (x1 < n && y1 < m && a[s + x1] == b[t + y1]) {
                    x1++
                    y1++
                }
                work += 1 + (x1 - from1)
                v1[k1Off] = x1
                if (x1 > n) {
                    k1end += 2
                } else if (y1 > m) {
                    k1start += 2
                } else if (front) {
                    val k2Off = off + delta - k1
                    if (k2Off in 0 until vlen && v2[k2Off] != -1) {
                        val x2 = n - v2[k2Off]
                        if (x1 >= x2) return intArrayOf(x1, y1)
                    }
                }
                k1 += 2
            }

            var k2 = -d + k2start
            while (k2 <= d - k2end) {
                val k2Off = off + k2
                var x2 = if (k2 == -d || (k2 != d && v2[k2Off - 1] < v2[k2Off + 1])) v2[k2Off + 1] else v2[k2Off - 1] + 1
                var y2 = x2 - k2
                val from2 = x2
                while (x2 < n && y2 < m && a[e - x2 - 1] == b[f - y2 - 1]) {
                    x2++
                    y2++
                }
                work += 1 + (x2 - from2)
                v2[k2Off] = x2
                if (x2 > n) {
                    k2end += 2
                } else if (y2 > m) {
                    k2start += 2
                } else if (!front) {
                    val k1Off = off + delta - k2
                    if (k1Off in 0 until vlen && v1[k1Off] != -1) {
                        val x1 = v1[k1Off]
                        val y1 = off + x1 - k1Off
                        if (x1 >= n - x2) return intArrayOf(x1, y1)
                    }
                }
                k2 += 2
            }
        }
        return null
    }
}
