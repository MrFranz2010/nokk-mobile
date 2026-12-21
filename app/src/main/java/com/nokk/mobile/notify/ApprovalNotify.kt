package com.nokk.mobile.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nokk.mobile.MainActivity
import com.nokk.mobile.data.ApprovalCard

/** Canale degli avvisi di lavori e bot: lo stesso usato da [JobWatchWorker]. */
const val JOBS_CHANNEL_ID = "nokk_jobs"

/** Vero se l'app può mostrare notifiche (permesso concesso su Android 13+). */
fun canNotify(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

/** Crea il canale se manca e restituisce il gestore delle notifiche. */
fun ensureJobsChannel(context: Context): NotificationManager? {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        manager.getNotificationChannel(JOBS_CHANNEL_ID) == null
    ) {
        val channel = NotificationChannel(
            JOBS_CHANNEL_ID,
            "Lavori e bot",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "Pipeline finite, errori dei bot, approvazioni in attesa" }
        manager.createNotificationChannel(channel)
    }
    return manager
}

/** Avviso locale per una richiesta di approvazione: il tocco apre quella chat. */
fun notifyApproval(context: Context, chatId: String, card: ApprovalCard) {
    if (!canNotify(context)) return
    val manager = ensureJobsChannel(context) ?: return
    val intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("nokk://chat?id=${Uri.encode(chatId)}"),
        context,
        MainActivity::class.java,
    )
    val pending = PendingIntent.getActivity(
        context,
        card.actionId.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val line = card.command.lineSequence().firstOrNull()?.trim()?.take(120).orEmpty()
    val text = line.ifBlank { "Comando in attesa di approvazione" }
    val notification = NotificationCompat.Builder(context, JOBS_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("Serve un'approvazione")
        .setContentText(text)
        .setStyle(
            NotificationCompat.BigTextStyle()
                .bigText("$text\nApri la chat per approvare o rifiutare."),
        )
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()
    runCatching { manager.notify(card.actionId.hashCode(), notification) }
}

/** Toglie l'avviso quando il comando è stato deciso. */
fun cancelApprovalNotification(context: Context, actionId: String) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    runCatching { manager.cancel(actionId.hashCode()) }
}
