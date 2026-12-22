package com.nokk.mobile.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nokk.mobile.MainActivity
import com.nokk.mobile.NokkApplication
import com.nokk.mobile.R
import com.nokk.mobile.ski.SkiLive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Ascolto di "hey nokk" con le cuffie collegate, anche fuori dallo Sci e con
 * l'app in background.
 *
 * Il servizio resta leggero: senza cuffie non apre il microfono e non avvia
 * Vosk. Un [AudioDeviceCallback] e l'avviso AUDIO_BECOMING_NOISY dicono
 * quando le cuffie entrano o escono, e l'ascolto parte o si ferma da solo.
 * Durante lo Sci la voce passa al servizio dello Sci e qui si ferma.
 */
class HeadsetVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audioManager: AudioManager
    private val gate = HeadsetGate()
    private var voiceHost: VoiceHost? = null
    private var voiceState: VoiceState = VoiceState.OFF
    private var receiverRegistered = false
    private var inForeground = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) refresh()
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createChannel()
        runCatching { audioManager.registerAudioDeviceCallback(deviceCallback, handler) }
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(noisyReceiver, filter)
            }
            receiverRegistered = true
        }
        // Quando parte o finisce lo Sci, la voce passa di là e poi torna qui.
        scope.launch {
            SkiLive.state
                .map { it.recording }
                .distinctUntilChanged()
                .collect { refresh() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TRIGGER -> {
                voiceHost?.trigger()
                return START_STICKY
            }
            else -> {
                startInForeground()
                refresh()
            }
        }
        return START_STICKY
    }

    /** Avvia la notifica discreta; senza permessi o avvio negato non fa danni. */
    private fun startInForeground() {
        if (inForeground) {
            updateNotification()
            return
        }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                },
            )
            inForeground = true
        } catch (_: Exception) {
            stopSelf()
        }
    }

    /** Rilegge interruttore, cuffie, permessi e Sci e aggiorna l'ascolto. */
    private fun refresh() {
        val app = application as? NokkApplication ?: return
        val prefs = app.prefs
        if (!prefs.headsetVoice && !prefs.phoneVoice) {
            stopListening()
            stopSelf()
            return
        }
        val inputs = HeadsetInputs(
            settingOn = true,
            route = currentRoute(),
            phoneMode = prefs.phoneVoice,
            ready = VoskModel.isInstalled(this) &&
                hasPermission(Manifest.permission.RECORD_AUDIO) &&
                prefs.loggedIn,
            skiActive = SkiLive.state.value.recording,
        )
        val changed = gate.update(inputs)
        if (changed || (gate.listening && voiceHost == null)) {
            if (gate.listening) startListening() else stopListening()
        }
        updateNotification()
    }

    private fun startListening() {
        val host = voiceHost ?: VoiceHost(this) { state ->
            voiceState = state
            updateNotification()
        }.also { voiceHost = it }
        // Il tasto play/pausa resta al lettore musicale: qui basta la parola.
        host.start(wakeRequested = true, useMediaButton = false)
    }

    private fun stopListening() {
        runCatching { voiceHost?.stop() }
        voiceHost = null
        voiceState = VoiceState.OFF
    }

    /** Uscite audio collegate adesso: cuffie con filo, USB o Bluetooth. */
    private fun currentRoute(): AudioRoute {
        val devices = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())
        var wired = false
        var bluetooth = false
        for (device in devices) {
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                -> wired = true
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                -> bluetooth = true
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        device.type == AudioDeviceInfo.TYPE_HEARING_AID
                    ) {
                        bluetooth = true
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    ) {
                        bluetooth = true
                    }
                }
            }
        }
        return routeFor(wired, bluetooth)
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Hey nokk con le cuffie",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notifica discreta mentre «hey nokk» aspetta le cuffie o è in ascolto."
            setShowBadge(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ski)
            .setContentTitle("NOKK · Hey nokk")
            .setContentText(headsetStatusText(gate.inputs, voiceState))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setShowWhen(false)
            .setContentIntent(open)
        if (gate.listening) {
            val listen = PendingIntent.getService(
                this,
                1,
                Intent(this, HeadsetVoiceService::class.java).setAction(ACTION_TRIGGER),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Ascolta", listen)
        }
        return builder.build()
    }

    private fun updateNotification() {
        if (!inForeground) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification()) }
    }

    override fun onDestroy() {
        running = false
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        if (receiverRegistered) runCatching { unregisterReceiver(noisyReceiver) }
        receiverRegistered = false
        scope.cancel()
        stopListening()
        inForeground = false
        super.onDestroy()
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val CHANNEL_ID = "headset_voice"
        private const val NOTIFICATION_ID = 1902
        private const val ACTION_REFRESH = "com.nokk.mobile.voice.action.REFRESH"
        private const val ACTION_TRIGGER = "com.nokk.mobile.voice.action.TRIGGER"
        private const val ACTION_STOP = "com.nokk.mobile.voice.action.STOP"

        @Volatile
        private var running = false

        /** Vero se il servizio deve girare: interruttore, sessione, modello e microfono. */
        fun shouldRun(context: Context): Boolean {
            val app = context.applicationContext as? NokkApplication ?: return false
            val prefs = app.prefs
            return (prefs.headsetVoice || prefs.phoneVoice) &&
                prefs.loggedIn &&
                VoskModel.isInstalled(context) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        }

        /**
         * Avvia il servizio se serve, lo ferma se non serve più, oppure lo
         * aggiorna se è già acceso. Sicuro da chiamare più volte: se Android
         * blocca l'avvio in background, riprova al prossimo ritorno nell'app.
         */
        fun ensure(context: Context) {
            val appContext = context.applicationContext
            if (!shouldRun(appContext)) {
                if (running) {
                    runCatching { appContext.stopService(Intent(appContext, HeadsetVoiceService::class.java)) }
                }
                return
            }
            val intent = Intent(appContext, HeadsetVoiceService::class.java).setAction(ACTION_REFRESH)
            if (running) {
                runCatching { appContext.startService(intent) }
            } else {
                runCatching { ContextCompat.startForegroundService(appContext, intent) }
            }
        }
    }
}
