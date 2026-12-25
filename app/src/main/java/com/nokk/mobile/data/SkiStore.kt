package com.nokk.mobile.data

import android.content.Context
import com.nokk.mobile.ski.SkiCalc
import com.nokk.mobile.ski.SkiOuting
import com.nokk.mobile.ski.SkiPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Storico delle uscite sci salvato sul telefono, in un file JSON privato. */
class SkiStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    fun load(): List<SkiOuting> {
        if (!file.exists()) return emptyList()
        return runCatching { decodeSkiOutings(file.readText()) }.getOrDefault(emptyList())
    }

    fun save(outing: SkiOuting) {
        val current = load().filterNot { it.id == outing.id } + outing
        write(current.sortedByDescending { it.startedAt })
    }

    fun delete(id: String) {
        write(load().filterNot { it.id == id })
    }

    /** Ricalcola le uscite già salvate con l'algoritmo attuale e scarta le fantasma. */
    fun recalcAll(): List<SkiOuting> {
        val current = load()
        val recalced = current.mapNotNull { outing ->
            SkiCalc.reanalyze(outing)
        }
        write(recalced.sortedByDescending { it.startedAt })
        return recalced
    }

    private fun write(outings: List<SkiOuting>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(encodeSkiOutings(outings))
        }
    }

    private companion object {
        const val FILE_NAME = "ski_outings.json"
    }
}

fun encodeSkiOutings(outings: List<SkiOuting>): String {
    val array = JSONArray()
    for (outing in outings) {
        val points = JSONArray()
        for (point in outing.points) {
            val item = JSONObject()
                .put("lat", point.lat)
                .put("lon", point.lon)
                .put("t", point.timeMs)
                .put("acc", point.accuracyM.toDouble())
            point.altitudeM?.let { item.put("alt", it) }
            point.gpsAltitudeM?.let { item.put("galt", it) }
            point.speedMps?.let { item.put("spd", it.toDouble()) }
            points.put(item)
        }
        array.put(
            JSONObject()
                .put("id", outing.id)
                .put("started_at", outing.startedAt)
                .put("ended_at", outing.endedAt)
                .put("distance_m", outing.distanceM)
                .put("moving_ms", outing.movingMs)
                .put("total_ms", outing.totalMs)
                .put("max_speed", outing.maxSpeedMps)
                .put("avg_speed", outing.avgSpeedMps)
                .put("ascent_m", outing.ascentM)
                .put("descent_m", outing.descentM)
                .put("descents", outing.descents)
                .put("ski_ms", outing.skiMs)
                .put("lift_ms", outing.liftMs)
                .put("pause_ms", outing.pauseMs)
                .put("max_descent_m", outing.maxDescentM)
                .put("longest_descent_m", outing.longestDescentM)
                .put("barometer", outing.barometerUsed)
                .put("points", points),
        )
    }
    return array.toString()
}

fun decodeSkiOutings(raw: String): List<SkiOuting> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isEmpty()) continue
                val points = mutableListOf<SkiPoint>()
                item.optJSONArray("points")?.let { saved ->
                    for (position in 0 until saved.length()) {
                        val point = saved.optJSONObject(position) ?: continue
                        points.add(
                            SkiPoint(
                                lat = point.optDouble("lat"),
                                lon = point.optDouble("lon"),
                                altitudeM = if (point.has("alt")) point.optDouble("alt") else null,
                                gpsAltitudeM = if (point.has("galt")) point.optDouble("galt") else null,
                                timeMs = point.optLong("t"),
                                accuracyM = point.optDouble("acc", 0.0).toFloat(),
                                speedMps = if (point.has("spd")) point.optDouble("spd").toFloat() else null,
                            ),
                        )
                    }
                }
                add(
                    SkiOuting(
                        id = id,
                        startedAt = item.optLong("started_at"),
                        endedAt = item.optLong("ended_at"),
                        distanceM = item.optDouble("distance_m"),
                        movingMs = item.optLong("moving_ms"),
                        totalMs = item.optLong("total_ms"),
                        maxSpeedMps = item.optDouble("max_speed"),
                        avgSpeedMps = item.optDouble("avg_speed"),
                        ascentM = item.optDouble("ascent_m"),
                        descentM = item.optDouble("descent_m"),
                        descents = item.optInt("descents"),
                        skiMs = item.optLong("ski_ms"),
                        liftMs = item.optLong("lift_ms"),
                        pauseMs = item.optLong("pause_ms"),
                        maxDescentM = item.optDouble("max_descent_m"),
                        longestDescentM = item.optDouble("longest_descent_m"),
                        barometerUsed = item.optBoolean("barometer", false),
                        points = points,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}
