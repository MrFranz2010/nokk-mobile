package com.nokk.mobile.ski

import kotlin.math.roundToInt

private const val MISSING = "non disponibile"

/** Una riga del confronto tra due uscite. */
data class SkiCompareRow(
    val label: String,
    val left: String,
    val right: String,
    val difference: String,
)

/**
 * Confronto semplice tra due uscite: valori affiancati e differenza
 * percentuale della prima uscita (A) rispetto alla seconda (B).
 * Se un dato manca, al suo posto c'è "non disponibile".
 */
fun compareOutings(left: SkiOuting, right: SkiOuting): List<SkiCompareRow> {
    val distanceL = left.distanceM.takeIf { it > 0.0 }
    val distanceR = right.distanceM.takeIf { it > 0.0 }
    val elevationL = left.descentM.takeIf { left.hasAltitudeData() }
    val elevationR = right.descentM.takeIf { right.hasAltitudeData() }
    val durationL = left.movingMs.takeIf { it > 0L }
    val durationR = right.movingMs.takeIf { it > 0L }
    val averageL = left.avgSpeedMps.takeIf { it > 0.0 }
    val averageR = right.avgSpeedMps.takeIf { it > 0.0 }
    val maxL = left.maxSpeedMps.takeIf { it > 0.0 }
    val maxR = right.maxSpeedMps.takeIf { it > 0.0 }
    return listOf(
        SkiCompareRow(
            label = "Distanza",
            left = distanceL?.let { "${SkiCalc.formatKm(it)} km" } ?: MISSING,
            right = distanceR?.let { "${SkiCalc.formatKm(it)} km" } ?: MISSING,
            difference = percentDifference(distanceL, distanceR),
        ),
        SkiCompareRow(
            label = "Dislivello in discesa",
            left = elevationL?.let { "${SkiCalc.formatMeters(it)} m" } ?: MISSING,
            right = elevationR?.let { "${SkiCalc.formatMeters(it)} m" } ?: MISSING,
            difference = percentDifference(elevationL, elevationR),
        ),
        SkiCompareRow(
            label = "Durata",
            left = durationL?.let { SkiCalc.formatDuration(it) } ?: MISSING,
            right = durationR?.let { SkiCalc.formatDuration(it) } ?: MISSING,
            difference = percentDifference(durationL?.toDouble(), durationR?.toDouble()),
        ),
        SkiCompareRow(
            label = "Velocità media",
            left = averageL?.let { "${SkiCalc.formatKmh(it)} km/h" } ?: MISSING,
            right = averageR?.let { "${SkiCalc.formatKmh(it)} km/h" } ?: MISSING,
            difference = percentDifference(averageL, averageR),
        ),
        SkiCompareRow(
            label = "Velocità massima",
            left = maxL?.let { "${SkiCalc.formatKmh(it)} km/h" } ?: MISSING,
            right = maxR?.let { "${SkiCalc.formatKmh(it)} km/h" } ?: MISSING,
            difference = percentDifference(maxL, maxR),
        ),
    )
}

/**
 * Differenza in percentuale di [left] rispetto a [right], arrotondata:
 * "+12%", "-8%", "0%". "non disponibile" se manca un dato o [right] è zero.
 */
fun percentDifference(left: Double?, right: Double?): String {
    if (left == null || right == null || right == 0.0) return MISSING
    val rounded = ((left - right) / right * 100.0).roundToInt()
    return when {
        rounded > 0 -> "+$rounded%"
        rounded < 0 -> "$rounded%"
        else -> "0%"
    }
}
