package com.nokk.mobile.ski

/** Riquadro geografico che contiene una traccia. */
data class SkiBox(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
)

/**
 * Calcoli puri per la mappa della sezione Sci: nessuna dipendenza da Android,
 * così si provano con tracce finte nei test unitari.
 */
object SkiMapCalc {
    /** Punti massimi disegnati sulla mappa: una traccia lunga resta leggera. */
    const val MAX_MAP_POINTS = 600

    /** Riquadro che contiene tutti i punti; null se non ci sono punti. */
    fun bounds(points: List<SkiPoint>): SkiBox? {
        if (points.isEmpty()) return null
        var minLat = points[0].lat
        var maxLat = points[0].lat
        var minLon = points[0].lon
        var maxLon = points[0].lon
        for (point in points) {
            if (point.lat < minLat) minLat = point.lat
            if (point.lat > maxLat) maxLat = point.lat
            if (point.lon < minLon) minLon = point.lon
            if (point.lon > maxLon) maxLon = point.lon
        }
        return SkiBox(minLat, maxLat, minLon, maxLon)
    }

    /**
     * Riduce una traccia lunga a circa [maxPoints] punti, tenendo il primo e
     * l'ultimo. Le tracce corte tornano invariate.
     */
    fun sampleForMap(points: List<SkiPoint>, maxPoints: Int = MAX_MAP_POINTS): List<SkiPoint> {
        if (maxPoints < 2 || points.size <= maxPoints) return points
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        val result = ArrayList<SkiPoint>(maxPoints)
        var lastIndex = -1
        for (position in 0 until maxPoints) {
            val index = Math.round(position * step).toInt().coerceIn(0, points.lastIndex)
            if (index == lastIndex) continue
            result.add(points[index])
            lastIndex = index
        }
        return result
    }
}
