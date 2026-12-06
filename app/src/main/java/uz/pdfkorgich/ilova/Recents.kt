package uz.pdfkorgich.ilova

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Oçilganlar röyxatidagi bitta fayl. [id] — asl manzildan hosil qilingan kalit; [uri] — qayta oçiladigan manzil. */
data class Recent(val id: String, val uri: String, val name: String, val time: Long)

/**
 * Oçilgan fayllar tarixi. Ro'yxat SharedPreferences'da, kiçik rasmlar (birinçi sahifa) ichki papkada.
 * Fayl boşqa ilovadan vaqtinçalik ruxsat bilan kelgan bölsa (keyin oçib bölmaydi), uning nusxasi ham
 * ichki papkada saqlanadi (eng ko'pi bilan [MAX] ta, eng eskilari öçiriladi).
 */
class RecentStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("korgich", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "recent").apply { mkdirs() }

    fun list(): List<Recent> {
        val raw = prefs.getString("recent", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Recent(o.getString("id"), o.getString("uri"), o.getString("name"), o.getLong("time"))
            }
        }.getOrDefault(emptyList())
    }

    private fun save(items: List<Recent>) {
        val a = JSONArray()
        for (r in items) {
            a.put(JSONObject().put("id", r.id).put("uri", r.uri).put("name", r.name).put("time", r.time))
        }
        prefs.edit().putString("recent", a.toString()).apply()
    }

    private fun isOwnCopy(uri: Uri): Boolean =
        uri.scheme == "file" && uri.path?.let { File(it).parentFile?.absolutePath == dir.absolutePath } == true

    /** Ichki nusxadan qayta oçilsa, id özgarmaydi (tarixda ikkilanmasin). */
    fun idFor(uri: Uri): String = if (isOwnCopy(uri)) File(uri.path!!).nameWithoutExtension else sha1(uri.toString())

    fun thumbFile(id: String): File = File(dir, "$id.jpg")

    private fun copyFile(id: String): File = File(dir, "$id.pdf")

    /** Faylni keyin ham oça olamizmi: doimiy ruxsat bor yoki yöq. Yöq bölsa, [work] nusxasini saqlab, shu nusxa manzilini qaytaradi. */
    fun reopenTarget(uri: Uri, work: File): String {
        if (isOwnCopy(uri)) return uri.toString()
        val persisted = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        if (persisted) return uri.toString()
        val f = copyFile(idFor(uri))
        work.copyTo(f, overwrite = true)
        return Uri.fromFile(f).toString()
    }

    fun saveThumb(id: String, bmp: Bitmap) {
        thumbFile(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    /** [r] eng yuqoriga qo'yiladi (shu faylning eski yozuvi almaşadi). */
    fun add(r: Recent): List<Recent> {
        val items = (listOf(r) + list().filter { it.id != r.id }).toMutableList()
        while (items.size > MAX) deleteFiles(items.removeAt(items.lastIndex))
        save(items)
        return items
    }

    fun remove(id: String): List<Recent> {
        val items = list()
        items.filter { it.id == id }.forEach { deleteFiles(it) }
        val left = items.filter { it.id != id }
        save(left)
        return left
    }

    private fun deleteFiles(r: Recent) {
        thumbFile(r.id).delete()
        copyFile(r.id).delete()
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

    companion object {
        const val MAX = 24
    }
}
