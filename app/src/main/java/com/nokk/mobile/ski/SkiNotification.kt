package com.nokk.mobile.ski

/** Etichetta breve dello stato del momento. */
fun skiStateLabel(type: SkiSegmentType): String = when (type) {
    SkiSegmentType.SKI -> "Sci"
    SkiSegmentType.LIFT -> "Impianto"
    SkiSegmentType.PAUSE -> "Pausa"
}

/** Testo puro della notifica della sessione Sci, per i test. */
fun skiSessionNotificationTitle(): String = "Sessione Sci avviata"

fun skiSessionNotificationTitle(live: SkiLiveState): String = skiNotificationCompact(live)

fun skiSessionNotificationText(live: SkiLiveState): String {
    if (live.waitingForGps && live.points.isEmpty()) return "Cerco il segnale GPS…"
    val stats = live.stats
    return "${SkiCalc.formatKm(stats.distanceM)} km · ${SkiCalc.formatDuration(live.elapsedMs)} · " +
        "dislivello in discesa ${SkiCalc.formatMeters(stats.descentM)} m · " +
        "${stats.descents} discese · ${SkiCalc.formatKmh(stats.maxSpeedMps)} km/h max"
}

fun skiSessionNotificationCompact(live: SkiLiveState): String = skiNotificationCompact(live)

fun skiNotificationCompact(live: SkiLiveState): String {
    if (live.paused) {
        val alt = live.points.lastOrNull()?.altitudeM ?: live.stats.altitudeM
        return "0 km/h · ${alt?.let { SkiCalc.formatMeters(it) } ?: "—"} m · Pausa"
    }
    if (live.waitingForGps && live.points.isEmpty()) return "Cerco il segnale GPS…"
    val alt = live.points.lastOrNull()?.altitudeM ?: live.stats.altitudeM
    val state = skiStateLabel(SkiCalc.currentSkiState(live.points))
    return "${SkiCalc.formatKmh(live.stats.currentSpeedMps)} km/h · ${alt?.let { SkiCalc.formatMeters(it) } ?: "—"} m · $state"
}

fun skiNotificationExpanded(live: SkiLiveState): String = skiSessionNotificationText(live)

fun skiNotificationTitle(live: SkiLiveState): String = skiNotificationCompact(live)

fun skiNotificationText(live: SkiLiveState): String = skiSessionNotificationText(live)

fun compactNotificationText(live: SkiLiveState): String = skiNotificationCompact(live)

fun expandedNotificationText(live: SkiLiveState): String = skiSessionNotificationText(live)

fun skiNotificationCompact(speedMps: Double, altitudeM: Double?, stateLabel: String): String =
    "${SkiCalc.formatKmh(speedMps)} km/h · ${altitudeM?.let { SkiCalc.formatMeters(it) } ?: "—"} m · $stateLabel"

fun skiSessionSummaryText(outing: SkiOuting): String =
    "${SkiCalc.formatKm(outing.distanceM)} km · " +
        "dislivello in discesa ${SkiCalc.formatMeters(outing.descentM)} m · " +
        "durata ${SkiCalc.formatDuration(outing.movingMs)}"
