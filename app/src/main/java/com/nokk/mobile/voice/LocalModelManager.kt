package com.nokk.mobile.voice

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

class LocalModelManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "local_model")
    private val _modelFile = File(dir, MODEL_NAME)

    val modelFile: File get() = _modelFile
    val defaultUrl: String = DEFAULT_URL
    val sizeLabel: String = "~547 MB"

    @Volatile private var disabled: Boolean = false
    private var serviceMessenger: Messenger? = null
    private val connectLatch = CountDownLatch(1)
    private var pendingLatch: CountDownLatch? = null
    private var bindStarted = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            serviceMessenger = binder?.let { Messenger(it) }
            connectLatch.countDown()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceMessenger = null
            disabled = true
            pendingLatch?.countDown()
        }
    }

    fun isDownloaded(): Boolean = _modelFile.exists() && _modelFile.length() > 0L

    fun delete() {
        unload()
        _modelFile.delete()
        File(dir, _modelFile.name + ".part").delete()
        File(dir, "download_status").delete()
    }

    fun unload() {
    }

    fun classify(question: String): LocalIntent? {
        if (disabled || !isDownloaded()) return null
        if (!ensureBound()) {
            disabled = true
            return null
        }
        val messenger = serviceMessenger ?: run {
            disabled = true
            return null
        }
        val latch = CountDownLatch(1)
        pendingLatch = latch
        var result: LocalIntent? = null
        var failed = false
        val replyHandler = Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == LocalModelService.MSG_RESULT) {
                val ordinal = msg.data?.getInt(LocalModelService.EXTRA_INTENT, -1) ?: -1
                result = if (ordinal in LocalIntent.values().indices) LocalIntent.values()[ordinal] else null
            } else {
                failed = true
            }
            latch.countDown()
            true
        }
        val replyMessenger = Messenger(replyHandler)
        val request = Message.obtain(null, LocalModelService.MSG_CLASSIFY).apply {
            data = Bundle().apply { putString(LocalModelService.EXTRA_QUESTION, question) }
            replyTo = replyMessenger
        }
        return try {
            messenger.send(request)
            val ok = latch.await(15, TimeUnit.SECONDS)
            pendingLatch = null
            if (!ok || failed || disabled) {
                disabled = true
                null
            } else {
                result
            }
        } catch (t: Throwable) {
            pendingLatch = null
            disabled = true
            null
        }
    }

    private fun ensureBound(): Boolean {
        if (serviceMessenger != null) return true
        synchronized(this) {
            if (serviceMessenger != null) return true
            if (disabled) return false
            if (!bindStarted) {
                bindStarted = true
                val intent = Intent(appContext, LocalModelService::class.java)
                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }
        }
        return try {
            connectLatch.await(10, TimeUnit.SECONDS) && serviceMessenger != null
        } catch (_: InterruptedException) {
            false
        }
    }

    suspend fun download(
        url: String = defaultUrl,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val statusFile = File(dir, "download_status")
            statusFile.delete()
            val started = try {
                LocalModelDownloadService.start(appContext, url)
                true
            } catch (t: Throwable) {
                false
            }
            if (!started) {
                return@runCatching inProcessDownload(url, onProgress)
            }
            var last = -1
            var waited = 0
            while (true) {
                delay(500)
                waited += 500
                if (waited > 7_200_000) error("Download troppo lungo o bloccato.")
                if (!statusFile.exists()) continue
                val parts = statusFile.readText().split("|", limit = 3)
                val state = parts.getOrNull(0) ?: "running"
                val progress = parts.getOrNull(1)?.toIntOrNull() ?: -1
                val err = parts.getOrNull(2)
                if (progress >= 0 && progress != last) {
                    last = progress
                    onProgress(progress)
                }
                when (state) {
                    "done" -> {
                        if (!_modelFile.exists()) error("Modello non salvato.")
                        return@runCatching _modelFile
                    }
                    "error" -> error(err?.ifBlank { null } ?: "Download non riuscito.")
                }
            }
            @Suppress("UNREACHABLE_CODE")
            _modelFile
        }
    }

    private fun inProcessDownload(url: String, onProgress: (Int) -> Unit): File {
        val tmp = File(dir, _modelFile.name + ".part")
        dir.mkdirs()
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
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var lastPercent = -1
                    var lastProgressMs = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0L) {
                            val percent = (read * 100 / total).toInt().coerceIn(0, 100)
                            val now = System.currentTimeMillis()
                            if (percent != lastPercent && now - lastProgressMs >= 500L) {
                                lastPercent = percent
                                lastProgressMs = now
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        }
        if (tmp.exists()) {
            if (_modelFile.exists()) _modelFile.delete()
            if (!tmp.renameTo(_modelFile)) error("Impossibile salvare il modello.")
        }
        if (!_modelFile.exists()) error("Modello non salvato.")
        return _modelFile
    }

    companion object {
        const val MODEL_NAME = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        const val DEFAULT_URL =
            "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true"
    }
}
