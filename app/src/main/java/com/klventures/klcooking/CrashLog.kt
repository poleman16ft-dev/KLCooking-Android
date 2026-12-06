package com.klventures.klcooking

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves the error text if the app ever closes unexpectedly, so the next launch can show it and the person can send it
 * to be fixed. Nothing is uploaded anywhere.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private val notes = ArrayDeque<String>()

    fun note(s: String) { synchronized(notes) { notes.addLast(s.take(300)); while (notes.size > 10) notes.removeFirst() } }

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val recent = synchronized(notes) { notes.joinToString("\n") }
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "KL Cooking ${BuildConfig.VERSION_NAME} crash at $stamp\n" +
                    "Android ${android.os.Build.VERSION.SDK_INT}, ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                    "Thread: ${t.name}\n\n" + sw.toString().take(4000) +
                    (if (recent.isNotEmpty()) "\nRecent notes:\n$recent" else "")
                File(app.filesDir, FILE).writeText(text)
            } catch (_: Throwable) {}
            old?.uncaughtException(t, e)
        }
    }

    fun read(ctx: Context): String? = try {
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    } catch (_: Exception) { null }

    fun clear(ctx: Context) { try { File(ctx.filesDir, FILE).delete() } catch (_: Exception) {} }
}
