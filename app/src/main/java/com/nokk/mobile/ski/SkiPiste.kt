package com.nokk.mobile.ski

/** Punto geografico di una pista (latitudine, longitudine). */
typealias SkiPistePoint = SkiGeoPoint

/** Una pista da sci letta da OpenStreetMap (Overpass). */
data class SkiPiste(
    val id: Long,
    val name: String?,
    val difficulty: String?,
    val geometry: List<SkiPistePoint>,
)

/** Informazioni mostrate nel pannello quando si tocca una pista. */
data class SkiPisteInfo(
    val piste: SkiPiste,
    val lengthM: Double,
    val startElevationM: Double?,
    val endElevationM: Double?,
    val weather: SkiWeather? = null,
    val weatherError: String? = null,
)

/** Calcoli puri sulle piste: nessuna dipendenza da Android. */
object SkiPisteCalc {
    /** Lunghezza in metri della pista, somma dei segmenti. */
    fun lengthMeters(geometry: List<SkiPistePoint>): Double {
        if (geometry.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until geometry.size) {
            total += SkiCalc.distanceMeters(
                geometry[i - 1].lat, geometry[i - 1].lon,
                geometry[i].lat, geometry[i].lon,
            )
        }
        return total
    }

    /** Distanza in metri dal punto (lat, lon) al segmento più vicino della pista. */
    fun nearestDistanceMeters(lat: Double, lon: Double, geometry: List<SkiPistePoint>): Double {
        if (geometry.isEmpty()) return Double.POSITIVE_INFINITY
        if (geometry.size == 1) {
            return SkiCalc.distanceMeters(lat, lon, geometry[0].lat, geometry[0].lon)
        }
        var best = Double.POSITIVE_INFINITY
        for (i in 1 until geometry.size) {
            val d = pointToSegmentMeters(
                lat, lon,
                geometry[i - 1].lat, geometry[i - 1].lon,
                geometry[i].lat, geometry[i].lon,
            )
            if (d < best) best = d
        }
        return best
    }

    /** Sceglie la pista più vicina al tocco, se è entro [thresholdMeters]. */
    fun nearestPiste(
        lat: Double,
        lon: Double,
        pistes: List<SkiPiste>,
        thresholdMeters: Double = 30.0,
    ): SkiPiste? {
        var best: SkiPiste? = null
        var bestDistance = thresholdMeters
        for (piste in pistes) {
            val d = nearestDistanceMeters(lat, lon, piste.geometry)
            if (d < bestDistance) {
                bestDistance = d
                best = piste
            }
        }
        return best
    }

    /** Distanza approssimata punto-segmento in metri (proiezione piana locale). */
    private fun pointToSegmentMeters(
        plat: Double, plon: Double,
        aLat: Double, aLon: Double,
        bLat: Double, bLon: Double,
    ): Double {
        val metersPerDegLat = 111_320.0
        val cosLat = kotlin.math.cos(Math.toRadians((aLat + bLat + plat) / 3.0))
        val metersPerDegLon = metersPerDegLat * kotlin.math.max(0.01, kotlin.math.abs(cosLat))
        val px = (plon - aLon) * metersPerDegLon
        val py = (plat - aLat) * metersPerDegLat
        val bx = (bLon - aLon) * metersPerDegLon
        val by = (bLat - aLat) * metersPerDegLat
        val len2 = bx * bx + by * by
        if (len2 == 0.0) {
            return kotlin.math.sqrt(px * px + py * py)
        }
        var t = (px * bx + py * by) / len2
        t = t.coerceIn(0.0, 1.0)
        val cx = t * bx
        val cy = t * by
        val dx = px - cx
        val dy = py - cy
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
