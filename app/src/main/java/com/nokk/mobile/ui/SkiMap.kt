package com.nokk.mobile.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.location.LocationManager
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.nokk.mobile.BuildConfig
import com.nokk.mobile.ski.SkiBox
import com.nokk.mobile.ski.SkiMapCalc
import com.nokk.mobile.ski.SkiPoint
import kotlinx.coroutines.delay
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
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.io.File

private const val TRACK_COLOR = 0xFFD500F9.toInt()
private const val TRACK_CASING = 0xE6FFFFFF.toInt()
private const val TRACK_SHADOW = 0x99000000.toInt()
private const val START_COLOR = 0xFF2E7D32.toInt()
private const val END_COLOR = 0xFFE53935.toInt()
private const val HERE_COLOR = 0xFF1E88E5.toInt()
private const val HERE_HALO = 0x331E88E5
private const val ACCURACY_FILL = 0x241E88E5
private const val ACCURACY_STROKE = 0x661E88E5

/** Centro e zoom iniziali se il GPS non ha ancora una posizione (Dolomiti). */
private const val DEFAULT_LAT = 46.6
private const val DEFAULT_LON = 11.9
private const val DEFAULT_ZOOM = 7.0
private const val POSITION_ZOOM = 13.0

/** Cerchio di precisione mostrato solo se il GPS è abbastanza preciso. */
private const val MAX_ACCURACY_M = 500f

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

/**
 * Filtro scuro per le tessere OpenStreetMap: inverte i colori e ruota la
 * tinta di 180°, come la ricetta CSS per le mappe notturne, poi schiarisce un
 * poco lo sfondo così le strade restano leggibili. Le piste da sci non hanno
 * il filtro e restano colorate.
 */
private val darkTilesFilter: ColorFilter by lazy {
    val invert = ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val hue = ColorMatrix(
        floatArrayOf(
            -0.574f, 1.430f, 0.144f, 0f, 0f,
            0.426f, 0.430f, 0.144f, 0f, 0f,
            0.426f, 1.430f, -0.856f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    val lift = ColorMatrix(
        floatArrayOf(
            1.25f, 0f, 0f, 0f, 12f,
            0f, 1.25f, 0f, 0f, 12f,
            0f, 0f, 1.25f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    invert.postConcat(hue)
    invert.postConcat(lift)
    ColorMatrixColorFilter(invert)
}

/** Posizione da mostrare sulla mappa. */
private data class MapFix(val lat: Double, val lon: Double, val accuracyM: Float = 0f)

/** Posizione nota più recente, se il permesso c'è: serve prima di Avvia. */
private fun lastKnownLocation(context: Context): MapFix? {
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
            ?.let { MapFix(it.latitude, it.longitude, it.accuracy) }
    }.getOrNull()
}

private class SkiMapController(val mapView: MapView) {
    val shadow = Polyline(mapView, true)
    val casing = Polyline(mapView, true)
    val line = Polyline(mapView, true)
    val accuracy = Polygon(mapView)
    val startMarker = Marker(mapView)
    val endMarker = Marker(mapView)
    val hereMarker = Marker(mapView)

    /** Vero mentre la mappa si muove da sola: non è un trascinamento dell'utente. */
    var programmatic = false
    var fittedTrack = false
    var centered = false
    var defaulted = false
    var dark = false

    /**
     * Inquadra la traccia. Non fa nulla se la mappa non è ancora disegnata:
     * riprova al giro successivo. Con [forceFit] riporta la vista sulla traccia
     * (o sulla posizione attuale se la traccia non c'è) anche se l'utente
     * aveva spostato la mappa.
     */
    fun applyCamera(
        points: List<SkiPoint>,
        live: Boolean,
        follow: Boolean,
        density: Float,
        here: MapFix? = null,
        forceFit: Boolean = false,
        attempt: Int = 0,
    ) {
        val map = mapView
        if (map.width <= 0 || map.height <= 0) {
            if (attempt < 10) {
                map.post { applyCamera(points, live, follow, density, here, forceFit, attempt + 1) }
            }
            return
        }
        val box = SkiMapCalc.bounds(points)
        if (box == null) {
            val fix = here ?: lastKnownLocation(map.context)
            if (fix != null) {
                val wasCentered = centered
                val inside = map.boundingBox.contains(fix.lat, fix.lon)
                if (!wasCentered || forceFit || (live && follow && !inside)) {
                    centered = true
                    programmatic = true
                    map.controller.setCenter(GeoPoint(fix.lat, fix.lon))
                    if (!wasCentered || forceFit) map.controller.setZoom(POSITION_ZOOM)
                    programmatic = false
                }
            } else if (!defaulted || forceFit) {
                defaulted = true
                programmatic = true
                map.controller.setCenter(GeoPoint(DEFAULT_LAT, DEFAULT_LON))
                map.controller.setZoom(DEFAULT_ZOOM)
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
            map.controller.setZoom(16.0)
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
    config.tileFileSystemCacheMaxBytes = 200L * 1024 * 1024
    config.tileFileSystemCacheTrimBytes = 160L * 1024 * 1024
}

/** Pallino colorato per partenza e arrivo. */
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

/** Indicatore di posizione: alone azzurro, anello bianco e centro blu. */
private fun positionIndicator(context: Context): LayerDrawable {
    val halo = dot(context, HERE_HALO, 46, 0).apply {
        setStroke(0, AndroidColor.TRANSPARENT)
    }
    val ring = dot(context, AndroidColor.WHITE, 22, 0).apply {
        setStroke(0, AndroidColor.TRANSPARENT)
    }
    val core = dot(context, HERE_COLOR, 16, 0).apply {
        setStroke(0, AndroidColor.TRANSPARENT)
    }
    return LayerDrawable(arrayOf(halo, ring, core)).apply {
        for (index in 0..2) setLayerGravity(index, Gravity.CENTER)
    }
}

private fun polylineStyle(line: Polyline, color: Int, widthPx: Float) {
    line.outlinePaint.color = color
    line.outlinePaint.strokeWidth = widthPx
    line.outlinePaint.strokeCap = Paint.Cap.ROUND
    line.outlinePaint.strokeJoin = Paint.Join.ROUND
    line.outlinePaint.isAntiAlias = true
    line.setGeodesic(true)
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
    map.setMaxZoomLevel(19.0)
    map.setBuiltInZoomControls(false)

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
    polylineStyle(controller.shadow, TRACK_SHADOW, 12f * density)
    polylineStyle(controller.casing, TRACK_CASING, 7.5f * density)
    polylineStyle(controller.line, TRACK_COLOR, 5f * density)

    controller.accuracy.fillPaint.color = ACCURACY_FILL
    controller.accuracy.outlinePaint.color = ACCURACY_STROKE
    controller.accuracy.outlinePaint.strokeWidth = 1.5f * density
    controller.accuracy.outlinePaint.isAntiAlias = true
    controller.accuracy.isEnabled = false

    for (marker in listOf(controller.startMarker, controller.endMarker, controller.hereMarker)) {
        marker.setInfoWindow(null)
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        marker.isEnabled = false
    }
    controller.startMarker.icon = dot(context, START_COLOR, 14)
    controller.endMarker.icon = dot(context, END_COLOR, 14)
    controller.hereMarker.icon = positionIndicator(context)

    map.overlays.add(controller.accuracy)
    map.overlays.add(controller.shadow)
    map.overlays.add(controller.casing)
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

@Composable
private fun MapButton(
    text: String,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    square: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        contentPadding = if (square) PaddingValues(0.dp) else PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = modifier
            .then(if (square) Modifier.size(46.dp) else Modifier)
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                RoundedCornerShape(12.dp),
            )
            .semantics { contentDescription = description },
    ) {
        Text(
            text,
            style = if (square) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
            fontWeight = if (square) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MapPanel(
    points: List<SkiPoint>,
    live: Boolean,
    hint: String?,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    follow: Boolean,
    onFollowChange: (Boolean) -> Unit,
    here: MapFix?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sampled = remember(points) { SkiMapCalc.sampleForMap(points) }
    var controllerRef by remember { mutableStateOf<SkiMapController?>(null) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val controller = createSkiMap(ctx) { onFollowChange(false) }
                controllerRef = controller
                controller.mapView.onResume()
                controller.mapView
            },
            update = update@{ map ->
                val controller = controllerRef ?: return@update
                if (controller.mapView !== map) return@update

                if (controller.dark != dark) {
                    controller.dark = dark
                    runCatching {
                        map.overlayManager.tilesOverlay.setColorFilter(if (dark) darkTilesFilter else null)
                    }
                    map.invalidate()
                }

                val geoPoints = sampled.map { GeoPoint(it.lat, it.lon) }
                val hasTrack = geoPoints.size >= 2
                for (line in listOf(controller.shadow, controller.casing, controller.line)) {
                    line.isEnabled = hasTrack
                    if (hasTrack) line.setPoints(geoPoints)
                }
                if (hasTrack) {
                    controller.startMarker.position = geoPoints.first()
                    controller.startMarker.isEnabled = true
                    controller.endMarker.position = geoPoints.last()
                    controller.endMarker.isEnabled = true
                } else {
                    controller.startMarker.isEnabled = false
                    controller.endMarker.isEnabled = false
                }

                val accuracyM = here?.accuracyM ?: 0f
                val accuracyPoints = if (live && here != null && accuracyM > 0f && accuracyM <= MAX_ACCURACY_M) {
                    SkiMapCalc.accuracyCircle(here.lat, here.lon, accuracyM.toDouble())
                        .map { GeoPoint(it.lat, it.lon) }
                } else {
                    emptyList()
                }
                controller.accuracy.isEnabled = accuracyPoints.size >= 3
                if (accuracyPoints.isNotEmpty()) controller.accuracy.setPoints(accuracyPoints)

                if (here != null) controller.hereMarker.position = GeoPoint(here.lat, here.lon)
                controller.hereMarker.isEnabled = live && here != null

                map.invalidate()
                controller.applyCamera(points, live, follow, density, here)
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
                    .padding(start = 60.dp, end = 60.dp, bottom = 10.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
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
            MapButton(
                text = "Ricentra",
                description = "Ricentra la mappa sul percorso",
                onClick = {
                    onFollowChange(true)
                    controllerRef?.applyCamera(points, live, true, density, here, forceFit = true)
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }

        MapButton(
            text = if (fullscreen) "Riduci" else "Ingrandisci",
            description = if (fullscreen) "Torna alla mappa piccola" else "Mappa a schermo intero",
            onClick = onToggleFullscreen,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MapButton(
                text = "+",
                description = "Zoom avanti",
                square = true,
                onClick = {
                    controllerRef?.let { controller ->
                        controller.programmatic = true
                        runCatching { controller.mapView.controller.zoomIn() }
                        controller.programmatic = false
                    }
                },
            )
            MapButton(
                text = "−",
                description = "Zoom indietro",
                square = true,
                onClick = {
                    controllerRef?.let { controller ->
                        controller.programmatic = true
                        runCatching { controller.mapView.controller.zoomOut() }
                        controller.programmatic = false
                    }
                },
            )
        }

        if (fullscreen) {
            Text(
                "Mappa © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Mappa della sezione Sci: base OpenStreetMap (scura con i temi scuri),
 * piste da sci colorate di OpenSnowMap e traccia del percorso (rosa con bordo
 * bianco) con partenza, arrivo e posizione attuale (pallino blu con alone e
 * cerchio di precisione). Con [live] la mappa segue il percorso; se la sposti
 * compare «Ricentra». «Ingrandisci» apre la mappa a schermo intero. Senza rete
 * la traccia si vede lo stesso, la mappa di base no.
 */
@Composable
fun SkiTrackMap(
    points: List<SkiPoint>,
    live: Boolean,
    hint: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var fullscreen by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(true) }
    var knownFix by remember { mutableStateOf<MapFix?>(null) }

    // Prima di Avvia (o senza traccia) la posizione arriva dal GPS del telefono.
    LaunchedEffect(live) {
        if (!live) {
            knownFix = null
            return@LaunchedEffect
        }
        while (true) {
            knownFix = lastKnownLocation(context)
            delay(3000L)
        }
    }

    val here = when {
        !live -> null
        points.isNotEmpty() -> points.last().let { MapFix(it.lat, it.lon, it.accuracyM) }
        else -> knownFix
    }

    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                MapPanel(
                    points = points,
                    live = live,
                    hint = hint,
                    fullscreen = true,
                    onToggleFullscreen = { fullscreen = false },
                    follow = follow,
                    onFollowChange = { follow = it },
                    here = here,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    MapPanel(
        points = points,
        live = live,
        hint = hint,
        fullscreen = false,
        onToggleFullscreen = { fullscreen = true },
        follow = follow,
        onFollowChange = { follow = it },
        here = here,
        modifier = modifier,
    )
}
