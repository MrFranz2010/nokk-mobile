package com.nokk.mobile.ski

import org.json.JSONObject

/** Condizioni meteo di un punto, lette da Open-Meteo. */
data class SkiWeather(
    val temperatureC: Double?,
    val windKmh: Double?,
    val weatherCode: Int?,
    val snowfallCm: Double?,
)

object SkiWeatherParser {
    /** Legge il meteo attuale e la neve fresca dal JSON di Open-Meteo. */
    fun parse(json: String): SkiWeather? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val current = root.optJSONObject("current")
        val daily = root.optJSONObject("daily")
        val temperature = current?.opt("temperature_2m")?.let { (it as? Number)?.toDouble() }
        val wind = current?.opt("wind_speed_10m")?.let { (it as? Number)?.toDouble() }
        val code = current?.opt("weather_code")?.let { (it as? Number)?.toInt() }
        val snowfall = daily?.optJSONArray("snowfall_sum")
            ?.let { if (it.length() > 0) it.opt(0) else null }
            ?.let { (it as? Number)?.toDouble() }
        if (temperature == null && wind == null && code == null && snowfall == null) return null
        return SkiWeather(temperature, wind, code, snowfall)
    }

    /** Descrizione in italiano del codice meteo WMO. */
    fun weatherCodeLabel(code: Int?): String = when (code) {
        0 -> "Sereno"
        1 -> "Prevalentemente sereno"
        2 -> "Parzialmente nuvoloso"
        3 -> "Coperto"
        45, 48 -> "Nebbia"
        51, 53, 55 -> "Pioviggine"
        56, 57 -> "Pioviggine gelata"
        61, 63, 65 -> "Pioggia"
        66, 67 -> "Pioggia gelata"
        71, 73, 75 -> "Neve"
        77 -> "Granelli di neve"
        80, 81, 82 -> "Rovesci di pioggia"
        85, 86 -> "Rovesci di neve"
        95 -> "Temporale"
        96, 99 -> "Temporale con grandine"
        null -> "Meteo non disponibile"
        else -> "Meteo sconosciuto"
    }
}

/** Serializza un meteo in una stringa compatta per la cache sul telefono. */
fun SkiWeather.encodeWeather(): String =
    listOf(
        temperatureC?.toString().orEmpty(),
        windKmh?.toString().orEmpty(),
        weatherCode?.toString().orEmpty(),
        snowfallCm?.toString().orEmpty(),
    ).joinToString("|")

/** Ricostruisce un meteo dalla cache, oppure null se vuota o illeggibile. */
fun decodeWeather(raw: String): SkiWeather? {
    if (raw.isBlank()) return null
    val parts = raw.split("|")
    if (parts.size < 4) return null
    val weather = SkiWeather(
        temperatureC = parts[0].toDoubleOrNull(),
        windKmh = parts[1].toDoubleOrNull(),
        weatherCode = parts[2].toIntOrNull(),
        snowfallCm = parts[3].toDoubleOrNull(),
    )
    if (weather.temperatureC == null && weather.windKmh == null &&
        weather.weatherCode == null && weather.snowfallCm == null
    ) return null
    return weather
}

/** Stati del pannello della sezione Sci, per testare le transizioni. */
enum class SkiPanelState { BottomCollapsed, BottomExpanded, PisteOpen }

object SkiPanelLogic {
    fun openPiste(current: SkiPanelState): SkiPanelState = SkiPanelState.PisteOpen

    fun closePisteAndOpenBottom(current: SkiPanelState): SkiPanelState = SkiPanelState.BottomExpanded

    fun collapseBottom(current: SkiPanelState): SkiPanelState =
        if (current == SkiPanelState.PisteOpen) current else SkiPanelState.BottomCollapsed
}
