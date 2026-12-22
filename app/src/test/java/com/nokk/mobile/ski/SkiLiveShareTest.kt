package com.nokk.mobile.ski

import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiLiveShareTest {
    @Test
    fun linkContieneTopic() {
        val topic = "abc-123"
        val link = SkiLiveShare.buildLink(topic)
        assertTrue(link.contains("topic=$topic"))
    }

    @Test
    fun messaggioContieneCampi() {
        val msg = SkiLiveShare.buildMessage(45.0, 6.0, 2100.0, 10.0, 1000L)
        val o = JSONObject(msg)
        assertTrue(o.getDouble("lat") == 45.0)
        assertTrue(o.getDouble("lon") == 6.0)
        assertTrue(o.getDouble("alt") == 2100.0)
        assertTrue(o.getDouble("speed") == 10.0)
        assertTrue(o.getLong("time") == 1000L)
    }

    @Test
    fun avvioEFineCondivisione() {
        SkiLiveShare.stopSharing()
        val t = SkiLiveShare.startSharing()
        assertTrue(SkiLiveShare.state.value.sharing)
        assertTrue(SkiLiveShare.state.value.topic == t)
        SkiLiveShare.stopSharing()
        assertTrue(!SkiLiveShare.state.value.sharing)
    }
}