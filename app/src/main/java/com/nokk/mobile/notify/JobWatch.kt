package com.nokk.mobile.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nokk.mobile.NokkApplication
import com.nokk.mobile.data.JobChange
import com.nokk.mobile.data.planReminders
import com.nokk.mobile.data.SessionExpired
import com.nokk.mobile.data.detectJobChanges
import com.nokk.mobile.data.jobSnapshot
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "nokk_jobs"
private const val WORK_NAME = "nokk_job_watch"

/**
 * Controlla ogni quarto d'ora pipeline e bot. Avvisa solo quando qualcosa
 * cambia: una pipeline finisce o si rompe, un bot va in errore.
 */
class JobWatchWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NokkApplication ?: return Result.success()
        val prefs = app.prefs
        if (!prefs.loggedIn || prefs.baseUrl.isBlank() || !prefs.notifyJobs) return Result.success()
        return try {
            val pipelines = app.client.pipelines(prefs.baseUrl)
            val bots = app.client.botsPayload(prefs.baseUrl).bots
            val changes = detectJobChanges(prefs.jobSnapshot, pipelines, bots).toMutableList()
            prefs.jobSnapshot = jobSnapshot(pipelines, bots)
            // Promemoria del piano: se il piano non si legge, il resto funziona lo stesso.
            runCatching { app.client.planner(prefs.baseUrl) }.getOrNull()?.let { planner ->
                val today = java.time.LocalDate.now().toString()
                val plan = planReminders(planner.tasks, today, prefs.reminderKeys)
                changes.addAll(plan.changes)
                if (plan.keys.isNotEmpty()) {
                    prefs.reminderKeys = plan.keys.filter { it.endsWith("|$today") }.toSet()
                }
            }
            for (change in changes) post(change)
            Result.success()
        } catch (_: SessionExpired) {
            Result.success()
        } catch (_: Exception) {
            // Senza rete riprova al prossimo giro: non sprecare tentativi.
            Result.success()
        }
    }

    private fun post(change: JobChange) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lavori e bot",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "Pipeline finite, errori dei bot" }
        manager.createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(change.title)
            .setContentText(change.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(change.text))
            .setAutoCancel(true)
            .build()
        kotlin.runCatching { manager.notify(change.title.hashCode(), notification) }
    }
}

/** Programma il controllo periodico. Non sostituisce quello già attivo. */
fun scheduleJobWatch(context: Context) {
    val request = PeriodicWorkRequestBuilder<JobWatchWorker>(15, TimeUnit.MINUTES)
        .setConstraints(
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
        )
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
    )
}

fun stopJobWatch(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
}
