package uz.pdfkorgich.ilova.engine

import java.io.File
import java.util.zip.ZipFile

/** Oçilayotgan fayl turi. Avval mazmuniga (boş baytlar), keyin nomidagi kengaytmaga qarab aniqlanadi. */
enum class FileKind {
    Pdf, Image, Csv, Tsv, Text, Markdown, Xlsx, Ods,

    /** DOCX, PPTX, ODT kabi: qöllab-quvvatlanmaydi. */
    Office,

    /** Eski ikkilik (OLE2) XLS/DOC/PPT yoki parolli Office fayli. */
    Legacy,

    /** Aniqlanmadi: PDF dvigateliga beriladi (u xato xabarini körsatadi). */
    Unknown;

    companion object {
        private val TEXT_EXT = setOf(
            "txt", "log", "json", "xml", "ini", "cfg", "conf", "yml", "yaml", "srt", "vtt",
            "py", "kt", "java", "c", "cpp", "h", "hpp", "js", "ts", "css", "sh", "bat", "ps1", "sql", "ino",
        )

        fun detect(file: File, name: String, mime: String? = null): FileKind {
            val head = ByteArray(1024)
            val n = file.inputStream().use { input ->
                var read = 0
                while (read < head.size) {
                    val r = input.read(head, read, head.size - read)
                    if (r < 0) break
                    read += r
                }
                read
            }
            fun starts(vararg b: Int) = n >= b.size && b.indices.all { head[it] == b[it].toByte() }

            if (starts(0xFF, 0xD8) || starts(0x89, 'P'.code, 'N'.code, 'G'.code)) return Image
            if (starts(0xD0, 0xCF, 0x11, 0xE0)) return Legacy
            if (starts('P'.code, 'K'.code, 3, 4)) return zipKind(file)
            if (starts('%'.code, 'P'.code, 'D'.code, 'F'.code)) return Pdf

            val ext = name.substringAfterLast('.', "").lowercase()
            val utf16 = starts(0xFF, 0xFE) || starts(0xFE, 0xFF)
            val binary = !utf16 && (0 until n).any { head[it] == 0.toByte() }
            if (binary) return Unknown
            return when {
                ext == "csv" || mime == "text/csv" || mime == "text/comma-separated-values" -> Csv
                ext == "tsv" || ext == "tab" || mime == "text/tab-separated-values" -> Tsv
                ext == "md" || ext == "markdown" || mime == "text/markdown" -> Markdown
                ext in TEXT_EXT || mime?.startsWith("text/") == true -> Text
                else -> Unknown
            }
        }

        private fun zipKind(file: File): FileKind = try {
            ZipFile(file).use { zip ->
                val mimeEntry = zip.getEntry("mimetype")
                val odf = mimeEntry?.let { e -> zip.getInputStream(e).use { it.readNBytesCompat(100) }.decodeToString() }
                when {
                    zip.getEntry("xl/workbook.xml") != null -> Xlsx
                    odf?.startsWith("application/vnd.oasis.opendocument.spreadsheet") == true -> Ods
                    odf?.startsWith("application/vnd.oasis.opendocument") == true -> Office
                    zip.getEntry("word/document.xml") != null || zip.getEntry("ppt/presentation.xml") != null -> Office
                    else -> Unknown
                }
            }
        } catch (e: Exception) {
            Unknown
        }

        private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
            val buf = ByteArray(max)
            var read = 0
            while (read < max) {
                val r = read(buf, read, max - read)
                if (r < 0) break
                read += r
            }
            return buf.copyOf(read)
        }
    }
}
