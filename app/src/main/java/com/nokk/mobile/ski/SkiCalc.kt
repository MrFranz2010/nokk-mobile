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
    val skiMs: Long = 0L,
    val liftMs: Long = 0L,
    val pauseMs: Long = 0L,
    val maxDescentM: Double = 0.0,
    val longestDescentM: Double = 0.0,
    val altitudeM: Double? = null,
    val maxAltitudeM: Double? = null,
    val minAltitudeM: Double? = null,
) {
    val distanceKm: Double get() = distanceM / 1000.0
    val maxSpeedKmh: Double get() = maxSpeedMps * 3.6
    val avgSpeedKmh: Double get() = avgSpeedMps * 3.6
}

/** Tipo di tratto durante un'uscita. */
enum class SkiSegmentType { SKI, LIFT, PAUSE }

/** Un tratto continuo della traccia, classificato. */
data class SkiSegment(
    val type: SkiSegmentType,
    val startIndex: Int,
    val endIndex: Int,
    val distanceM: Double = 0.0,
    val verticalM: Double = 0.0,
    val durationMs: Long = 0L,
    val maxSpeedMps: Double = 0.0,
)

/**
 * Calcoli puri dell'uscita sci: nessuna dipendenza da Android, così si
 * provano con tracce finte nei test unitari.
 */
object SkiCalc {
    /** Punti con precisione peggiore di questa soglia si scartano. */
    const val MAX_ACCURACY_M = 100f

    /** Soglie per i salti impossibili: 60 km/h in salita, 144 km/h in discesa. */
    const val MAX_UPHILL_SPEED_MPS = 60.0 / 3.6
    const val MAX_DOWNHILL_SPEED_MPS = 120.0 / 3.6

    /** Oltre 30 m in meno di un secondo è sempre un errore del GPS. */
    const val MAX_INSTANT_DISTANCE_M = 30.0

    /** Finestra breve per la media mobile della posizione mostrata. */
    const val SMOOTHING_WINDOW = 3

    /** Punti più vicini di così si scartano: sono rumore da fermo. */
    const val MIN_POINT_DISTANCE_M = 2.5

    /** Velocità massima plausibile da sci: circa 140 km/h. */
    const val MAX_SPEED_MPS = 138.0 / 3.6

    /** Sotto questa velocità il tempo non conta come "in movimento". */
    const val MIN_MOVING_SPEED_MPS = 0.5

    /** Intervallo massimo tra due punti grezzi per contare il tempo in movimento. */
    const val MAX_MOVING_GAP_MS = 10_000L

    /** Variazione di quota ignorata perché è rumore del sensore. */
    const val ALTITUDE_NOISE_M = 1.0

    /** Dislivello minimo perché una discesa sia contata. */
    const val DESCENT_MIN_DROP_M = 30.0

    /** Risalita minima che chiude una discesa e apre la successiva. */
    const val DESCENT_MIN_RECOVERY_M = 8.0

    // --- Parametri di classificazione multi-segnale (ispirati a Ski Tracker / OpenTracks) ---
    /** Velocità orizzontale sotto la quale si considera pausa (km/h). */
    const val PAUSE_SPEED_THRESHOLD_KMH = 4.0
    /** Durata minima di una pausa per essere un segmento PAUSE (s). */
    const val PAUSE_MIN_DURATION_S = 30.0
    /** Finestra per la velocità media usata nella pausa (punti). */
    const val PAUSE_WINDOW = 10
    /** Finestra per la velocità verticale lisciata (punti). */
    const val SMVR_WINDOW = 15
    /** Soglia di velocità verticale lisciata per classificare LIFT (m/s). */
    const val SMVR_LIFT_THRESHOLD_MPS = 0.08
    /** Durata minima di un segmento per non essere assorbito (s). */
    const val MIN_SEGMENT_DURATION_S = 5.0
    /** Salita minima (m) che fa diventare un run in un lift. */
    const val PLAUSIBILITY_RUN_UPHILL_M = 20.0
    /** Velocità massima di un lift (km/h): oltre, è una discesa. */
    const val PLAUSIBILITY_LIFT_MAX_SPEED_KMH = 50.0
    /** Durata minima (s) per assorbire una pausa corta tra due lift. */
    const val PLAUSIBILITY_LIFT_PAUSE_MERGE_S = 90.0
    /** Velocità minima media (km/h) di un run; sotto, diventa pausa. */
    const val PLAUSIBILITY_RUN_MIN_SPEED_KMH = 3.0
    /** Variazione di direzione minima (gradi) per contare una curva. */
    const val CURVATURE_MIN_ANGLE_DEG = 30.0
    /** Numero di cambi di direzione oltre il quale un lift diventa run. */
    const val LIFT_MAX_DIRECTION_CHANGES = 6

    /** Distanza in metri tra due coordinate (formula dell'emisenoverso). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * earthRadius * asin(min(1.0, sqrt(a)))
    }

    /** Direzione (bearing) in gradi tra due punti. */
    fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(dLon)
        return Math.toDegrees(kotlin.math.atan2(y, x))
    }

    /** Conta i cambi di direzione significativi in un intervallo di punti. */
    fun countDirectionChanges(points: List<SkiPoint>, startIndex: Int, endIndex: Int): Int {
        if (endIndex - startIndex < 2) return 0
        val bearings = ArrayList<Double>()
        for (j in startIndex until endIndex) {
            val dlat = points[j + 1].lat - points[j].lat
            val dlon = points[j + 1].lon - points[j].lon
            if (kotlin.math.abs(dlat) < 1e-8 && kotlin.math.abs(dlon) < 1e-8) continue
            bearings.add(bearing(points[j].lat, points[j].lon, points[j + 1].lat, points[j + 1].lon))
        }
        var changes = 0
        for (j in 1 until bearings.size) {
            var diff = kotlin.math.abs(bearings[j] - bearings[j - 1])
            if (diff > 180.0) diff = 360.0 - diff
            if (diff > CURVATURE_MIN_ANGLE_DEG) changes++
        }
        return changes
    }

    private fun SkiPoint.isImprecise(): Boolean = accuracyM > 0f && accuracyM > MAX_ACCURACY_M

    /** Dice se il salto tra due punti è impossibile (velocità assurda). */
    fun isJump(previous: SkiPoint?, candidate: SkiPoint): Boolean {
        if (previous == null) return false
        if (candidate.isImprecise()) return false
        val dt = candidate.timeMs - previous.timeMs
        if (dt <= 0L) return false
        val distance = distanceMeters(previous.lat, previous.lon, candidate.lat, candidate.lon)
        if (dt < 1000L && distance > MAX_INSTANT_DISTANCE_M) return true
        val speed = distance / (dt / 1000.0)
        val uphill = (candidate.altitudeM ?: previous.altitudeM ?: 0.0) >=
            (previous.altitudeM ?: candidate.altitudeM ?: 0.0)
        val limit = if (uphill) MAX_UPHILL_SPEED_MPS else MAX_DOWNHILL_SPEED_MPS
        return speed > limit
    }

    /** Dice se il punto va tenuto, dato l'ultimo punto accettato. */
    fun accept(previous: SkiPoint?, candidate: SkiPoint): Boolean {
        if (candidate.isImprecise()) return false
        if (previous == null) return true
        val dt = candidate.timeMs - previous.timeMs
        if (dt <= 0L) return false
        val distance = distanceMeters(previous.lat, previous.lon, candidate.lat, candidate.lon)
        if (distance < MIN_POINT_DISTANCE_M) return false
        if (isJump(previous, candidate)) return false
        return true
    }

    /**
     * Tiene solo i punti validi. I salti impossibili vengono tenuti da parte e
     * accettati solo se i punti successivi li confermano più volte.
     */
    fun filter(points: List<SkiPoint>): List<SkiPoint> {
        val accepted = ArrayList<SkiPoint>()
        var pending: SkiPoint? = null
        var pendingCount = 0
        for (point in points) {
            if (point.isImprecise()) {
                pending = null
                pendingCount = 0
                continue
            }
            if (accepted.isEmpty()) {
                if (pending == null) accepted.add(point) else {
                    pending = null
                    pendingCount = 0
                    accepted.add(point)
                }
                continue
            }
            val last = accepted.last()
            if (pending == null) {
                if (accept(last, point)) {
                    accepted.add(point)
                } else if (isJump(last, point)) {
                    pending = point
                    pendingCount = 1
                }
            } else {
                val p = pending!!
                if (accept(last, point)) {
                    pending = null
                    pendingCount = 0
                    accepted.add(point)
                } else if (isJump(p, point)) {
                    pending = point
                    pendingCount = 1
                } else if (accept(p, point)) {
                    pendingCount++
                    if (pendingCount >= 2) {
                        accepted.add(p)
                        pending = null
                        pendingCount = 0
                        val newLast = accepted.last()
                        if (accept(newLast, point)) accepted.add(point)
                        else if (isJump(newLast, point)) {
                            pending = point
                            pendingCount = 1
                        }
                    }
                }
            }
        }
        return accepted
    }

    /** Media mobile breve per la posizione mostrata (pochi secondi di ritardo). */
    fun smooth(points: List<SkiPoint>, window: Int = SMOOTHING_WINDOW): List<SkiPoint> {
        if (window < 2 || points.isEmpty()) return points
        val result = ArrayList<SkiPoint>(points.size)
        for (i in points.indices) {
            val start = max(0, i - window + 1)
            val slice = points.subList(start, i + 1)
            val lat = slice.map { it.lat }.average()
            val lon = slice.map { it.lon }.average()
            result.add(points[i].copy(lat = lat, lon = lon))
        }
        return result
    }

    /** Lisciatura leggera della quota (media mobile) per ridurre il rumore. */
    fun smoothAltitude(points: List<SkiPoint>, window: Int = SMOOTHING_WINDOW): List<SkiPoint> {
        if (window < 2 || points.isEmpty()) return points
        val result = ArrayList<SkiPoint>(points.size)
        for (i in points.indices) {
            val start = max(0, i - window + 1)
            val slice = points.subList(start, i + 1)
            val alt = slice.mapNotNull { it.altitudeM }.takeIf { it.isNotEmpty() }?.average()
            result.add(points[i].copy(altitudeM = alt ?: points[i].altitudeM))
        }
        return result
    }

    /** Alias per i chiamanti e per i test. */
    fun smoothAltitudes(points: List<SkiPoint>, window: Int = SMOOTHING_WINDOW): List<SkiPoint> =
        smoothAltitude(points, window)

    /**
     * Corregge i buchi GPS (tunnel, cabinovie): quando il segnale si perde il
     * telefono resta fermo, poi ricompare con un salto enorme. Si interpola
     * linearmente lat/lon/quota tra l'ultimo punto buono e il primo dopo il
     * salto, distribuendo il movimento nel tempo. Non conta km finti.
     */
    fun interpolateGpsGaps(points: List<SkiPoint>): List<SkiPoint> {
        return fixGpsJumps(points)
    }

    fun fixGpsJumps(points: List<SkiPoint>): List<SkiPoint> {
        return correctGpsJumps(points)
    }

    fun correctGpsJumps(points: List<SkiPoint>): List<SkiPoint> {
        return bridgeGpsGaps(points)
    }

    fun bridgeGpsGaps(points: List<SkiPoint>): List<SkiPoint> {
        if (points.size < 5) return points.toList()
        val jumpThresholdMps = MAX_DOWNHILL_SPEED_MPS * 1.25 // 150 km/h circa
        val jumpMinDistanceM = 80.0
        val stuckSpeedMps = 0.5
        val result = points.map { it.copy() }.toMutableList()
        val n = result.size

        // velocità e distanze grezze
        val rawSpeeds = DoubleArray(n)
        val rawDists = DoubleArray(n)
        for (i in 1 until n) {
            val dt = ((result[i].timeMs - result[i - 1].timeMs) / 1000.0).coerceAtLeast(0.1)
            val d = distanceMeters(result[i - 1].lat, result[i - 1].lon, result[i].lat, result[i].lon)
            rawDists[i] = d
            rawSpeeds[i] = d / dt
        }

        val jumpIndices = ArrayList<Int>()
        for (i in 1 until n) {
            if (rawSpeeds[i] > jumpThresholdMps && rawDists[i] > jumpMinDistanceM) jumpIndices.add(i)
        }
        if (jumpIndices.isEmpty()) return result

        val processed = HashSet<Int>()
        for (ji in jumpIndices) {
            if (ji in processed) continue
            // trova inizio "stuck"
            var stuckStart = ji
            for (k in (ji - 1) downTo max(1, ji - 300)) {
                if (rawSpeeds[k] <= stuckSpeedMps) stuckStart = k else break
            }
            // trova fine salto
            var jumpEnd = ji
            for (k in (ji + 1) until min(n, ji + 5)) {
                if (rawSpeeds[k] > jumpThresholdMps * 0.3) {
                    jumpEnd = k
                    processed.add(k)
                } else break
            }
            jumpEnd = min(jumpEnd + 2, n - 2)
            val anchorBefore = max(0, stuckStart - 1)
            val anchorAfter = min(n - 1, jumpEnd + 1)
            if (anchorBefore == anchorAfter) continue
            val totalSeconds = (result[anchorAfter].timeMs - result[anchorBefore].timeMs) / 1000.0
            if (totalSeconds <= 0.0) continue

            for (j in (anchorBefore + 1) until anchorAfter) {
                val elapsed = (result[j].timeMs - result[anchorBefore].timeMs) / 1000.0
                val frac = (elapsed / totalSeconds).coerceIn(0.0, 1.0)
                val newLat = result[anchorBefore].lat + frac * (result[anchorAfter].lat - result[anchorBefore].lat)
                val newLon = result[anchorBefore].lon + frac * (result[anchorAfter].lon - result[anchorBefore].lon)
                val a0 = result[anchorBefore].altitudeM
                val a1 = result[anchorAfter].altitudeM
                val newAlt = if (a0 != null && a1 != null) a0 + frac * (a1 - a0) else result[j].altitudeM
                result[j] = result[j].copy(lat = newLat, lon = newLon, altitudeM = newAlt)
            }
        }
        return result
    }

    fun detectGpsJumps(points: List<SkiPoint>): List<Int> {
        if (points.size < 2) return emptyList()
        val out = ArrayList<Int>()
        for (i in 1 until points.size) {
            val dt = (points[i].timeMs - points[i - 1].timeMs) / 1000.0
            if (dt <= 0) continue
            val d = distanceMeters(points[i - 1].lat, points[i - 1].lon, points[i].lat, points[i].lon)
            if (d / dt > MAX_DOWNHILL_SPEED_MPS * 1.25 && d > 80.0) out.add(i)
        }
        return out
    }

    /** Classifica la traccia in tratti sci, risalita in impianto e pausa. */
    fun segmentTrack(rawPoints: List<SkiPoint>): List<SkiSegment> {
        val points = smoothAltitude(filter(rawPoints))
        if (points.size < 2) return emptyList()
        val n = points.size

        // --- 1. Pausa: velocità media sotto soglia per durata sufficiente ---
        val labels = Array(n) { "active" }
        val speedsKmh = DoubleArray(n)
        for (i in 0 until n) {
            val gpsSpeed = points[i].speedMps
            if (gpsSpeed != null && gpsSpeed >= 0f) {
                speedsKmh[i] = gpsSpeed * 3.6
            } else if (i == 0) {
                speedsKmh[i] = 0.0
            } else {
                val dt = (points[i].timeMs - points[i - 1].timeMs) / 1000.0
                if (dt <= 0) speedsKmh[i] = 0.0
                else {
                    val d = distanceMeters(points[i - 1].lat, points[i - 1].lon, points[i].lat, points[i].lon)
                    speedsKmh[i] = (d / dt) * 3.6
                }
            }
        }
        // Pausa: si usa la velocità del singolo punto (GPS se disponibile), non
        // la media su finestra, per non perdere le soste con punti radi.
        for (i in 0 until n) {
            if (speedsKmh[i] < PAUSE_SPEED_THRESHOLD_KMH) labels[i] = "pause_candidate"
        }
        // consolida pause candidate
        var i = 0
        while (i < n) {
            if (labels[i] == "pause_candidate") {
                val start = i
                while (i < n && labels[i] == "pause_candidate") i++
                val end = i - 1
                val duration = (points[end].timeMs - points[start].timeMs) / 1000.0
                if (duration >= PAUSE_MIN_DURATION_S) {
                    for (j in start..end) labels[j] = "break"
                } else {
                    for (j in start..end) labels[j] = "active"
                }
            } else i++
        }

        // --- 2. Velocità verticale lisciata per lift/run ---
        val vr = DoubleArray(n)
        for (idx in 1 until n) {
            val dt = (points[idx].timeMs - points[idx - 1].timeMs) / 1000.0
            if (dt > 0) {
                val a0 = points[idx - 1].altitudeM
                val a1 = points[idx].altitudeM
                if (a0 != null && a1 != null) vr[idx] = (a1 - a0) / dt
            }
        }
        val halfW = SMVR_WINDOW / 2
        val smvr = DoubleArray(n)
        for (idx in 0 until n) {
            val start = max(0, idx - halfW)
            val end = min(n, idx + halfW + 1)
            var sum = 0.0
            for (j in start until end) sum += vr[j]
            smvr[idx] = sum / (end - start).coerceAtLeast(1)
        }
        for (idx in 0 until n) {
            if (labels[idx] == "active") {
                labels[idx] = if (smvr[idx] > SMVR_LIFT_THRESHOLD_MPS) "lift" else "run"
            }
        }

        // --- 3. Blocchi contigui ---
        val rawSegments = labelsToSegments(labels, points)

        // --- 4. Plausibilità ---
        val checked = plausibilityChecks(rawSegments, points)

        // --- 5. Assorbi segmenti corti ---
        val absorbed = absorbShortSegments(checked, points)

        // --- 6. Unisci vicini uguali ---
        val merged = mergeSameNeighbors(absorbed)

        // --- 7. Unisci pause corte tra due lift nel lift ---
        val enforced = enforceLiftRunPattern(merged, points)

        // --- 8. Costruisci SkiSegment con indici nei punti filtrati ---
        val result = ArrayList<SkiSegment>()
        for (seg in enforced) {
            val si = seg.startIdx
            val ei = seg.endIdx
            if (si > ei) continue
            var dist = 0.0
            var vert = 0.0
            var dur = 0L
            var maxSp = 0.0
            for (j in si until ei) {
                val d = distanceMeters(points[j].lat, points[j].lon, points[j + 1].lat, points[j + 1].lon)
                dist += d
                val dt = points[j + 1].timeMs - points[j].timeMs
                if (dt > 0) {
                    val sp = (d / (dt / 1000.0)).coerceAtMost(MAX_SPEED_MPS)
                    if (sp > maxSp) maxSp = sp
                }
                val a0 = points[j].altitudeM
                val a1 = points[j + 1].altitudeM
                if (a0 != null && a1 != null) vert += a1 - a0
                dur += (points[j + 1].timeMs - points[j].timeMs).coerceAtLeast(0L)
            }
            val type = when (seg.type) {
                "lift" -> SkiSegmentType.LIFT
                "break" -> SkiSegmentType.PAUSE
                else -> SkiSegmentType.SKI
            }
            result.add(SkiSegment(type, si, ei, dist, vert, dur, maxSp))
        }
        return result
    }

    // Alias per i chiamanti e per i test.
    fun segment(points: List<SkiPoint>): List<SkiSegment> = segmentTrack(points)
    fun segments(points: List<SkiPoint>): List<SkiSegment> = segmentTrack(points)
    fun classifySegments(points: List<SkiPoint>): List<SkiSegment> = segmentTrack(points)
    fun classifyTrack(points: List<SkiPoint>): List<SkiSegment> = segmentTrack(points)

    // --- helper data class for internal segment ---
    private data class Seg(var type: String, var startIdx: Int, var endIdx: Int)

    private fun labelsToSegments(labels: Array<String>, points: List<SkiPoint>): ArrayList<Seg> {
        val out = ArrayList<Seg>()
        var i = 0
        val n = labels.size
        while (i < n) {
            val t = labels[i]
            val start = i
            while (i < n && labels[i] == t) i++
            out.add(Seg(t, start, i - 1))
        }
        return out
    }

    private fun plausibilityChecks(segments: ArrayList<Seg>, points: List<SkiPoint>): ArrayList<Seg> {
        val out = ArrayList(segments)
        for (seg in out) {
            val si = seg.startIdx
            val ei = seg.endIdx
            if (si >= ei) continue
            val eleDelta = (points[ei].altitudeM ?: 0.0) - (points[si].altitudeM ?: 0.0)
            val duration = (points[ei].timeMs - points[si].timeMs) / 1000.0
            if (duration <= 0) continue
            val segSpeeds = ArrayList<Double>()
            for (j in si..ei) {
                if (j == 0) continue
                val dt = (points[j].timeMs - points[j - 1].timeMs) / 1000.0
                if (dt <= 0) continue
                val d = distanceMeters(points[j - 1].lat, points[j - 1].lon, points[j].lat, points[j].lon)
                segSpeeds.add((d / dt) * 3.6)
            }
            val avgSpeed = if (segSpeeds.isEmpty()) 0.0 else segSpeeds.average()
            val maxSpeed = if (segSpeeds.isEmpty()) 0.0 else segSpeeds.maxOrNull() ?: 0.0
            // run che sale troppo -> lift
            if (seg.type == "run" && eleDelta > PLAUSIBILITY_RUN_UPHILL_M) seg.type = "lift"
            // lift troppo veloce -> run
            if (seg.type == "lift" && maxSpeed > PLAUSIBILITY_LIFT_MAX_SPEED_KMH) seg.type = "run"
            // lift che scende -> run
            if (seg.type == "lift" && eleDelta < -30.0) seg.type = "run"
            // lift con poca salita su lunga durata -> pausa
            if (seg.type == "lift" && duration > 120.0) {
                val vertRate = eleDelta / duration
                if (vertRate < 0.05 && eleDelta < 50.0) seg.type = "break"
            }
            // run molto lento -> pausa
            if (seg.type == "run" && avgSpeed < PLAUSIBILITY_RUN_MIN_SPEED_KMH && duration > 60.0) {
                seg.type = "break"
            }
            // lift con troppe curve -> run
            if (seg.type == "lift") {
                val changes = countDirectionChanges(points, si, ei)
                if (changes > LIFT_MAX_DIRECTION_CHANGES) seg.type = "run"
            }
        }
        return out
    }

    private fun absorbShortSegments(segments: ArrayList<Seg>, points: List<SkiPoint>): ArrayList<Seg> {
        val out = ArrayList(segments)
        var changed = true
        while (changed && out.size > 1) {
            changed = false
            var idx = 0
            while (idx < out.size) {
                val seg = out[idx]
                val si = seg.startIdx
                val ei = seg.endIdx
                val dur = (points[ei].timeMs - points[si].timeMs) / 1000.0
                if (dur < MIN_SEGMENT_DURATION_S) {
                    if (idx > 0) {
                        out[idx - 1].endIdx = seg.endIdx
                    } else if (idx < out.size - 1) {
                        out[idx + 1].startIdx = seg.startIdx
                    }
                    out.removeAt(idx)
                    changed = true
                    break
                }
                idx++
            }
        }
        return out
    }

    private fun mergeSameNeighbors(segments: ArrayList<Seg>): ArrayList<Seg> {
        if (segments.isEmpty()) return segments
        val merged = ArrayList<Seg>()
        merged.add(Seg(segments[0].type, segments[0].startIdx, segments[0].endIdx))
        for (seg in segments.drop(1)) {
            if (seg.type == merged.last().type) {
                merged.last().endIdx = seg.endIdx
            } else {
                merged.add(Seg(seg.type, seg.startIdx, seg.endIdx))
            }
        }
        return merged
    }

    private fun enforceLiftRunPattern(segments: ArrayList<Seg>, points: List<SkiPoint>): ArrayList<Seg> {
        if (segments.size < 3) return segments
        val out = ArrayList(segments)
        var changed = true
        while (changed) {
            changed = false
            for (idx in 1 until out.size - 1) {
                if (out[idx].type == "break" && out[idx - 1].type == "lift" && out[idx + 1].type == "lift") {
                    val dur = (points[out[idx].endIdx].timeMs - points[out[idx].startIdx].timeMs) / 1000.0
                    if (dur < PLAUSIBILITY_LIFT_PAUSE_MERGE_S) {
                        out[idx].type = "lift"
                        // merge
                        val merged = mergeSameNeighbors(out)
                        out.clear()
                        out.addAll(merged)
                        changed = true
                        break
                    }
                }
            }
        }
        return out
    }

    fun analyze(rawPoints: List<SkiPoint>): SkiStats {
        val points = filter(rawPoints)
        if (points.isEmpty()) return SkiStats()
        val first = points.first()
        val last = points.last()

        val segments = segmentTrack(rawPoints)
        val skiSegments = segments.filter { it.type == SkiSegmentType.SKI }
        val liftSegments = segments.filter { it.type == SkiSegmentType.LIFT }
        val pauseSegments = segments.filter { it.type == SkiSegmentType.PAUSE }

        // Tempi per tipo di tratto: si calcolano sui punti grezzi, usando la
        // velocità GPS quando disponibile per riconoscere le pause.
        var skiMs = 0L
        var liftMs = 0L
        var pauseMs = 0L
        for (index in 1 until rawPoints.size) {
            val prev = rawPoints[index - 1]
            val next = rawPoints[index]
            if (prev.isImprecise() || next.isImprecise()) continue
            val dt = next.timeMs - prev.timeMs
            if (dt <= 0L || dt > 300_000L) continue
            if (dt < 1000L) continue
            val d = distanceMeters(prev.lat, prev.lon, next.lat, next.lon)
            val speedMps = if (next.speedMps != null && next.speedMps!! >= 0f) next.speedMps!!.toDouble() else d / (dt / 1000.0)
            if (speedMps > MAX_DOWNHILL_SPEED_MPS) continue
            val prevAlt = prev.altitudeM
            val nextAlt = next.altitudeM
            val dv = if (prevAlt != null && nextAlt != null) nextAlt - prevAlt else 0.0
            if (dv > ALTITUDE_NOISE_M) {
                liftMs += dt
            } else if (speedMps < (PAUSE_SPEED_THRESHOLD_KMH / 3.6) || d < MIN_POINT_DISTANCE_M) {
                pauseMs += dt
            } else {
                skiMs += dt
            }
        }

        // Discese significative (>= 30 m): usate per i numeri principali su
        // tracce lunghe (uscite reali), per escludere piano e rumore.
        val descentSkiSegments = skiSegments.filter { it.verticalM <= -DESCENT_MIN_DROP_M }
        val useSegmentNumbers = points.size >= 50 && descentSkiSegments.isNotEmpty()

        // Punto-per-punto (fallback per tracce corte e test sintetici).
        var pointAscentM = 0.0
        var pointDescentM = 0.0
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
                pointAscentM += delta
                reference = altitude
            } else if (delta <= -ALTITUDE_NOISE_M) {
                pointDescentM += -delta
                reference = altitude
            }
        }
        val distanceM = if (useSegmentNumbers) descentSkiSegments.sumOf { it.distanceM }
            else skiSegments.sumOf { it.distanceM }
        val descentM = if (useSegmentNumbers) descentSkiSegments.sumOf { -it.verticalM }
            else pointDescentM
        val ascentM = if (useSegmentNumbers) liftSegments.sumOf { if (it.verticalM > 0.0) it.verticalM else 0.0 }
            else pointAscentM

        val descents = countDescents(points)

        val maxDescentM = descentSkiSegments.maxOfOrNull { -it.verticalM } ?: 0.0
        val longestDescentM = descentSkiSegments.maxOfOrNull { it.distanceM } ?: 0.0

        // Velocità massima lisciata su 3 punti, solo sui punti classificati sci.
        val isSkiPoint = BooleanArray(points.size)
        for (seg in skiSegments) {
            for (idx in seg.startIndex..seg.endIndex) {
                if (idx in points.indices) isSkiPoint[idx] = true
            }
        }
        val filteredSpeeds = DoubleArray(points.size)
        for (index in 1 until points.size) {
            val prev = points[index - 1]
            val next = points[index]
            val dt = next.timeMs - prev.timeMs
            if (dt <= 0L || dt < 1000L) {
                filteredSpeeds[index] = 0.0
                continue
            }
            val d = distanceMeters(prev.lat, prev.lon, next.lat, next.lon)
            filteredSpeeds[index] = (d / (dt / 1000.0)).coerceAtMost(MAX_DOWNHILL_SPEED_MPS)
        }
        var maxSpeedMps = 0.0
        var currentSpeedMps = 0.0
        for (index in 1 until points.size) {
            if (!isSkiPoint[index]) continue
            val prev = points[index - 1]
            val next = points[index]
            val dt = next.timeMs - prev.timeMs
            if (dt <= 0L || dt < 1000L) continue
            val d = distanceMeters(prev.lat, prev.lon, next.lat, next.lon)
            val speed = d / (dt / 1000.0)
            if (speed > MAX_DOWNHILL_SPEED_MPS) continue
            if (speed < MIN_MOVING_SPEED_MPS || d < MIN_POINT_DISTANCE_M) continue
            currentSpeedMps = min(speed, MAX_SPEED_MPS)
            val i0 = max(0, index - 1)
            val i2 = min(points.size - 1, index + 1)
            var smoothed = 0.0
            var cnt = 0
            for (k in i0..i2) {
                if (filteredSpeeds.getOrElse(k) { 0.0 } > 0.0) {
                    smoothed += filteredSpeeds[k]
                    cnt++
                }
            }
            val peakSpeed = if (cnt >= 2) smoothed / cnt else 0.0
            if (peakSpeed > maxSpeedMps && peakSpeed <= MAX_SPEED_MPS) maxSpeedMps = peakSpeed
        }

        val movingMs = skiMs + liftMs
        val movingForAvg = if (skiMs > 0L) skiMs else movingMs
        val avgMps = if (movingForAvg > 0L) distanceM / (movingForAvg / 1000.0) else 0.0

        return SkiStats(
            distanceM = distanceM,
            movingMs = movingMs,
            totalMs = max(0L, last.timeMs - first.timeMs),
            maxSpeedMps = maxSpeedMps,
            avgSpeedMps = avgMps,
            currentSpeedMps = currentSpeedMps,
            ascentM = ascentM,
            descentM = descentM,
            descents = descents,
            skiMs = skiMs,
            liftMs = liftMs,
            pauseMs = pauseMs,
            maxDescentM = maxDescentM,
            longestDescentM = longestDescentM,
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
        // Quota lisciata per ridurre i falsi positivi da rumore.
        val rawAlt = points.map { it.altitudeM }
        val altitudes = rawAlt.mapIndexed { i, a ->
            val start = max(0, i - 2)
            val slice = rawAlt.subList(start, i + 1).filterNotNull()
            if (slice.isEmpty()) a else slice.average()
        }.filterNotNull()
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

    /** Stato attuale della sessione, ricavato dall'ultimo segmento della traccia. */
    fun currentSkiState(points: List<SkiPoint>): SkiSegmentType {
        val segs = segmentTrack(points)
        return segs.lastOrNull()?.type ?: SkiSegmentType.PAUSE
    }

    /** Dice se una traccia è una sessione valida (non fantasma). */
    fun isValidSession(points: List<SkiPoint>): Boolean {
        val filtered = filter(points)
        if (filtered.size < 2) return false
        val totalMs = filtered.last().timeMs - filtered.first().timeMs
        if (totalMs < 10_000L) return false
        val stats = analyze(filtered)
        return stats.distanceM > 0.0
    }

    /** Dice se una traccia è una sessione fantasma da scartare. */
    fun isGhostSession(points: List<SkiPoint>): Boolean = !isValidSession(points)

    /** Alias per i test. */
    fun reanalyzeOuting(outing: SkiOuting): SkiOuting? = reanalyze(outing)

    /** Ricalcola un'uscita già salvata con l'algoritmo attuale; null se fantasma. */
    fun reanalyze(outing: SkiOuting): SkiOuting? {
        if (outing.points.size < 2) {
            return if (outing.totalMs >= 10_000L && outing.distanceM > 0.0) outing else null
        }
        // Normalizza la quota: le uscite vecchie possono avere solo la quota GPS.
        val normalizedPoints = outing.points.map { point ->
            if (point.altitudeM == null && point.gpsAltitudeM != null) point.copy(altitudeM = point.gpsAltitudeM)
            else point
        }
        val stats = analyze(normalizedPoints)
        if (stats.distanceM <= 0.0 || stats.totalMs < 10_000L) return null
        return outing.copy(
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
            // La traccia originale resta intatta: non rifiltrare i punti già salvati.
            points = normalizedPoints,
        )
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
        var ski = 0L
        var lift = 0L
        var pause = 0L
        var maxDescent = 0.0
        var longestDescent = 0.0
        for (outing in outings) {
            distance += outing.distanceM
            moving += outing.movingMs
            total += outing.totalMs
            ascent += outing.ascentM
            descent += outing.descentM
            descents += outing.descents
            maxSpeed = max(maxSpeed, outing.maxSpeedMps)
            ski += outing.skiMs
            lift += outing.liftMs
            pause += outing.pauseMs
            maxDescent = max(maxDescent, outing.maxDescentM)
            longestDescent = max(longestDescent, outing.longestDescentM)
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
            skiMs = ski,
            liftMs = lift,
            pauseMs = pause,
            maxDescentM = maxDescent,
            longestDescentM = longestDescent,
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
    val skiMs: Long = 0L,
    val liftMs: Long = 0L,
    val pauseMs: Long = 0L,
    val maxDescentM: Double = 0.0,
    val longestDescentM: Double = 0.0,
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
            skiMs = skiMs,
            liftMs = liftMs,
            pauseMs = pauseMs,
            maxDescentM = maxDescentM,
            longestDescentM = longestDescentM,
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
