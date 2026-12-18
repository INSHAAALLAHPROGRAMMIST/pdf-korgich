package uz.pdfkorgich.ilova

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        val file = File(filesDir, CRASH_FILE)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                file.writeText("Oqim: ${thread.name}\n$sw".take(6000))
            }
            old?.uncaughtException(thread, error)
        }
    }

    companion object {
        const val CRASH_FILE = "oxirgi-xato.txt"
    }
}
