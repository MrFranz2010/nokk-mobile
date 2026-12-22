package com.nokk.mobile.ski

/** Testo puro della notifica della sessione Sci, per i test. */
fun skiSessionNotificationTitle(): String = "Sessione Sci avviata"

fun skiSessionNotificationText(live: SkiLiveState): String =
    if (live.waitingForGps && live.points.isEmpty()) {
        "Cerco il segnale GPS…"
    } else {
        val stats = live.stats
        "${SkiCalc.formatKm(stats.distanceM)} km · ${SkiCalc.formatDuration(live.elapsedMs)} · " +
            "${SkiCalc.formatKmh(stats.maxSpeedMps)} km/h max"
    }

fun skiSessionSummaryText(outing: SkiOuting): String =
    "${SkiCalc.formatKm(outing.distanceM)} km · " +
        "dislivello in discesa ${SkiCalc.formatMeters(outing.descentM)} m · " +
        "durata ${SkiCalc.formatDuration(outing.movingMs)}"