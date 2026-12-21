package com.nokk.mobile.ski

/** Stato del controllo di fine automatica in un dato istante. */
data class AutoStopState(
    /** Falso se la fine automatica è spenta ("Mai"). */
    val enabled: Boolean,
    /** Vero se il GPS vede l'utente fermo (sosta sotto 1 km/h in corso). */
    val idle: Boolean,
    /** Millisecondi che mancano al fermo (0 = adesso); null se non in sosta o spento. */
    val remainingMs: Long?,
    /** Vero se la sosta ha raggiunto la soglia: fermare la registrazione. */
    val shouldStop: Boolean,
)

/**
 * Regola di fine uscita automatica: se la velocità resta sotto 1 km/h per
 * N minuti, la registrazione si ferma da sola. Logica pura.
 */
object SkiAutoStop {
    /** Sotto questa velocità (1 km/h in m/s) la sosta conta. */
    const val IDLE_SPEED_MPS = 1.0 / 3.6

    /** Oltre questo tempo senza punti il segnale GPS è perso: non si ferma da soli. */
    const val MAX_GPS_GAP_MS = 2 * 60 * 1000L

    /** Soglie offerte in Impostazioni, in minuti; 0 = mai. */
    val OPTIONS_MINUTES = listOf(5, 10, 20, 0)

    const val DEFAULT_MINUTES = 10

    /** Istante (ms) dell'ultimo punto in cui il GPS vedeva movimento (>= 1 km/h). */
    fun lastMovingAt(points: List<SkiPoint>): Long? {
        var lastMoving: Long? = null
        for (index in points.indices) {
            val speed = pointSpeedMps(points, index) ?: continue
            if (speed >= IDLE_SPEED_MPS) lastMoving = points[index].timeMs
        }
        return lastMoving
    }

    /** Velocità del punto: quella del GPS se c'è, altrimenti dalle coordinate. */
    private fun pointSpeedMps(points: List<SkiPoint>, index: Int): Double? {
        val point = points[index]
        point.speedMps?.let { speed -> if (speed >= 0f) return speed.toDouble() }
        if (index == 0) return null
        val prev = points[index - 1]
        val dt = point.timeMs - prev.timeMs
        if (dt <= 0L) return null
        val segment = SkiCalc.distanceMeters(prev.lat, prev.lon, point.lat, point.lon)
        val speed = segment / (dt / 1000.0)
        return if (speed <= SkiCalc.MAX_SPEED_MPS) speed else null
    }

    /**
     * Controlla la sosta con i punti grezzi e l'ora attuale [now].
     * La sosta parte dall'ultimo punto in cui il GPS vedeva movimento.
     */
    fun check(points: List<SkiPoint>, now: Long, thresholdMinutes: Int): AutoStopState {
        if (thresholdMinutes <= 0) {
            return AutoStopState(enabled = false, idle = false, remainingMs = null, shouldStop = false)
        }
        if (points.isEmpty()) {
            return AutoStopState(enabled = true, idle = false, remainingMs = null, shouldStop = false)
        }
        val lastPointAt = points.maxOf { it.timeMs }
        // Senza punti da troppo tempo il segnale è perso: la sosta non è misurabile.
        if (now - lastPointAt > MAX_GPS_GAP_MS) {
            return AutoStopState(enabled = true, idle = false, remainingMs = null, shouldStop = false)
        }
        val lastMoving = lastMovingAt(points)
        val stationary = lastMoving == null || lastMoving < lastPointAt
        if (!stationary) {
            return AutoStopState(enabled = true, idle = false, remainingMs = null, shouldStop = false)
        }
        // Se non si è mai mosso dal via, la sosta parte dal primo punto.
        val since = lastMoving ?: points.minOf { it.timeMs }
        val idleMs = (lastPointAt - since).coerceAtLeast(0L)
        val thresholdMs = thresholdMinutes * 60_000L
        return AutoStopState(
            enabled = true,
            idle = true,
            remainingMs = (thresholdMs - idleMs).coerceAtLeast(0L),
            shouldStop = idleMs >= thresholdMs,
        )
    }

    /** Testo mostrato nell'interfaccia mentre il fermo automatico è in attesa. */
    fun pendingLabel(state: AutoStopState, thresholdMinutes: Int): String? {
        if (!state.enabled || !state.idle) return null
        val remaining = state.remainingMs ?: return null
        return if (remaining <= 0L) {
            "In sosta sotto 1 km/h: fermo automatico in corso…"
        } else {
            "In sosta sotto 1 km/h: fermo automatico tra ${SkiCalc.formatDuration(remaining)} " +
                "(dopo $thresholdMinutes min)."
        }
    }
}
