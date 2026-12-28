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
import com.nokk.mobile.data.ErrorLog
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

class LocalModelManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "local_model")
    private val _modelFile = File(dir, MODEL_NAME)

    val modelFile: File get() = _modelFile

    init {
        // Rimuove il vecchio modello Qwen se presente: non è più supportato.
        runCatching {
            File(dir, "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task").delete()
            File(dir, "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task.part").delete()
        }
    }
    val defaultUrl: String = DEFAULT_URL
    val sizeLabel: String = "~304 MB"

    @Volatile private var hasLoaded: Boolean = false
    @Volatile private var validityKey: Long = Long.MIN_VALUE
    @Volatile private var validityCached: Boolean = false
    @Volatile private var validityChecked: Boolean = false
    private var serviceMessenger: Messenger? = null
    @Volatile private var connectLatch: CountDownLatch? = null
    private var pendingLatch: CountDownLatch? = null
    private var bindStarted = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            serviceMessenger = binder?.let { Messenger(it) }
            connectLatch?.countDown()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceMessenger = null
            bindStarted = false
            hasLoaded = false
            connectLatch?.countDown()
            pendingLatch?.countDown()
            ErrorLog.log(appContext, "LocalModel", null, "processo :llm disconnesso o in crash")
        }
    }

    /** Scollega il servizio :llm per forzare un rebind e il ricaricamento del motore. */
    fun reset() {
        try {
            appContext.unbindService(connection)
        } catch (_: Throwable) {
        }
        serviceMessenger = null
        bindStarted = false
        hasLoaded = false
        connectLatch = null
    }

    fun isDownloaded(): Boolean = _modelFile.exists() && _modelFile.length() == EXPECTED_SIZE_BYTES

    /** Verifica che il file scaricato abbia nome, dimensione e hash attesi. */
    fun verify(): Boolean = verifyFile()
    fun verifyFile(): Boolean {
        if (!_modelFile.exists()) {
            validityChecked = true
            validityKey = Long.MIN_VALUE
            validityCached = false
            return false
        }
        val key = _modelFile.length() * 31L + _modelFile.lastModified()
        if (validityChecked && validityKey == key) return validityCached
        if (_modelFile.length() != EXPECTED_SIZE_BYTES) {
            validityKey = key
            validityCached = false
            validityChecked = true
            return false
        }
        val result = runCatching {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            _modelFile.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var read = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            hash.equals(EXPECTED_SHA256, ignoreCase = true)
        }.getOrDefault(false)
        validityKey = key
        validityCached = result
        validityChecked = true
        return result
    }
    fun isFileValid(): Boolean = verifyFile()
    fun checkFile(): Boolean = verifyFile()

    val expectedSizeBytes: Long get() = EXPECTED_SIZE_BYTES
    val expectedSha256: String get() = EXPECTED_SHA256

    fun delete() {
        unload()
        _modelFile.delete()
        File(dir, _modelFile.name + ".part").delete()
        File(dir, "download_status").delete()
        validityChecked = false
        validityKey = Long.MIN_VALUE
        validityCached = false
    }

    fun unload() {
    }

    fun generateRaw(question: String): String? {
        // Stessa logica di generate, ma senza pulizia: utile per il debug.
        if (!isFileValid()) return null
        if (!_modelFile.canRead()) return null
        if (!ensureBound()) return null
        val messenger = serviceMessenger ?: return null
        val latch = CountDownLatch(1)
        pendingLatch = latch
        var result: String? = null
        var failed = false
        val replyHandler = Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == LocalModelService.MSG_TEXT) {
                result = msg.data?.getString(LocalModelService.EXTRA_TEXT)
            } else {
                failed = true
            }
            latch.countDown()
            true
        }
        val replyMessenger = Messenger(replyHandler)
        val request = Message.obtain(null, LocalModelService.MSG_GENERATE).apply {
            data = Bundle().apply {
                putString(LocalModelService.EXTRA_QUESTION, question)
                putBoolean(LocalModelService.EXTRA_RAW, true)
            }
            replyTo = replyMessenger
        }
        return try {
            messenger.send(request)
            val timeoutSec = if (hasLoaded) 30L else 60L
            val ok = latch.await(timeoutSec, TimeUnit.SECONDS)
            pendingLatch = null
            if (!ok || failed) null else {
                hasLoaded = true
                result
            }
        } catch (t: Throwable) {
            pendingLatch = null
            null
        }
    }

    fun lastModelError(): String? {
        val text = ErrorLog.read(appContext)
        return text.lines().lastOrNull { it.contains("[LocalModel]") }?.trim()?.takeIf { it.isNotBlank() }
    }

    fun generate(question: String): String? {
        if (!isFileValid()) {
            ErrorLog.log(appContext, "LocalModel", null, "modello non scaricato o file mancante")
            return null
        }
        if (!_modelFile.canRead()) {
            ErrorLog.log(appContext, "LocalModel", null, "file del modello non leggibile: ${_modelFile}")
            return null
        }
        if (!ensureBound()) {
            ErrorLog.log(appContext, "LocalModel", null, "processo :llm non pronto (bind fallito)")
            return null
        }
        val messenger = serviceMessenger ?: run {
            ErrorLog.log(appContext, "LocalModel", null, "processo :llm senza messenger")
            return null
        }
        val latch = CountDownLatch(1)
        pendingLatch = latch
        var result: String? = null
        var failed = false
        val replyHandler = Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == LocalModelService.MSG_TEXT) {
                result = msg.data?.getString(LocalModelService.EXTRA_TEXT)
            } else {
                failed = true
            }
            latch.countDown()
            true
        }
        val replyMessenger = Messenger(replyHandler)
        val request = Message.obtain(null, LocalModelService.MSG_GENERATE).apply {
            data = Bundle().apply { putString(LocalModelService.EXTRA_QUESTION, question) }
            replyTo = replyMessenger
        }
        return try {
            messenger.send(request)
            val timeoutSec = if (hasLoaded) 30L else 60L
            val ok = latch.await(timeoutSec, TimeUnit.SECONDS)
            pendingLatch = null
            if (!ok) {
                ErrorLog.log(appContext, "LocalModel", null, "timeout ${timeoutSec}s in attesa del processo :llm")
                null
            } else if (failed) {
                ErrorLog.log(appContext, "LocalModel", null, "errore dal processo :llm durante la generazione")
                null
            } else {
                hasLoaded = true
                result
            }
        } catch (t: Throwable) {
            pendingLatch = null
            ErrorLog.log(appContext, "LocalModel", t, "eccezione durante la generazione")
            null
        }
    }

    fun classify(question: String): LocalIntent? {
        if (!isFileValid()) {
            ErrorLog.log(appContext, "LocalModel", null, "modello non scaricato o file mancante")
            return null
        }
        if (!_modelFile.canRead()) {
            ErrorLog.log(appContext, "LocalModel", null, "file del modello non leggibile: ${_modelFile}")
            return null
        }
        if (!ensureBound()) {
            ErrorLog.log(appContext, "LocalModel", null, "processo :llm non pronto (bind fallito)")
            return null
        }
        val messenger = serviceMessenger ?: run {
            ErrorLog.log(appContext, "LocalModel", null, "processo :llm senza messenger")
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
            val timeoutSec = if (hasLoaded) 15L else 60L
            val ok = latch.await(timeoutSec, TimeUnit.SECONDS)
            pendingLatch = null
            if (!ok) {
                ErrorLog.log(appContext, "LocalModel", null, "timeout ${timeoutSec}s in attesa del processo :llm")
                null
            } else if (failed) {
                ErrorLog.log(appContext, "LocalModel", null, "errore dal processo :llm durante la classificazione")
                null
            } else {
                hasLoaded = true
                result
            }
        } catch (t: Throwable) {
            pendingLatch = null
            ErrorLog.log(appContext, "LocalModel", t, "eccezione durante la classificazione")
            null
        }
    }

    private fun ensureBound(): Boolean {
        if (serviceMessenger != null) return true
        synchronized(this) {
            if (serviceMessenger != null) return true
            if (!bindStarted) {
                bindStarted = true
                connectLatch = CountDownLatch(1)
                val intent = Intent(appContext, LocalModelService::class.java)
                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }
        }
        val latch = connectLatch ?: return false
        return try {
            latch.await(10, TimeUnit.SECONDS) && serviceMessenger != null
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
            if (verifyFile()) return@runCatching _modelFile
            statusFile.delete()
            val started = try {
                LocalModelDownloadService.start(appContext, url)
                true
            } catch (t: Throwable) {
                false
            }
            if (!started) {
                val file = inProcessDownload(url, onProgress)
                if (!verifyFile()) error("File scaricato non valido (dimensione o hash).")
                return@runCatching file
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
                        if (!verifyFile()) error("File scaricato non valido (dimensione o hash).")
                        return@runCatching _modelFile
                    }
                    "error" -> {
                        // Il servizio non è riuscito (permessi, limite di sistema...):
                        // ripiego sul download dentro il processo dell'app.
                        val file = inProcessDownload(url, onProgress)
                        if (!verifyFile()) error("File scaricato non valido (dimensione o hash).")
                        return@runCatching file
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            _modelFile
        }
    }

    private fun inProcessDownload(url: String, onProgress: (Int) -> Unit): File {
        val tmp = File(dir, _modelFile.name + ".part")
        dir.mkdirs()
        LocalModelDownloadService.createChannel(appContext)
        LocalModelDownloadService.notifyProgress(appContext, 0)
        try {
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
                                    LocalModelDownloadService.notifyProgress(appContext, percent)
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
            LocalModelDownloadService.notifyProgress(appContext, 100)
            return _modelFile
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            runCatching { LocalModelDownloadService.notifyProgress(appContext, -1) }
            throw t
        }
    }

    companion object {
        const val MODEL_NAME = "gemma3-270m-it-q8.task"
        const val DEFAULT_URL =
            "https://huggingface.co/datasets/calm2026/litert-pack-2c3e55/resolve/main/gemma3-270m-it-q8.task?download=true"
        // Valori attesi per il controllo del file scaricato (nome, dimensione, hash).
        const val EXPECTED_SIZE_BYTES = 303950933L
        const val EXPECTED_SHA256 = "0f7147f1c22eaf758b819bbf7841793e4c90096c9352cde7fbe5c631f2265ef5"

        /** Messaggio da mostrare quando il server non è raggiungibile. */
        fun notReadyMessage(modelDownloaded: Boolean): String =
            if (modelDownloaded)
                "Il PC non risponde. Riprova quando è acceso."
            else
                "Modello locale non pronto: scaricalo in Impostazioni (~304 MB, serve spazio libero)."

        // Alias per i chiamanti e per i test.
        fun localModelNotReadyMessage(modelDownloaded: Boolean): String = notReadyMessage(modelDownloaded)
        fun modelNotReadyMessage(modelDownloaded: Boolean): String = notReadyMessage(modelDownloaded)
        fun offlineModelMessage(modelDownloaded: Boolean): String = notReadyMessage(modelDownloaded)
    }
}
