package com.nokk.mobile.widget

import com.nokk.mobile.ski.SkiLiveState

data class SkiWidgetUi(
    val status: String,
    val detail: String,
    val buttonLabel: String,
    val recording: Boolean,
)

fun skiWidgetUi(state: SkiLiveState): SkiWidgetUi {
    val active = state.recording || state.waitingForGps
    return if (active) {
        val stats = state.stats
        val detail = if (stats.distanceM > 0.0) {
            "%.1f km · %.0f km/h".format(stats.distanceKm, stats.currentSpeedMps * 3.6)
        } else {
            "attesa GPS"
        }
        SkiWidgetUi("In corso", detail, "Ferma uscita", true)
    } else if (state.error != null) {
        SkiWidgetUi("Fuori pista", state.error, "Avvia uscita Sci", false)
    } else {
        SkiWidgetUi("Fuori pista", "", "Avvia uscita Sci", false)
    }
}