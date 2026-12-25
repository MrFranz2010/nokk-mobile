package com.nokk.mobile.ski

/** Un record personale: valore, uscita in cui è stato fatto, data. */
data class SkiRecord(
    val value: Double,
    val outingId: String,
    val atMs: Long,
)

/** I record personali calcolati da tutte le uscite salvate. */
data class SkiRecords(
    val maxDistanceM: SkiRecord? = null,
    val maxAscentM: SkiRecord? = null,
    val maxSpeedMps: SkiRecord? = null,
    val longestDescentM: SkiRecord? = null,
) {
    val isEmpty: Boolean
        get() = maxDistanceM == null && maxAscentM == null &&
            maxSpeedMps == null && longestDescentM == null
}

/** Vero se l'uscita ha una quota (barometrica o GPS) o un dislivello calcolato. */
fun SkiOuting.hasAltitudeData(): Boolean =
    points.any { it.altitudeM != null || it.gpsAltitudeM != null } ||
        ascentM > 0.0 || descentM > 0.0

/**
 * Dislivello in metri della discesa più lunga di una traccia: da un massimo
 * si scende finché non si risale, come per il conteggio delle discese
 * ([SkiCalc.countDescents]), e si tiene la discesa con il dislivello maggiore.
 */
fun longestDescentM(points: List<SkiPoint>): Double {
    val altitudes = points.mapNotNull { it.altitudeM }
    if (altitudes.size < 2) return 0.0
    var best = 0.0
    var peak = altitudes.first()
    var trough = altitudes.first()
    var descending = false
    for (altitude in altitudes.drop(1)) {
        if (!descending) {
            if (altitude > peak) {
                peak = altitude
                trough = altitude
            } else if (peak - altitude >= SkiCalc.DESCENT_MIN_DROP_M) {
                descending = true
                trough = altitude
            }
        } else {
            if (altitude < trough) {
                trough = altitude
            } else if (altitude - trough >= SkiCalc.DESCENT_MIN_RECOVERY_M) {
                best = maxOf(best, peak - trough)
                descending = false
                peak = altitude
                trough = altitude
            }
        }
    }
    if (descending) best = maxOf(best, peak - trough)
    return best
}

/** Vero se la traccia ha almeno due quote per calcolare la discesa più lunga. */
fun SkiOuting.hasDescentTrack(): Boolean =
    points.count { it.altitudeM != null } >= 2

/**
 * Calcola i record personali da tutte le uscite salvate. A pari valore resta
 * il primo record trovato. Un dato assente o a zero non diventa un record.
 */
fun computeSkiRecords(outings: List<SkiOuting>): SkiRecords {
    var distance: SkiRecord? = null
    var ascent: SkiRecord? = null
    var speed: SkiRecord? = null
    var descent: SkiRecord? = null
    for (outing in outings) {
        if (outing.distanceM > 0.0 && outing.distanceM > (distance?.value ?: 0.0)) {
            distance = SkiRecord(outing.distanceM, outing.id, outing.startedAt)
        }
        if (outing.ascentM > 0.0 && outing.ascentM > (ascent?.value ?: 0.0)) {
            ascent = SkiRecord(outing.ascentM, outing.id, outing.startedAt)
        }
        if (outing.maxSpeedMps > 0.0 && outing.maxSpeedMps <= SkiCalc.MAX_SPEED_MPS &&
            outing.maxSpeedMps > (speed?.value ?: 0.0)) {
            speed = SkiRecord(outing.maxSpeedMps, outing.id, outing.startedAt)
        }
        if (outing.hasDescentTrack()) {
            val value = longestDescentM(outing.points)
            if (value > 0.0 && value > (descent?.value ?: 0.0)) {
                descent = SkiRecord(value, outing.id, outing.startedAt)
            }
        }
    }
    return SkiRecords(distance, ascent, speed, descent)
}
