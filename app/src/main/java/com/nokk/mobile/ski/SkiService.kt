package com.nokk.mobile.ski

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nokk.mobile.MainActivity
import com.nokk.mobile.NokkApplication
import com.nokk.mobile.data.SkiStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import com.nokk.mobile.ski.SkiLiveShare
import com.nokk.mobile.voice.VoiceHost
import com.nokk.mobile.voice.VoiceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Stato live della registrazione, condiviso tra servizio e schermata Sci. */
data class SkiLiveState(
    val recording: Boolean = false,
    val startedAt: Long = 0L,
    val elapsedMs: Long = 0L,
    val points: List<SkiPoint> = emptyList(),
    val rawPoints: List<SkiPoint> = emptyList(),
    val stats: SkiStats = SkiStats(),
    val barometer: Boolean = false,
    val waitingForGps: Boolean = false,
    val error: String? = null,
    val voiceState: VoiceState = VoiceState.OFF,
    /** Soglia attiva di fine automatica in minuti (0 = mai). */
    val autoStopMinutes: Int = 0,
    /** Vero se il GPS vede l'utente fermo: il fermo automatico è in attesa. */
    val autoStopIdle: Boolean = false,
    /** Millisecondi che mancano al fermo automatico, se in attesa. */
    val autoStopRemainingMs: Long? = null,
    /** Vero se la sessione è in pausa dall'utente. */
    val paused: Boolean = false,
)

object SkiLive {
    private val _state = MutableStateFlow(SkiLiveState())
    val state: StateFlow<SkiLiveState> = _state.asStateFlow()

    fun begin(hasBarometer: Boolean) {
        _state.value = SkiLiveState(
            recording = false,
            barometer = hasBarometer,
            waitingForGps = true,
            rawPoints = emptyList(),
            points = emptyList(),
        )
    }

    fun started(now: Long) {
        _state.update { it.copy(recording = true, startedAt = now, elapsedMs = 0L, error = null) }
    }

    fun addPoint(point: SkiPoint) {
        _state.update { current ->
            if (current.paused) return@update current
            val raw = current.rawPoints + point
            val accepted = SkiCalc.filter(raw)
            val shown = SkiCalc.smooth(accepted)
            current.copy(
                rawPoints = raw,
                points = shown,
                stats = SkiCalc.analyze(raw),
                waitingForGps = false,
            )
        }
    }




    fun tick(now: Long, autoStopMinutes: Int, autoStop: AutoStopState) {
        _state.update { current ->
            if (!current.recording) current
            else current.copy(
                elapsedMs = (now - current.startedAt).coerceAtLeast(0L),
                autoStopMinutes = autoStopMinutes,
                autoStopIdle = autoStop.idle,
                autoStopRemainingMs = autoStop.remainingMs,
            )
        }
    }

    fun finish() {
        _state.update { SkiLiveState(barometer = it.barometer) }
    }

    fun fail(message: String) {
        _state.update { SkiLiveState(error = message) }
    }

    internal fun update(transform: (SkiLiveState) -> SkiLiveState) {
        _state.update(transform)
    }
}

/**
 * Servizio in primo piano che legge GPS e barometro anche con lo schermo
 * spento. Alla chiusura salva l'uscita nello storico del telefono.
 */
class SkiService : Service(), LocationListener, SensorEventListener {
    private lateinit var locationManager: LocationManager
    private lateinit var sensorManager: SensorManager
    private val handler = Handler(Looper.getMainLooper())
    private var receiving = false
    private var barometerSensor: Sensor? = null
    private var barometerOffset: Double? = null
    private var barometricAltitude: Double? = null
    private var lastGpsAltitude: Double? = null
    private var barometerSamples = 0
    private var voiceHost: VoiceHost? = null
    private val serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)

    private val ticker = object : Runnable {
        override fun run() {
            if (!receiving) return
            val now = System.currentTimeMillis()
            val minutes = (application as NokkApplication).prefs.skiAutoStopMinutes
            val autoStop = SkiAutoStop.check(SkiLive.state.value.points, now, minutes)
            SkiLive.tick(now, minutes, autoStop)
            if (autoStop.shouldStop) {
                // Sosta abbastanza lunga: fine uscita automatica.
                stopRecording(auto = true)
                return
            }
            updateNotification()
            handler.postDelayed(this, 1000L)
        }
    }

    private val store: SkiStore
        get() = (application as NokkApplication).skiStore

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        barometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecording()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                SkiLive.update { it.copy(paused = true) }
                updateNotification(force = true)
                return START_STICKY
            }
            ACTION_RESUME -> {
                SkiLive.update { it.copy(paused = false) }
                updateNotification(force = true)
                return START_STICKY
            }
            ACTION_LISTEN -> {
                if (receiving) voiceHost?.trigger()
                else stopSelf()
                return START_STICKY
            }
            else -> startRecording()
        }
        return START_STICKY
    }

    private fun startRecording() {
        if (receiving) return
        if (!hasLocationPermission()) {
            SkiLive.fail("Permesso posizione mancante: lo Sci non può leggere il GPS.")
            com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
            stopSelf()
            return
        }
        SkiLive.begin(hasBarometer = barometerSensor != null)
        com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
        val notification = buildNotification(SkiLive.state.value)
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        }
                        type
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    else -> 0
                },
            )
        } catch (error: Exception) {
            SkiLive.fail("Il servizio di registrazione non è partito: ${error.message ?: "errore sconosciuto"}.")
            com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
            stopSelf()
            return
        }
        receiving = true
        val now = System.currentTimeMillis()
        SkiLive.started(now)
        com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
        updateNotification(force = true)
        startSensors()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        startVoice()
    }

    /** Avvia la voce in cuffia con il componente condiviso: "hey nokk" e domande. */
    private fun startVoice() {
        voiceHost?.stop()
        val app = application as NokkApplication
        val host = VoiceHost(this) { state ->
            SkiLive.update { it.copy(voiceState = state) }
        }
        voiceHost = host
        // Nello Sci comanda l'interruttore "Voce in cuffia (hey nokk)".
        host.start(wakeRequested = app.prefs.voiceAssistant, useMediaButton = true)
    }

    private fun stopVoice() {
        runCatching { voiceHost?.stop() }
        voiceHost = null
    }

    private fun startSensors() {
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            val enabled = runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
            if (!enabled) continue
            runCatching {
                locationManager.requestLocationUpdates(provider, 1000L, 0f, this, Looper.getMainLooper())
            }
        }
        barometerSensor?.let { sensor ->
            barometerSamples = 0
            barometerOffset = null
            runCatching {
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        }
    }

    /**
     * Ferma la registrazione e salva l'uscita. Con [auto] vero (sosta lunga)
     * manda la notifica «Uscita salvata» con il riepilogo.
     */
    private fun stopRecording(auto: Boolean = false) {
        if (!receiving) {
            stopSelf()
            return
        }
        receiving = false
        handler.removeCallbacks(ticker)
        stopVoice()
        runCatching { locationManager.removeUpdates(this) }
        runCatching { sensorManager.unregisterListener(this) }
        val live = SkiLive.state.value
        val points = live.rawPoints
        var saved: SkiOuting? = null
        if (points.size >= 2) {
            val stats = SkiCalc.analyze(points)
            val accepted = SkiCalc.filter(points)
            if (accepted.size >= 2 && stats.distanceM > 0.0 && stats.totalMs >= 10_000L) {
                val outing = SkiOuting(
                    id = java.util.UUID.randomUUID().toString(),
                    startedAt = live.startedAt,
                    endedAt = System.currentTimeMillis(),
                    distanceM = stats.distanceM,
                    movingMs = stats.movingMs,
                    totalMs = stats.totalMs,
                    maxSpeedMps = stats.maxSpeedMps,
                    avgSpeedMps = stats.avgSpeedMps,
                    ascentM = stats.ascentM,
                    descentM = stats.descentM,
                    descents = stats.descents,
                    skiMs = stats.skiMs,
                    liftMs = stats.liftMs,
                    pauseMs = stats.pauseMs,
                    maxDescentM = stats.maxDescentM,
                    longestDescentM = stats.longestDescentM,
                    barometerUsed = live.barometer && accepted.any { it.altitudeM != null },
                    points = accepted,
                )
                store.save(outing)
                saved = outing
            }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        SkiLive.finish()
        com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
        val shareState = SkiLiveShare.state.value
        if (shareState.sharing && shareState.topic != null) {
            val app = application as? NokkApplication
            if (app?.prefs?.locationSharing == true) {
                serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    sendShareMessage(shareState.topic!!, SkiLiveShare.buildDoneMessage(System.currentTimeMillis()))
                }
            }
            SkiLiveShare.stopSharing()
        }
        if (saved != null) notifySaved(saved)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        runCatching { locationManager.removeUpdates(this) }
        runCatching { sensorManager.unregisterListener(this) }
        if (receiving) {
            // Il sistema chiude il servizio: salviamo quello che c'è.
            receiving = false
            stopVoice()
            val live = SkiLive.state.value
            val stats = SkiCalc.analyze(live.rawPoints)
            val accepted = SkiCalc.filter(live.rawPoints)
            if (accepted.size >= 2 && stats.distanceM > 0.0 && stats.totalMs >= 10_000L) {
                store.save(
                    SkiOuting(
                        id = java.util.UUID.randomUUID().toString(),
                        startedAt = live.startedAt,
                        endedAt = System.currentTimeMillis(),
                        distanceM = stats.distanceM,
                        movingMs = stats.movingMs,
                        totalMs = stats.totalMs,
                        maxSpeedMps = stats.maxSpeedMps,
                        avgSpeedMps = stats.avgSpeedMps,
                        ascentM = stats.ascentM,
                        descentM = stats.descentM,
                        descents = stats.descents,
                        skiMs = stats.skiMs,
                        liftMs = stats.liftMs,
                        pauseMs = stats.pauseMs,
                        maxDescentM = stats.maxDescentM,
                        longestDescentM = stats.longestDescentM,
                        barometerUsed = live.barometer,
                        points = accepted,
                    ),
                )
            }
            SkiLive.finish()
        com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onLocationChanged(location: Location) {
        if (!receiving) return
        // Scarta letture GPS troppo vecchie: evita salti nel passato.
        val nowMs = System.currentTimeMillis()
        if (location.time > 0L && nowMs - location.time > 15_000L) return
        val gpsAltitude = if (location.hasAltitude()) location.altitude else null
        if (gpsAltitude != null) {
            lastGpsAltitude = gpsAltitude
            if (barometerOffset == null && barometricAltitude != null) {
                barometerOffset = gpsAltitude - (barometricAltitude ?: gpsAltitude)
            }
        }
        val altitude = barometricAltitude?.let { it + (barometerOffset ?: 0.0) } ?: gpsAltitude
        val point = SkiPoint(
            lat = location.latitude,
            lon = location.longitude,
            altitudeM = altitude,
            gpsAltitudeM = gpsAltitude,
            timeMs = if (location.time > 0L) location.time else System.currentTimeMillis(),
            accuracyM = if (location.hasAccuracy()) location.accuracy else 0f,
            speedMps = if (location.hasSpeed() && location.speed >= 0f) location.speed else null,
        )
        val rawBefore = SkiLive.state.value.rawPoints
        val acceptedBefore = SkiCalc.filter(rawBefore)
        val acceptedAfter = SkiCalc.filter(rawBefore + point)
        val acceptedNow = acceptedAfter.size > acceptedBefore.size
        SkiLive.addPoint(point)
        com.nokk.mobile.widget.SkiWidgetUpdater.update(this)
        updateNotification()
        val shareState = SkiLiveShare.state.value
        val app = application as? com.nokk.mobile.NokkApplication
        if (acceptedNow && shareState.sharing && shareState.topic != null && app?.prefs?.locationSharing == true) {
            val now = System.currentTimeMillis()
            if (SkiLiveShare.shouldSend(now, shareState.lastSentMs)) {
                val msg = SkiLiveShare.buildMessage(
                    point.lat, point.lon, point.altitudeM, point.speedMps?.toDouble(), now,
                )
                serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) { sendShareMessage(shareState.topic!!, msg) }
                SkiLiveShare.markSent(now)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) {
        SkiLive.update { it.copy(waitingForGps = true) }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!receiving || event == null || event.sensor.type != Sensor.TYPE_PRESSURE) return
        val pressure = event.values.firstOrNull() ?: return
        val raw = SkiCalc.barometricAltitude(pressure)
        barometerSamples++
        barometricAltitude = raw
        // Calibra la quota barometrica sulla prima quota GPS disponibile.
        val offset = barometerOffset
        if (offset == null && lastGpsAltitude != null) {
            barometerOffset = lastGpsAltitude!! - raw
        }
        if (barometerSamples == 1) {
            SkiLive.update { it.copy(barometer = true) }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasLocationPermission(): Boolean =
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tracker sci",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Notifica fissa con i dati live durante l'uscita di sci."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun createSavedChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(SAVED_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            SAVED_CHANNEL_ID,
            "Uscita sci salvata",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Avviso quando lo Sci si ferma da solo per la sosta e salva l'uscita."
        }
        manager.createNotificationChannel(channel)
    }

    /** Notifica «Uscita salvata» con distanza e dislivello, dopo il fermo automatico. */
    private fun notifySaved(outing: SkiOuting) {
        createSavedChannel()
        val open = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SCI, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val summary = "${SkiCalc.formatKm(outing.distanceM)} km · " +
            "dislivello in discesa ${SkiCalc.formatMeters(outing.descentM)} m · " +
            "durata ${SkiCalc.formatDuration(outing.movingMs)}"
        val notification = NotificationCompat.Builder(this, SAVED_CHANNEL_ID)
            .setSmallIcon(com.nokk.mobile.R.drawable.ic_stat_ski)
            .setContentTitle("Uscita salvata")
            .setContentText(summary)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Registrazione fermata da sola dopo la sosta sotto 1 km/h.\n$summary",
                ),
            )
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .build()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(SAVED_NOTIFICATION_ID, notification) }
    }

    private fun buildNotification(live: SkiLiveState): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SCI, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, SkiService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val listen = PendingIntent.getService(
            this,
            2,
            Intent(this, SkiService::class.java).setAction(ACTION_LISTEN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val compact = skiSessionNotificationCompact(live)
        val expanded = skiSessionNotificationText(live)
        val pauseAction = if (live.paused) {
            PendingIntent.getService(
                this,
                5,
                Intent(this, SkiService::class.java).setAction(ACTION_RESUME),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getService(
                this,
                6,
                Intent(this, SkiService::class.java).setAction(ACTION_PAUSE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val pauseLabel = if (live.paused) "Riprendi" else "Pausa"
        val openAction = PendingIntent.getActivity(
            this,
            4,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SCI, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.nokk.mobile.R.drawable.ic_stat_ski)
            .setContentTitle(compact)
            .setContentText(expanded)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(open)
            .addAction(0, pauseLabel, pauseAction)
            .addAction(0, "Termina", stop)
            .addAction(0, "Apri", openAction)
            .build()
    }

    private var lastNotificationMs = 0L

    private fun sendShareMessage(topic: String, message: String) {
        runCatching {
            val url = java.net.URL("https://ntfy.sh/$topic")
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(message.toByteArray(Charsets.UTF_8)) }
            conn.responseCode
            conn.disconnect()
        }
    }

    private fun updateNotification(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationMs < 2_000L) return
        lastNotificationMs = now
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.notify(NOTIFICATION_ID, buildNotification(SkiLive.state.value))
        }
    }

    companion object {
        const val ACTION_START = "com.nokk.mobile.ski.action.START"
        const val ACTION_STOP = "com.nokk.mobile.ski.action.STOP"
        const val ACTION_PAUSE = "com.nokk.mobile.ski.action.PAUSE"
        const val ACTION_RESUME = "com.nokk.mobile.ski.action.RESUME"
        const val ACTION_LISTEN = "com.nokk.mobile.ski.action.LISTEN"
        const val EXTRA_OPEN_SCI = "open_sci"
        private const val CHANNEL_ID = "ski_recording"
        private const val NOTIFICATION_ID = 1901
        private const val SAVED_CHANNEL_ID = "ski_saved"
        private const val SAVED_NOTIFICATION_ID = 1903

        fun start(context: Context) {
            val intent = Intent(context, SkiService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SkiService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}

