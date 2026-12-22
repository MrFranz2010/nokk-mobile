package com.nokk.mobile.ski

import android.content.Context
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.*

data class OfflineMapZone(
    val id: String,
    val name: String,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val minZoom: Double,
    val maxZoom: Double,
    val sizeBytes: Long,
    val downloadedAt: Long,
)

enum class OfflineDownloadStatus { IDLE, DOWNLOADING, DONE, ERROR }

data class OfflineMapState(
    val zones: List<OfflineMapZone> = emptyList(),
    val status: OfflineDownloadStatus = OfflineDownloadStatus.IDLE,
    val progress: Int = 0,
    val error: String? = null,
) {
    val hasOffline: Boolean get() = zones.isNotEmpty()
    val totalBytes: Long get() = zones.sumOf { it.sizeBytes }
}

object SkiOfflineMap {
    private val _state = MutableStateFlow(OfflineMapState())
    val state: StateFlow<OfflineMapState> = _state.asStateFlow()

    fun estimateSizeBytes(
        minLat: Double, maxLat: Double, minLon: Double, maxLon: Double,
        minZoom: Double, maxZoom: Double,
    ): Long {
        var tiles = 0.0
        for (z in minZoom.toInt()..maxZoom.toInt()) {
            val n = 1 shl z
            val x0 = Math.floor((minLon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
            val x1 = Math.floor((maxLon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
            val y0 = (1.0 - ln(tan(Math.toRadians(maxLat)) + 1 / cos(Math.toRadians(maxLat))) / PI) / 2.0 * n
            val y1 = (1.0 - ln(tan(Math.toRadians(minLat)) + 1 / cos(Math.toRadians(minLat))) / PI) / 2.0 * n
            val cols = (x1 - x0 + 1).coerceAtLeast(1)
            val rows = (y1.toInt() - y0.toInt() + 1).coerceAtLeast(1)
            tiles += cols * rows
        }
        // ~50 KB per vector tile average.
        return (tiles * 50 * 1024).toLong().coerceAtLeast(1024)
    }

    fun resetProgress() {
        _state.value = _state.value.copy(status = OfflineDownloadStatus.IDLE, progress = 0, error = null)
    }

    fun markDownloading() {
        _state.value = _state.value.copy(status = OfflineDownloadStatus.DOWNLOADING, progress = 0, error = null)
    }

    fun updateProgress(p: Int) {
        _state.value = _state.value.copy(progress = p.coerceIn(0, 100))
    }

    fun markDone(zone: OfflineMapZone) {
        val zones = _state.value.zones + zone
        _state.value = OfflineMapState(zones = zones, status = OfflineDownloadStatus.DONE, progress = 100)
    }

    fun markError(message: String) {
        _state.value = _state.value.copy(status = OfflineDownloadStatus.ERROR, error = message)
    }

    fun deleteZone(id: String) {
        val zones = _state.value.zones.filterNot { it.id == id }
        _state.value = _state.value.copy(zones = zones, status = OfflineDownloadStatus.IDLE, progress = 0)
    }

    fun clearAll() {
        _state.value = OfflineMapState()
    }

    suspend fun downloadZone(
        context: Context,
        minLat: Double, maxLat: Double, minLon: Double, maxLon: Double,
        minZoom: Double, maxZoom: Double,
        name: String = "Zona",
    ): Result<OfflineMapZone> = suspendCancellableCoroutine { cont ->
        markDownloading()
        val bounds = LatLngBounds.Builder()
            .include(org.maplibre.android.geometry.LatLng(maxLat, maxLon))
            .include(org.maplibre.android.geometry.LatLng(minLat, minLon))
            .build()
        val definition = OfflineTilePyramidRegionDefinition(
            "https://tiles.openfreemap.org/styles/liberty",
            bounds, minZoom, maxZoom, context.resources.displayMetrics.density,
        )
        val metadata = name.toByteArray()
        val om = OfflineManager.getInstance(context)
        om.createOfflineRegion(definition, metadata, object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(region: OfflineRegion) {
                region.setDownloadState(OfflineRegion.STATE_ACTIVE)
                region.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        if (status.requiredResourceCount > 0) {
                            val p = (status.completedResourceCount * 100 / status.requiredResourceCount).toInt()
                            updateProgress(p)
                        }
                        if (status.completedResourceCount >= status.requiredResourceCount && status.requiredResourceCount > 0) {
                            val zone = OfflineMapZone(
                                id = region.id.toString(),
                                name = name,
                                minLat = minLat, maxLat = maxLat, minLon = minLon, maxLon = maxLon,
                                minZoom = minZoom, maxZoom = maxZoom,
                                sizeBytes = status.completedResourceSize,
                                downloadedAt = System.currentTimeMillis(),
                            )
                            markDone(zone)
                            if (cont.isActive) cont.resume(Result.success(zone))
                        }
                    }
                    override fun onError(error: org.maplibre.android.offline.OfflineRegionError) {
                        markError(error.message ?: "Errore download")
                        if (cont.isActive) cont.resume(Result.failure(Exception(error.message)))
                    }
                    override fun mapboxTileCountLimitExceeded(limit: Long) {
                        markError("Troppe tessere: riduci la zona")
                        if (cont.isActive) cont.resume(Result.failure(Exception("limit")))
                    }
                })
            }
            override fun onError(error: String) {
                markError(error)
                if (cont.isActive) cont.resume(Result.failure(Exception(error)))
            }
        })
    }

    fun deleteZone(context: Context, id: String) {
        val om = OfflineManager.getInstance(context)
        om.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                offlineRegions?.forEach { r ->
                    if (r.id.toString() == id) r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() { deleteZone(id) }
                        override fun onError(error: String) { markError(error) }
                    })
                }
            }
            override fun onError(error: String) { markError(error) }
        })
    }
}