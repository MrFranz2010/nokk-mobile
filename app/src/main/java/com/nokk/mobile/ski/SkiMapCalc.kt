package com.nokk.mobile.ski

/** Riquadro geografico che contiene una traccia. */
data class SkiBox(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
)

/** Punto geografico semplice per i disegni della mappa. */
data class SkiGeoPoint(val lat: Double, val lon: Double)

/**
 * Calcoli puri per la mappa della sezione Sci: nessuna dipendenza da Android,
 * così si provano con tracce finte nei test unitari.
 */
object SkiMapCalc {
    /** Punti massimi disegnati sulla mappa: una traccia lunga resta leggera. */
    const val MAX_MAP_POINTS = 1500

    private const val METERS_PER_DEGREE_LAT = 111_320.0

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

    /**
     * Cerchio approssimato con [steps] punti intorno a ([lat], [lon]) con
     * raggio [accuracyM] metri: serve per il cerchio di precisione del GPS.
     * Lista vuota se il raggio non è valido.
     */
    fun accuracyCircle(
        lat: Double,
        lon: Double,
        accuracyM: Double,
        steps: Int = 48,
    ): List<SkiGeoPoint> {
        if (!accuracyM.isFinite() || accuracyM <= 0.0 || steps < 3) return emptyList()
        if (!lat.isFinite() || !lon.isFinite()) return emptyList()
        val dLat = accuracyM / METERS_PER_DEGREE_LAT
        val cosLat = kotlin.math.cos(Math.toRadians(lat))
        val dLon = accuracyM / (METERS_PER_DEGREE_LAT * kotlin.math.max(0.01, kotlin.math.abs(cosLat)))
        val points = ArrayList<SkiGeoPoint>(steps)
        for (i in 0 until steps) {
            val angle = 2.0 * Math.PI * i / steps
            points.add(
                SkiGeoPoint(
                    lat + dLat * kotlin.math.sin(angle),
                    lon + dLon * kotlin.math.cos(angle),
                ),
            )
        }
        return points
    }
}
