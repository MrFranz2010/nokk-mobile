package com.nokk.mobile.ski

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Costruisce il file GPX 1.1 di un'uscita: un track con un segmento e i punti
 * con orario, quota e velocità (in estensione) quando disponibili.
 * Logica pura: nessuna dipendenza da Android, funziona senza rete.
 */
object SkiGpx {
    private const val NAMESPACE = "http://www.topografix.com/GPX/1/1"
    private const val EXT_NAMESPACE = "https://github.com/MrFranz2010/nokk-mobile/gpx"
    private val NAME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ITALY)
    private val FILE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", Locale.ROOT)

    /** Nome del track, per esempio «NOKK Sci 21/12/2026 09:30». */
    fun trackName(outing: SkiOuting, zone: ZoneId = ZoneId.systemDefault()): String =
        "NOKK Sci " + Instant.ofEpochMilli(outing.startedAt).atZone(zone).format(NAME_FORMAT)

    /** Nome del file, per esempio `nokk-sci-2026-12-21-0930.gpx`. */
    fun fileName(outing: SkiOuting, zone: ZoneId = ZoneId.systemDefault()): String =
        "nokk-sci-" + Instant.ofEpochMilli(outing.startedAt).atZone(zone).format(FILE_FORMAT) + ".gpx"

    /** Contenuto completo del file GPX 1.1. */
    fun build(outing: SkiOuting, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        val name = escape(trackName(outing, zone))
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"NOKK Mobile\" xmlns=\"$NAMESPACE\" ")
        append("xmlns:nokk=\"$EXT_NAMESPACE\" ")
        append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
        append("xsi:schemaLocation=\"$NAMESPACE $NAMESPACE/gpx.xsd\">\n")
        append("  <metadata>\n")
        append("    <name>").append(name).append("</name>\n")
        append("    <time>").append(isoTime(outing.endedAt.takeIf { it > 0L } ?: outing.startedAt)).append("</time>\n")
        append("  </metadata>\n")
        append("  <trk>\n")
        append("    <name>").append(name).append("</name>\n")
        append("    <type>skiing</type>\n")
        append("    <trkseg>\n")
        for (point in outing.points) {
            append("      <trkpt lat=\"").append(number(point.lat, 7))
                .append("\" lon=\"").append(number(point.lon, 7)).append("\">\n")
            val elevation = point.altitudeM ?: point.gpsAltitudeM
            if (elevation != null) {
                append("        <ele>").append(number(elevation, 1)).append("</ele>\n")
            }
            append("        <time>").append(isoTime(point.timeMs)).append("</time>\n")
            val speed = point.speedMps
            if (speed != null && speed >= 0f) {
                append("        <extensions>\n")
                append("          <nokk:speed>").append(number(speed.toDouble(), 2)).append("</nokk:speed>\n")
                append("        </extensions>\n")
            }
            append("      </trkpt>\n")
        }
        append("    </trkseg>\n")
        append("  </trk>\n")
        append("</gpx>\n")
    }

    private fun number(value: Double, decimals: Int): String =
        String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun isoTime(timeMs: Long): String =
        DateTimeFormatter.ISO_INSTANT.format(
            Instant.ofEpochMilli(timeMs).truncatedTo(ChronoUnit.SECONDS),
        )

    private fun escape(text: String): String = buildString {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}
