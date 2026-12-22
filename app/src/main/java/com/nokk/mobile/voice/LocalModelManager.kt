package com.nokk.mobile.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LocalModelManager(private val context: Context) {
    private val dir = File(context.filesDir, "local_model")
    private val _modelFile = File(dir, "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task")

    val modelFile: File get() = _modelFile
    val defaultUrl: String =
        "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true"
    val sizeLabel: String = "~547 MB"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: LocalModelEngine? = null
    private var unloadRunnable: Runnable? = null
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var disabled: Boolean = false

    fun isDownloaded(): Boolean = _modelFile.exists() && _modelFile.length() > 0L

    fun delete() {
        unload()
        _modelFile.delete()
        File(dir, _modelFile.name + ".part").delete()
    }

    fun unload() {
        synchronized(this) { unloadLocked() }
    }

    private fun unloadLocked() {
        engine?.close()
        engine = null
        unloadRunnable?.let { mainHandler.removeCallbacks(it) }
        unloadRunnable = null
    }

    fun getEngine(): LocalModelEngine? {
        synchronized(this) { return getEngineLocked() }
    }

    private fun getEngineLocked(): LocalModelEngine? {
        if (disabled || !isDownloaded()) return null
        if (engine == null) {
            engine = MediaPipeLocalModelEngine(context, _modelFile)
            if (engine?.isAvailable() != true) {
                engine?.close()
                engine = null
            }
        }
        scheduleUnload()
        return engine
    }

    fun classify(question: String): LocalIntent? {
        return try {
            executor.submit(Callable<LocalIntent?> {
                synchronized(this) {
                    if (disabled) return@Callable null
                    val e = getEngineLocked() ?: return@Callable null
                    val result = e.classify(question)
                    scheduleUnload()
                    result
                }
            }).get()
        } catch (t: Throwable) {
            disabled = true
            synchronized(this) { unloadLocked() }
            null
        }
    }

    private fun scheduleUnload() {
        unloadRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { unload() }
        unloadRunnable = r
        mainHandler.postDelayed(r, 60_000L)
    }

    suspend fun download(
        url: String = defaultUrl,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, _modelFile.name + ".part")
            val client = OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Download non riuscito (codice ${response.code}).")
                val body = response.body ?: error("Risposta vuota.")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var read = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            if (total > 0L) onProgress((read * 100 / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            if (tmp.exists()) {
                if (_modelFile.exists()) _modelFile.delete()
                if (!tmp.renameTo(_modelFile)) error("Impossibile salvare il modello.")
            }
            if (!_modelFile.exists()) error("Modello non salvato.")
            _modelFile
        }
    }
}