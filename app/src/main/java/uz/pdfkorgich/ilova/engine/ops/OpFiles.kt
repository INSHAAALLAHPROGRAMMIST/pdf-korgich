package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Asboblarning fayl xo'jaligi. Hammasi [root] ostida: kirişlar `in`, PdfBox vaqtinçalik fayllari `tmp`,
 * natijalar `out`. Asl (foydalanuvçi) fayllarga hiç qaçon tegilmaydi.
 */
class OpFiles(val root: File) {
    val inDir: File get() = File(root, "in").apply { mkdirs() }
    val tmpDir: File get() = File(root, "tmp").apply { mkdirs() }
    val outDir: File get() = File(root, "out").apply { mkdirs() }

    /** Hamma narsani öçiradi (ilova boşlanganda, yangi asbob boşlanganda, natija yopilganda). */
    fun cleanAll() {
        root.deleteRecursively()
    }

    fun cleanOut() {
        outDir.deleteRecursively()
    }

    fun cleanTmp() {
        tmpDir.deleteRecursively()
    }

    /** Kiriş papkasida bo'ş fayl: nomlar to'qnaşmasin deb tartib raqami bilan. */
    fun newInFile(index: Int, label: String): File = File(inDir, "%03d-%s".format(index, safeName(label)))

    companion object {
        /**
         * PDF'ni vaqtinçalik fayl rejimida oçadi: katta fayllarda xotira yetmasligining oldini oladi
         * (PdfBox standart rejimda hamma oqimni xotirada ushlaydi). Parolsiz fayl uçun [password] bö'ş.
         */
        fun loadDoc(file: File, password: String?, tmpDir: File): PDDocument {
            tmpDir.mkdirs()
            val mem = MemoryUsageSetting.setupTempFileOnly().setTempDir(tmpDir)
            return PDDocument.load(file, password ?: "", mem)
        }

        /**
         * [f] ni oçadi va xatolarni [OpFail] ga aylantiradi (parol kerak, parol noto'ğri, buzilgan).
         * Hamma asbob hujjatni şu orqali oçadi.
         */
        fun open(f: OpFile, tmpDir: File): PDDocument = try {
            loadDoc(f.file, f.password, tmpDir)
        } catch (e: InvalidPasswordException) {
            throw if (f.password.isNullOrEmpty()) OpFail.NeedPassword(f.label) else OpFail.WrongPassword(f.label)
        } catch (e: IOException) {
            throw OpFail.Broken(f.label)
        }

        /**
         * Hujjatni [dst] ga yozadi. Kiriş parolli bölgan bölsa ham natija parolsiz bölishi uçun himoya olib taşlanadi
         * (parol qö'yişni faqat «Parol» asbobi qiladi).
         */
        fun save(doc: PDDocument, dst: File) {
            doc.isAllSecurityToBeRemoved = true
            doc.save(dst)
        }

        /** Fayl nomidan xavfli belgilar olib taşlanadi; bö'ş qolsa «hujjat». */
        fun safeName(label: String): String {
            val cleaned = label.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.')
            return cleaned.take(80).ifBlank { "hujjat" }
        }

        /** «nom.pdf» + «-birlaşgan» + «pdf» → «nom-birlaşgan.pdf». */
        fun outName(label: String, suffix: String, ext: String): String {
            val base = safeName(label).substringBeforeLast('.', safeName(label)).ifBlank { "hujjat" }
            val tail = if (suffix.isBlank()) "" else "-$suffix"
            return "$base$tail.$ext"
        }

        /** Berilgan nom band bölsa, «nom (2).ext» deb tanlaydi. */
        fun uniqueIn(dir: File, name: String): File {
            var f = File(dir, name)
            if (!f.exists()) return f
            val stem = name.substringBeforeLast('.', name)
            val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
            var n = 2
            while (true) {
                f = File(dir, "$stem ($n)$ext")
                if (!f.exists()) return f
                n++
            }
        }

        /** [files] ni bitta ZIP'ga yiğadi (ko'p fayl natijasini bitta joyga saqlaş uçun). */
        fun zip(files: List<File>, dst: File) {
            ZipOutputStream(dst.outputStream().buffered()).use { zip ->
                val used = HashSet<String>()
                for (f in files) {
                    var entryName = f.name
                    var n = 2
                    while (!used.add(entryName)) {
                        val stem = f.name.substringBeforeLast('.', f.name)
                        val ext = if (f.name.contains('.')) "." + f.name.substringAfterLast('.') else ""
                        entryName = "$stem ($n)$ext"
                        n++
                    }
                    zip.putNextEntry(ZipEntry(entryName))
                    f.inputStream().use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                }
            }
        }
    }
}
