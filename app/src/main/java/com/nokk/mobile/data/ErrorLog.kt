package com.nokk.mobile.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ErrorLog {
    private fun file(context: Context): File = File(context.filesDir, "error_log.txt")

    fun log(context: Context, tag: String, throwable: Throwable? = null, message: String? = null) {
        runCatching {
            val f = file(context)
            val line = buildString {
                append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ITALY).format(Date()))
                append(" [")
                append(tag)
                append("] ")
                if (!message.isNullOrBlank()) append(message)
                if (throwable != null) {
                    append("\n")
                    append(throwable.stackTraceToString())
                }
                append("\n")
            }
            f.appendText(line)
            // Limita la dimensione del log.
            if (f.length() > 512 * 1024) {
                val text = f.readText()
                f.writeText(text.takeLast(256 * 1024))
            }
        }
    }

    fun read(context: Context): String = runCatching { file(context).readText() }.getOrDefault("")

    fun clear(context: Context) = runCatching { file(context).delete() }

    fun fileForShare(context: Context): File = file(context).apply { if (!exists()) createNewFile() }
}
