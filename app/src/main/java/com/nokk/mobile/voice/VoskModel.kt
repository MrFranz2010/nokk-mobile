package com.nokk.mobile.voice

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Modello italiano piccolo di Vosk (~50 MB), scaricato una volta sola e
 * tenuto sul telefono: dopo il download la parola "hey nokk" funziona senza rete.
 */
object VoskModel {
    const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip"
    private const val DIR_NAME = "vosk-model-it"

    fun modelDir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    fun isInstalled(context: Context): Boolean {
        val dir = modelDir(context)
        return File(dir, "am/final.mdl").exists() && File(dir, "conf").exists()
    }

    /**
     * Scarica e scompatta il modello. [onProgress] riceve 0..100, oppure -1
     * in caso di errore. Restituisce vero se il modello è pronto.
     */
    suspend fun download(context: Context, onProgress: (Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        var connection: HttpURLConnection? = null
        try {
            val cache = File(app.cacheDir, "vosk-it.zip")
            connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            connection.connect()
            if (connection.responseCode !in 200..299) {
                withContext(Dispatchers.Main) { onProgress(-1) }
                return@withContext false
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                cache.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var sum = 0L
                    var lastPercent = -1
                    var lastProgressMs = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        sum += read
                        if (total > 0) {
                            val percent = (sum * 100 / total).toInt().coerceIn(0, 100)
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent && now - lastProgressMs >= 500L) {
                                lastPercent = percent
                                lastProgressMs = now
                                withContext(Dispatchers.Main) { onProgress(percent) }
                            }
                        }
                    }
                }
            }
            connection.disconnect()
            val temp = File(app.filesDir, "$DIR_NAME-unzip")
            temp.deleteRecursively()
            temp.mkdirs()
            unzip(cache, temp)
            cache.delete()
            val nested = temp.listFiles()?.firstOrNull { it.isDirectory }
            val source = if (nested != null && File(nested, "conf").exists()) nested else temp
            val destination = modelDir(app)
            destination.deleteRecursively()
            if (!source.renameTo(destination)) {
                source.copyRecursively(destination, overwrite = true)
                source.deleteRecursively()
            }
            if (nested != null) temp.deleteRecursively()
            withContext(Dispatchers.Main) { onProgress(100) }
            isInstalled(app)
        } catch (_: Exception) {
            withContext(Dispatchers.Main) { onProgress(-1) }
            false
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun unzip(zip: File, destination: File) {
        val root = destination.canonicalFile
        ZipInputStream(zip.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                val target = File(destination, entry.name).canonicalFile
                if (!target.path.startsWith(root.path + File.separator) && target != root) continue
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                input.closeEntry()
            }
        }
    }
}
