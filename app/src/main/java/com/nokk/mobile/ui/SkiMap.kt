package com.nokk.mobile.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nokk.mobile.BuildConfig
import com.nokk.mobile.ski.SkiBox
import com.nokk.mobile.ski.SkiMapCalc
import com.nokk.mobile.ski.SkiPoint
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

private const val TRACK_COLOR = 0xFFD500F9.toInt()
private const val TRACK_SHADOW = 0x8C000000.toInt()
private const val START_COLOR = 0xFF2E7D32.toInt()
private const val END_COLOR = 0xFFE53935.toInt()
private const val HERE_COLOR = 0xFF1E88E5.toInt()

/** Centro e zoom iniziali se il GPS non ha ancora una posizione (Dolomiti). */
private const val DEFAULT_LAT = 46.6
private const val DEFAULT_LON = 11.9
private const val DEFAULT_ZOOM = 7.0
private const val POSITION_ZOOM = 12.0

/** Livello trasparente delle piste da sci (OpenSnowMap, CC-BY-SA). */
private val pistesTileSource: OnlineTileSourceBase = object : OnlineTileSourceBase(
    "OpenSnowMapPistes",
    10,
    17,
    256,
    ".png",
    arrayOf("https://tiles.opensnowmap.org/pistes/"),
    "Piste © OpenSnowMap (CC-BY-SA) · Dati © OpenStreetMap",
    TileSourcePolicy(),
) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        baseUrl +
            MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getX(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) +
            mImageFilenameEnding
}

/** Posizione nota più recente, se il permesso c'è: serve prima di Avvia. */
private fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    return runCatching {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        providers
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
            ?.let { it.latitude to it.longitude }
    }.getOrNull()
}

private class SkiMapController(val mapView: MapView) {
    val shadow = Polyline(mapView, true)
    val line = Polyline(mapView, true)
    val startMarker = Marker(mapView)
    val endMarker = Marker(mapView)
    val hereMarker = Marker(mapView)

    /** Vero mentre la mappa si muove da sola: non è un trascinamento dell'utente. */
    var programmatic = false
    var fittedTrack = false
    var centered = false

    /**
     * Inquadra la traccia. Non fa nulla se la mappa non è ancora disegnata:
     * riprova al giro successivo. Con [forceFit] riporta la vista sulla traccia
     * anche se l'utente aveva spostato la mappa.
     */
    fun applyCamera(
        points: List<SkiPoint>,
        live: Boolean,
        follow: Boolean,
        density: Float,
        forceFit: Boolean = false,
        attempt: Int = 0,
    ) {
        val map = mapView
        if (map.width <= 0 || map.height <= 0) {
            if (attempt < 10) {
                map.post { applyCamera(points, live, follow, density, forceFit, attempt + 1) }
            }
            return
        }
        val box = SkiMapCalc.bounds(points)
        if (box == null) {
            if (!centered || forceFit) {
                centered = true
                programmatic = true
                val known = lastKnownLocation(map.context)
                if (known != null) {
                    map.controller.setCenter(GeoPoint(known.first, known.second))
                    map.controller.setZoom(POSITION_ZOOM)
                } else {
                    map.controller.setCenter(GeoPoint(DEFAULT_LAT, DEFAULT_LON))
                    map.controller.setZoom(DEFAULT_ZOOM)
                }
                programmatic = false
            }
            return
        }
        val last = points.last()
        when {
            !fittedTrack || forceFit -> {
                fittedTrack = true
                fitTrack(map, box, density)
            }
            live && follow -> {
                if (!map.boundingBox.contains(last.lat, last.lon)) fitTrack(map, box, density)
            }
        }
    }

    private fun fitTrack(map: MapView, box: SkiBox, density: Float) {
        val spanLat = box.maxLat - box.minLat
        val spanLon = box.maxLon - box.minLon
        programmatic = true
        if (spanLat < 0.00002 && spanLon < 0.00002) {
            map.controller.setCenter(GeoPoint((box.minLat + box.maxLat) / 2.0, (box.minLon + box.maxLon) / 2.0))
            map.controller.setZoom(15.0)
        } else {
            val boundingBox = BoundingBox(box.maxLat, box.maxLon, box.minLat, box.minLon)
            map.zoomToBoundingBox(boundingBox, false, (40f * density).toInt())
        }
        programmatic = false
    }
}

private fun configureOsm(context: Context) {
    val config = Configuration.getInstance()
    config.userAgentValue =
        "NOKK-Mobile/${BuildConfig.VERSION_NAME} (https://github.com/MrFranz2010/nokk-mobile)"
    val base = File(context.applicationContext.cacheDir, "osmdroid")
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles")
    config.tileFileSystemCacheMaxBytes = 100L * 1024 * 1024
    config.tileFileSystemCacheTrimBytes = 80L * 1024 * 1024
}

/** Pallino colorato per partenza, arrivo e posizione attuale. */
private fun dot(context: Context, color: Int, sizeDp: Int, strokeDp: Int = 3): GradientDrawable {
    val density = context.resources.displayMetrics.density
    val size = (sizeDp * density).toInt()
    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((strokeDp * density).toInt(), AndroidColor.WHITE)
        setSize(size, size)
        setBounds(0, 0, size, size)
    }
}

private fun polylineStyle(line: Polyline, color: Int, widthPx: Float) {
    line.outlinePaint.color = color
    line.outlinePaint.strokeWidth = widthPx
    line.outlinePaint.strokeCap = Paint.Cap.ROUND
    line.outlinePaint.strokeJoin = Paint.Join.ROUND
    line.outlinePaint.isAntiAlias = true
    line.isEnabled = false
}

private fun createSkiMap(context: Context, onUserMove: () -> Unit): SkiMapController {
    configureOsm(context)
    val map = MapView(context)
    map.setTileSource(TileSourceFactory.MAPNIK)
    map.setMultiTouchControls(true)
    map.setTilesScaledToDpi(true)
    map.setUseDataConnection(true)
    map.setMinZoomLevel(5.0)
    map.setMaxZoomLevel(18.0)

    // Piste da sci: livello trasparente sopra la mappa di base.
    runCatching {
        val tileProvider = MapTileProviderBasic(context, pistesTileSource)
        val pistes = TilesOverlay(tileProvider, context)
        pistes.loadingBackgroundColor = AndroidColor.TRANSPARENT
        pistes.loadingLineColor = AndroidColor.TRANSPARENT
        pistes.setUseDataConnection(true)
        map.overlays.add(0, pistes)
    }

    val controller = SkiMapController(map)
    val density = context.resources.displayMetrics.density
    polylineStyle(controller.shadow, TRACK_SHADOW, 9f * density)
    polylineStyle(controller.line, TRACK_COLOR, 4.5f * density)

    for (marker in listOf(controller.startMarker, controller.endMarker, controller.hereMarker)) {
        marker.setInfoWindow(null)
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        marker.isEnabled = false
    }
    controller.startMarker.icon = dot(context, START_COLOR, 14)
    controller.endMarker.icon = dot(context, END_COLOR, 14)
    controller.hereMarker.icon = dot(context, HERE_COLOR, 16, 3.5.toInt())

    map.overlays.add(controller.shadow)
    map.overlays.add(controller.line)
    map.overlays.add(controller.startMarker)
    map.overlays.add(controller.endMarker)
    map.overlays.add(controller.hereMarker)

    map.addMapListener(object : MapListener {
        override fun onScroll(event: ScrollEvent): Boolean {
            if (!controller.programmatic) onUserMove()
            return false
        }

        override fun onZoom(event: ZoomEvent): Boolean {
            if (!controller.programmatic) onUserMove()
            return false
        }
    })
    return controller
}

/**
 * Mappa della sezione Sci: base OpenStreetMap, piste da sci colorate di
 * OpenSnowMap e traccia del percorso (rosa) con partenza, arrivo e posizione
 * attuale. Con [live] la mappa segue il percorso; se la sposti compare
 * «Ricentra». Senza rete la traccia si vede lo stesso, la mappa di base no.
 */
@Composable
fun SkiTrackMap(
    points: List<SkiPoint>,
    live: Boolean,
    hint: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val sampled = remember(points) { SkiMapCalc.sampleForMap(points) }
    var follow by remember { mutableStateOf(true) }
    var controllerRef by remember { mutableStateOf<SkiMapController?>(null) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val controller = createSkiMap(ctx) { follow = false }
                controllerRef = controller
                controller.mapView.onResume()
                controller.mapView
            },
            update = update@{ map ->
                val controller = controllerRef ?: return@update
                if (controller.mapView !== map) return@update
                val geoPoints = sampled.map { GeoPoint(it.lat, it.lon) }
                val hasTrack = geoPoints.size >= 2
                controller.shadow.isEnabled = hasTrack
                controller.line.isEnabled = hasTrack
                if (hasTrack) {
                    controller.shadow.setPoints(geoPoints)
                    controller.line.setPoints(geoPoints)
                    controller.startMarker.position = geoPoints.first()
                    controller.startMarker.isEnabled = true
                    controller.endMarker.position = geoPoints.last()
                    controller.endMarker.isEnabled = true
                } else {
                    controller.startMarker.isEnabled = false
                    controller.endMarker.isEnabled = false
                }
                val last = geoPoints.lastOrNull()
                if (last != null) controller.hereMarker.position = last
                controller.hereMarker.isEnabled = live && last != null
                map.invalidate()
                controller.applyCamera(points, live, follow, density)
            },
            onRelease = { map ->
                controllerRef = null
                runCatching {
                    map.onPause()
                    map.onDetach()
                }
            },
        )

        hint?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (live && !follow) {
            TextButton(
                onClick = {
                    follow = true
                    controllerRef?.applyCamera(points, live, true, density, forceFit = true)
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        RoundedCornerShape(10.dp),
                    ),
            ) {
                Text("Ricentra", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
