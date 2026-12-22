package com.nokk.mobile.ski

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.UUID

object SkiLiveShare {
    data class State(
        val topic: String? = null,
        val sharing: Boolean = false,
        val lastSentMs: Long = 0L,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    const val MIN_INTERVAL_MS = 20_000L
    const val BASE_URL = "https://mrfranz2010.github.io/nokk-mobile/live.html"

    fun startSharing(): String {
        val topic = UUID.randomUUID().toString()
        _state.value = State(topic = topic, sharing = true, lastSentMs = 0L)
        return topic
    }

    fun stopSharing() {
        _state.value = State()
    }

    fun buildLink(topic: String): String = "$BASE_URL?topic=$topic"

    fun buildMessage(lat: Double, lon: Double, alt: Double?, speed: Double?, timeMs: Long): String {
        val o = JSONObject()
        o.put("lat", lat)
        o.put("lon", lon)
        if (alt != null) o.put("alt", alt)
        if (speed != null) o.put("speed", speed)
        o.put("time", timeMs)
        return o.toString()
    }

    fun buildDoneMessage(timeMs: Long): String {
        val o = JSONObject()
        o.put("done", true)
        o.put("time", timeMs)
        return o.toString()
    }

    fun shouldSend(nowMs: Long, lastSentMs: Long): Boolean =
        lastSentMs == 0L || nowMs - lastSentMs >= MIN_INTERVAL_MS

    fun markSent(nowMs: Long) {
        _state.value = _state.value.copy(lastSentMs = nowMs)
    }

    fun publishUrl(topic: String): String = "https://ntfy.sh/$topic"
}