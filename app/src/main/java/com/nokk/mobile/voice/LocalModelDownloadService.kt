package com.nokk.mobile.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class LocalModelDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job?.isActive == true) return START_STICKY
        val url = intent?.getStringExtra(EXTRA_URL) ?: DEFAULT_URL
        job = scope.launch { runDownload(url) }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runDownload(url: String) {
        val app = applicationContext
        val dir = File(app.filesDir, "local_model")
        dir.mkdirs()
        val modelFile = File(dir, MODEL_NAME)
        val tmp = File(dir, "$MODEL_NAME.part")
        val status = File(dir, "download_status")
        try {
            writeStatus(status, "running", 0, null)
            startForegroundNow(0)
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
                                val percent = (read * 100 / total).toInt().coerceIn(0, 99)
                                val now = System.currentTimeMillis()
                                if (percent != lastPercent && now - lastProgressMs >= 500L) {
                                    lastPercent = percent
                                    lastProgressMs = now
                                    writeStatus(status, "running", percent, null)
                                    updateNotification(percent)
                                }
                            }
                        }
                    }
                }
            }
            if (tmp.exists()) {
                if (modelFile.exists()) modelFile.delete()
                if (!tmp.renameTo(modelFile)) error("Impossibile salvare il modello.")
            }
            if (!modelFile.exists()) error("Modello non salvato.")
            writeStatus(status, "done", 100, null)
            updateNotification(100)
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            writeStatus(status, "error", -1, t.message ?: "errore")
            runCatching { updateNotification(-1) }
        } finally {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
    }

    private fun writeStatus(file: File, state: String, progress: Int, error: String?) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText("$state|$progress|${error ?: ""}")
        if (tmp.exists()) {
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    private fun startForegroundNow(progress: Int) {
        createChannel()
        val notification = buildNotification(progress)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun updateNotification(progress: Int) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(progress)) }
    }

    private fun buildNotification(progress: Int): Notification {
        val safe = progress.coerceIn(0, 100)
        val text = if (progress < 0) {
            "Download modello in corso. Puoi chiudere l'app."
        } else {
            "Download modello in corso: $safe%. Puoi chiudere l'app."
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NOKK · Modello locale")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        if (progress in 0..100) {
            builder.setProgress(100, safe, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Download modello",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Avviso mentre NOKK scarica il modello locale."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        fun createChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Download modello",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Avviso mentre NOKK scarica il modello locale."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        fun buildNotification(context: Context, progress: Int): Notification {
            createChannel(context)
            val safe = progress.coerceIn(0, 100)
            val text = if (progress < 0) {
                "Download modello in corso. Puoi chiudere l'app."
            } else {
                "Download modello in corso: $safe%. Puoi chiudere l'app."
            }
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("NOKK · Modello locale")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            if (progress in 0..100) {
                builder.setProgress(100, safe, false)
            } else {
                builder.setProgress(0, 0, true)
            }
            return builder.build()
        }

        fun notifyProgress(context: Context, progress: Int) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { manager.notify(NOTIFICATION_ID, buildNotification(context, progress)) }
        }

        const val EXTRA_URL = "url"
        const val CHANNEL_ID = "model_download"
        const val NOTIFICATION_ID = 1904
        const val MODEL_NAME = "gemma3-270m-it-q8.task"
        const val DEFAULT_URL =
            "https://huggingface.co/datasets/calm2026/litert-pack-2c3e55/resolve/main/gemma3-270m-it-q8.task?download=true"
        const val EXPECTED_SIZE_BYTES = 303950933L
        const val EXPECTED_SHA256 = "0f7147f1c22eaf758b819bbf7841793e4c90096c9352cde7fbe5c631f2265ef5"

        fun start(context: Context, url: String = DEFAULT_URL) {
            val intent = Intent(context, LocalModelDownloadService::class.java).putExtra(EXTRA_URL, url)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }
    }
}
