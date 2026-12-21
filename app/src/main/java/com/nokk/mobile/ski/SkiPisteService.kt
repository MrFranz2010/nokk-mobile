package com.nokk.mobile.ski

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SkiPisteService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val USER_AGENT = "NOKK-Mobile (https://github.com/MrFranz2010/nokk-mobile)"

    suspend fun fetchPistes(lat: Double, lon: Double, radiusM: Int = 60): List<SkiPiste> =
        withContext(Dispatchers.IO) {
            val query = "[out:json][timeout:25];way(around:$radiusM,$lat,$lon)[\"piste:type\"];out geom;"
            val url = "https://overpass-api.de/api/interpreter?data=" +
                URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val body = response.body?.string().orEmpty()
                    parseOverpass(body)
                }
            }.getOrDefault(emptyList())
        }

    fun parseOverpass(json: String): List<SkiPiste> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val result = mutableListOf<SkiPiste>()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            if (el.optString("type") != "way") continue
            val geometry = el.optJSONArray("geometry") ?: continue
            val points = mutableListOf<SkiPistePoint>()
            for (j in 0 until geometry.length()) {
                val pt = geometry.optJSONObject(j) ?: continue
                val lat = pt.optDouble("lat", Double.NaN)
                val lon = pt.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                points.add(SkiPistePoint(lat, lon))
            }
            if (points.size < 2) continue
            val tags = el.optJSONObject("tags") ?: JSONObject()
            val name = tags.optString("name").trim().ifBlank { null }
            val difficulty = tags.optString("piste:difficulty").trim().ifBlank {
                tags.optString("difficulty").trim().ifBlank { null }
            }
            result.add(
                SkiPiste(
                    id = el.optLong("id"),
                    name = name,
                    difficulty = difficulty,
                    geometry = points,
                ),
            )
        }
        return result
    }

    suspend fun fetchElevations(points: List<Pair<Double, Double>>): List<Double?> =
        withContext(Dispatchers.IO) {
            if (points.isEmpty()) return@withContext emptyList()
            val lats = points.joinToString(",") { it.first.toString() }
            val lons = points.joinToString(",") { it.second.toString() }
            val url = "https://api.open-meteo.com/v1/elevation?latitude=$lats&longitude=$lons"
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use List(points.size) { null as Double? }
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val arr = root.optJSONArray("elevation") ?: return@use List(points.size) { null as Double? }
                    buildList {
                        for (i in 0 until points.size) {
                            val v = arr.opt(i)
                            add((v as? Number)?.toDouble())
                        }
                    }
                }
            }.getOrDefault(List(points.size) { null as Double? })
        }

    suspend fun fetchWeather(lat: Double, lon: Double): SkiWeather? =
        withContext(Dispatchers.IO) {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,wind_speed_10m,weather_code" +
                "&daily=snowfall_sum&timezone=auto"
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string().orEmpty()
                    SkiWeatherParser.parse(body)
                }
            }.getOrNull()
        }
}
