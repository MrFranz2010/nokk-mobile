package com.nokk.mobile.ski

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto letto dal GPS (e dal barometro, se c'è) durante un'uscita di sci. */
data class SkiPoint(
    val lat: Double,
    val lon: Double,
    /** Quota usata per i calcoli: barometrica se disponibile, altrimenti GPS. */
    val altitudeM: Double? = null,
    val gpsAltitudeM: Double? = null,
    val timeMs: Long,
    /** Precisione orizzontale in metri; 0 o negativa = sconosciuta. */
    val accuracyM: Float = 0f,
    /** Velocità riportata dal GPS in m/s, se valida. */
    val speedMps: Float? = null,
)

/** Risultati calcolati da una traccia. */
data class SkiStats(
    val distanceM: Double = 0.0,
    val movingMs: Long = 0L,
    val totalMs: Long = 0L,
    val maxSpeedMps: Double = 0.0,
    val avgSpeedMps: Double = 0.0,
    val currentSpeedMps: Double = 0.0,
    val ascentM: Double = 0.0,
    val descentM: Double = 0.0,
    val descents: Int = 0,
    val altitudeM: Double? = null,
    val maxAltitudeM: Double? = null,
    val minAltitudeM: Double? = null,
) {
    val distanceKm: Double get() = distanceM / 1000.0
    val maxSpeedKmh: Double get() = maxSpeedMps * 3.6
    val avgSpeedKmh: Double get() = avgSpeedMps * 3.6
}

/**
 * Calcoli puri dell'uscita sci: nessuna dipendenza da Android, così si
 * provano con tracce finte nei test unitari.
 */
object SkiCalc {
    /** Punti con precisione peggiore di questa soglia si scartano. */
    const val MAX_ACCURACY_M = 35f

    /** Punti più vicini di così si scartano: sono rumore da fermo. */
    const val MIN_POINT_DISTANCE_M = 2.5

    /** Oltre questa velocità (162 km/h) il salto è un errore del GPS. */
    const val MAX_SPEED_MPS = 45.0

    /** Sotto questa velocità il tempo non conta come "in movimento". */
    const val MIN_MOVING_SPEED_MPS = 0.5

    /** Intervallo massimo tra due punti grezzi per contare il tempo in movimento. */
    const val MAX_MOVING_GAP_MS = 10_000L

    /** Variazione di quota ignorata perché è rumore del sensore. */
    const val ALTITUDE_NOISE_M = 1.0

    /** Dislivello minimo perché una discesa sia contata. */
    const val DESCENT_MIN_DROP_M = 15.0

    /** Risalita minima che chiude una discesa e apre la successiva. */
    const val DESCENT_MIN_RECOVERY_M = 8.0

    /** Distanza in metri tra due coordinate (formula dell'emisenoverso). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * earthRadius * asin(min(1.0, sqrt(a)))
    }

    private fun SkiPoint.isImprecise(): Boolean = accuracyM > 0f && accuracyM > MAX_ACCURACY_M

    /** Dice se il punto va tenuto, dato l'ultimo punto accettato. */
    fun accept(previous: SkiPoint?, candidate: SkiPoint): Boolean {
        if (candidate.isImprecise()) return false
        if (previous == null) return true
        val dt = candidate.timeMs - previous.timeMs
        if (dt <= 0L) return false
        val distance = distanceMeters(previous.lat, previous.lon, candidate.lat, candidate.lon)
        if (distance < MIN_POINT_DISTANCE_M) return false
        val speed = distance / (dt / 1000.0)
        if (speed > MAX_SPEED_MPS) return false
        return true
    }

    /** Tiene solo i punti validi: precisione buona, non troppo vicini, non salti. */
    fun filter(points: List<SkiPoint>): List<SkiPoint> {
        val accepted = ArrayList<SkiPoint>()
        for (point in points) {
            if (accept(accepted.lastOrNull(), point)) accepted.add(point)
        }
        return accepted
    }

    fun analyze(rawPoints: List<SkiPoint>): SkiStats {
        val points = filter(rawPoints)
        if (points.isEmpty()) return SkiStats()
        val first = points.first()
        val last = points.last()

        var distanceM = 0.0
        var maxSpeedMps = 0.0
        var currentSpeedMps = 0.0
        for (index in 1 until points.size) {
            val prev = points[index - 1]
            val next = points[index]
            val dt = next.timeMs - prev.timeMs
            if (dt <= 0L) continue
            val segment = distanceMeters(prev.lat, prev.lon, next.lat, next.lon)
            distanceM += segment
            val speed = min(segment / (dt / 1000.0), MAX_SPEED_MPS)
            currentSpeedMps = speed
            if (speed > maxSpeedMps) maxSpeedMps = speed
        }
        // Tempo in movimento dai punti grezzi: le soste restano fuori anche
        // quando il filtro scarta i punti da fermo.
        var movingMs = 0L
        for (index in 1 until rawPoints.size) {
            val prev = rawPoints[index - 1]
            val next = rawPoints[index]
            if (prev.isImprecise() || next.isImprecise()) continue
            val dt = next.timeMs - prev.timeMs
            if (dt <= 0L || dt > MAX_MOVING_GAP_MS) continue
            val segment = distanceMeters(prev.lat, prev.lon, next.lat, next.lon)
            val speed = segment / (dt / 1000.0)
            if (speed >= MIN_MOVING_SPEED_MPS && speed <= MAX_SPEED_MPS) movingMs += dt
        }
        val avgMps = if (movingMs > 0L) distanceM / (movingMs / 1000.0) else 0.0

        // Quota: si accumula solo quando il cambiamento supera il rumore.
        var ascentM = 0.0
        var descentM = 0.0
        var reference: Double? = first.altitudeM
        var maxAltitude: Double? = first.altitudeM
        var minAltitude: Double? = first.altitudeM
        for (index in 1 until points.size) {
            val altitude = points[index].altitudeM ?: continue
            maxAltitude = maxAltitude?.let { max(it, altitude) } ?: altitude
            minAltitude = minAltitude?.let { min(it, altitude) } ?: altitude
            val ref = reference
            if (ref == null) {
                reference = altitude
                continue
            }
            val delta = altitude - ref
            if (delta >= ALTITUDE_NOISE_M) {
                ascentM += delta
                reference = altitude
            } else if (delta <= -ALTITUDE_NOISE_M) {
                descentM += -delta
                reference = altitude
            }
        }

        return SkiStats(
            distanceM = distanceM,
            movingMs = movingMs,
            totalMs = max(0L, last.timeMs - first.timeMs),
            maxSpeedMps = maxSpeedMps,
            avgSpeedMps = avgMps,
            currentSpeedMps = currentSpeedMps,
            ascentM = ascentM,
            descentM = descentM,
            descents = countDescents(points),
            altitudeM = last.altitudeM,
            maxAltitudeM = maxAltitude,
            minAltitudeM = minAltitude,
        )
    }

    /**
     * Conta le discese stimate: una discesa parte quando la quota scende di
     * almeno [DESCENT_MIN_DROP_M] da un massimo e finisce quando risale di
     * almeno [DESCENT_MIN_RECOVERY_M] dal minimo toccato.
     */
    fun countDescents(points: List<SkiPoint>): Int {
        val altitudes = points.mapNotNull { it.altitudeM }
        if (altitudes.size < 2) return 0
        var descents = 0
        var peak = altitudes.first()
        var trough = altitudes.first()
        var descending = false
        for (altitude in altitudes.drop(1)) {
            if (!descending) {
                if (altitude > peak) {
                    peak = altitude
                    trough = altitude
                } else if (peak - altitude >= DESCENT_MIN_DROP_M) {
                    descending = true
                    trough = altitude
                }
            } else {
                if (altitude < trough) {
                    trough = altitude
                } else if (altitude - trough >= DESCENT_MIN_RECOVERY_M) {
                    descents++
                    descending = false
                    peak = altitude
                    trough = altitude
                }
            }
        }
        if (descending) descents++
        return descents
    }

    /** Quota barometrica dalla pressione in hPa (formula dell'atmosfera standard). */
    fun barometricAltitude(pressureHpa: Float): Double {
        if (pressureHpa <= 0f) return 0.0
        return 44330.0 * (1.0 - (pressureHpa / 1013.25).pow(1.0 / 5.255))
    }

    /** Somma le uscite di un giorno in un'unica statistica. */
    fun aggregate(outings: List<SkiOuting>): SkiStats {
        if (outings.isEmpty()) return SkiStats()
        var distance = 0.0
        var moving = 0L
        var total = 0L
        var ascent = 0.0
        var descent = 0.0
        var descents = 0
        var maxSpeed = 0.0
        for (outing in outings) {
            distance += outing.distanceM
            moving += outing.movingMs
            total += outing.totalMs
            ascent += outing.ascentM
            descent += outing.descentM
            descents += outing.descents
            maxSpeed = max(maxSpeed, outing.maxSpeedMps)
        }
        val avg = if (moving > 0L) distance / (moving / 1000.0) else 0.0
        return SkiStats(
            distanceM = distance,
            movingMs = moving,
            totalMs = total,
            maxSpeedMps = maxSpeed,
            avgSpeedMps = avg,
            ascentM = ascent,
            descentM = descent,
            descents = descents,
        )
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = max(0L, ms / 1000)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes.toString().padStart(2, '0')}min"
            minutes > 0 -> "${minutes}min ${seconds.toString().padStart(2, '0')}s"
            else -> "${seconds}s"
        }
    }

    fun formatKm(distanceM: Double): String = String.format(Locale.ITALY, "%.1f", distanceM / 1000.0)

    fun formatKmh(speedMps: Double): String = String.format(Locale.ITALY, "%.1f", speedMps * 3.6)

    fun formatMeters(meters: Double): String = String.format(Locale.ITALY, "%.0f", meters)

    /** Riga compatta con i numeri principali, in italiano. */
    fun statsLine(stats: SkiStats): String = buildString {
        append(formatKm(stats.distanceM)).append(" km")
        append(", dislivello in discesa ").append(formatMeters(stats.descentM)).append(" m")
        append(", in salita ").append(formatMeters(stats.ascentM)).append(" m")
        append(", tempo in movimento ").append(formatDuration(stats.movingMs))
        append(", velocità media ").append(formatKmh(stats.avgSpeedMps)).append(" km/h")
        append(", velocità massima ").append(formatKmh(stats.maxSpeedMps)).append(" km/h")
        if (stats.descents > 0) append(", discese stimate ").append(stats.descents)
    }
}

/** Un'uscita salvata sul telefono. */
data class SkiOuting(
    val id: String,
    val startedAt: Long,
    val endedAt: Long,
    val distanceM: Double,
    val movingMs: Long,
    val totalMs: Long,
    val maxSpeedMps: Double,
    val avgSpeedMps: Double,
    val ascentM: Double,
    val descentM: Double,
    val descents: Int,
    val barometerUsed: Boolean = false,
    val points: List<SkiPoint> = emptyList(),
) {
    val stats: SkiStats
        get() = SkiStats(
            distanceM = distanceM,
            movingMs = movingMs,
            totalMs = totalMs,
            maxSpeedMps = maxSpeedMps,
            avgSpeedMps = avgSpeedMps,
            ascentM = ascentM,
            descentM = descentM,
            descents = descents,
            altitudeM = points.lastOrNull()?.altitudeM,
        )

    val dateKey: String
        get() = Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}

/**
 * Contesto compatto da allegare ai messaggi della chat: dati di oggi e
 * dell'ultima uscita. Vuoto se non ci sono uscite.
 */
fun skiChatContext(
    outings: List<SkiOuting>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    includeLast: Boolean = true,
): String {
    if (outings.isEmpty()) return ""
    val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALY)
    val todayOutings = outings.filter {
        Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() == today
    }
    val sorted = outings.sortedByDescending { it.startedAt }
    val last = sorted.firstOrNull()
    val lines = ArrayList<String>()
    if (todayOutings.isNotEmpty()) {
        lines.add("Dati sci di oggi: " + SkiCalc.statsLine(SkiCalc.aggregate(todayOutings)) + ".")
    }
    if (includeLast && last != null) {
        val date = Instant.ofEpochMilli(last.startedAt).atZone(zone).toLocalDate()
        val label = if (date == today) "Ultima uscita (oggi)" else "Ultima uscita (${date.format(formatter)})"
        lines.add("$label: " + SkiCalc.statsLine(last.stats) + ".")
    }
    return lines.joinToString("\n")
}
