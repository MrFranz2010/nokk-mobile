package com.nokk.mobile.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nokk.mobile.BuildConfig
import com.nokk.mobile.NokkApplication
import com.nokk.mobile.data.isNewerVersion
import com.nokk.mobile.data.releaseFromJson
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

private const val UPDATE_WORK_NAME = "nokk_update_check"
private const val UPDATE_CHANNEL_ID = "nokk_updates"

class UpdateCheckWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NokkApplication ?: return Result.success()
        val channel = app.prefs.updateChannel.ifBlank {
            "https://api.github.com/repos/MrFranz2010/nokk-mobile/releases/latest"
        }
        return try {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder()
                .url(channel)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NOKK-Mobile-Updater")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return Result.success()
                val body = response.body?.string().orEmpty()
                val json = org.json.JSONObject(body)
                val release = releaseFromJson(json) ?: return Result.success()
                if (!isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
                    return Result.success()
                }
                postNotification(applicationContext, release.versionName, release.notes)
            }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }

    private fun postNotification(context: Context, version: String, notes: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            if (manager.getNotificationChannel(UPDATE_CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        UPDATE_CHANNEL_ID,
                        "Aggiornamenti NOKK",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
        }
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("NOKK Mobile $version disponibile")
            .setContentText(notes.ifBlank { "Una nuova versione è pronta." }.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(notes.ifBlank { "Una nuova versione è pronta." }))
            .setAutoCancel(true)
            .build()
        manager.notify(UPDATE_CHANNEL_ID.hashCode(), notification)
    }
}

fun scheduleUpdateCheck(context: Context) {
    val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
        .setConstraints(
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
        )
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        UPDATE_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
    )
}