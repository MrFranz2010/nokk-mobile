package com.nokk.mobile.ski

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkiOfflineMapTest {
    @Test
    fun stimaDimensioneZonaPositiva() {
        val b = SkiOfflineMap.estimateSizeBytes(45.0, 46.0, 6.0, 7.0, 10.0, 14.0)
        assertTrue(b > 0)
    }

    @Test
    fun flussoStatoDownload() {
        SkiOfflineMap.clearAll()
        assertEquals(OfflineDownloadStatus.IDLE, SkiOfflineMap.state.value.status)
        SkiOfflineMap.markDownloading()
        assertEquals(OfflineDownloadStatus.DOWNLOADING, SkiOfflineMap.state.value.status)
        SkiOfflineMap.updateProgress(42)
        assertEquals(42, SkiOfflineMap.state.value.progress)
        val zone = OfflineMapZone(
            id = "1", name = "Zona", minLat = 45.0, maxLat = 46.0,
            minLon = 6.0, maxLon = 7.0, minZoom = 10.0, maxZoom = 14.0,
            sizeBytes = 1024, downloadedAt = 1L,
        )
        SkiOfflineMap.markDone(zone)
        assertEquals(OfflineDownloadStatus.DONE, SkiOfflineMap.state.value.status)
        assertEquals(1, SkiOfflineMap.state.value.zones.size)
        assertTrue(SkiOfflineMap.state.value.hasOffline)
        SkiOfflineMap.deleteZone("1")
        assertEquals(0, SkiOfflineMap.state.value.zones.size)
    }

    @Test
    fun erroreDownloadNonSegnaZona() {
        SkiOfflineMap.clearAll()
        SkiOfflineMap.markDownloading()
        SkiOfflineMap.markError("spazio esaurito")
        assertEquals(OfflineDownloadStatus.ERROR, SkiOfflineMap.state.value.status)
        assertTrue(SkiOfflineMap.state.value.zones.isEmpty())
    }
}