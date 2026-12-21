package com.nokk.mobile.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.view.Gravity
import android.view.MotionEvent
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nokk.mobile.BuildConfig
import com.nokk.mobile.ski.SkiBox
import com.nokk.mobile.ski.SkiGeoPoint
import com.nokk.mobile.ski.SkiMapCalc
import com.nokk.mobile.ski.SkiPoint
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import java.util.concurrent.TimeUnit

private const val TRACK_COLOR = "#D500F9"
private const val TRACK_CASING = "#FFFFFF"
private const val TRACK_SHADOW = "#000000"
private const val START_COLOR = "#2E7D32"
private const val END_COLOR = "#E53935"
private const val HERE_COLOR = "#1E88E5"
private const val ACCURACY_FILL = "#1E88E5"

/** Stili vettoriali OpenFreeMap: nitidi a ogni zoom e già adatti a chiaro/scuro. */
private const val LIGHT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"

/** Livello trasparente delle piste da sci (OpenSnowMap, CC-BY-SA). */
private const val PISTES_TILE_URL = "https://tiles.opensnowmap.org/pistes/{z}/{x}/{y}.png"

/** Centro e zoom iniziali se il GPS non ha ancora una posizione (Dolomiti). */
private const val DEFAULT_LAT = 46.6
private const val DEFAULT_LON = 11.9
private const val DEFAULT_ZOOM = 7.0
private const val POSITION_ZOOM = 13.0

/** Cerchio di precisione mostrato solo se il GPS è abbastanza preciso. */
private const val MAX_ACCURACY_M = 500f

private const val SRC_TRACK = "nokk-track"
private const val SRC_START = "nokk-start"
private const val SRC_END = "nokk-end"
private const val SRC_ACCURACY = "nokk-accuracy"
private const val SRC_HERE = "nokk-here"
private const val SRC_PISTES = "nokk-pistes"
private const val SRC_SELECTED = "nokk-selected-piste"
private const val SRC_VECTOR = "openmaptiles"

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

private fun emptyFc(): FeatureCollection = FeatureCollection.fromFeatures(emptyArray<Feature>())

private fun pointFc(lat: Double, lon: Double): FeatureCollection =
    FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(lon, lat)))

private fun lineFc(points: List<Point>): FeatureCollection =
    FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(points)))

private fun polygonFc(ring: List<Point>): FeatureCollection =
    FeatureCollection.fromFeature(
        Feature.fromGeometry(Polygon.fromLngLats(listOf(ring + ring.first()))),
    )

/** Il server delle tessere deve riconoscere l'app (politiche OSM e OpenSnowMap). */
private var tileHttpConfigured = false

private fun configureTileHttp(context: Context) {
    if (tileHttpConfigured) return
    tileHttpConfigured = true
    // MapLibre vuole l'istanza pronta prima di creare la MapView.
    MapLibre.getInstance(context.applicationContext)
    runCatching {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "NOKK-Mobile/${BuildConfig.VERSION_NAME} (https://github.com/MrFranz2010/nokk-mobile)",
                    )
                    .build()
                chain.proceed(request)
            }
            .build()
        HttpRequestUtil.setOkHttpClient(client)
    }
}

/** Stile minimo senza rete: la traccia e i marker restano visibili anche offline. */
private fun offlineStyleJson(dark: Boolean): String =
    """{"version":8,"name":"NOKK offline","sources":{},"layers":[""" +
        """{"id":"nokk-background","type":"background","paint":{"background-color":"${if (dark) "#101418" else "#F2EFEA"}"}}""" +
        """]}"""

private fun peaksLayer(dark: Boolean): SymbolLayer = SymbolLayer("nokk-peaks", SRC_VECTOR)
    .withSourceLayer("mountain_peak")
    .withFilter(Expression.all(Expression.has("name"), Expression.has("ele")))
    .withProperties(
        PropertyFactory.textField(
            Expression.concat(
                Expression.get("name"),
                Expression.literal("\n"),
                Expression.toString(Expression.get("ele")),
                Expression.literal(" m"),
            ),
        ),
        PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
        PropertyFactory.textSize(11f),
        PropertyFactory.textColor(if (dark) "#E8E8E8" else "#4E342E"),
        PropertyFactory.textHaloColor(if (dark) "#121212" else "#FFFFFF"),
        PropertyFactory.textHaloWidth(1.5f),
        PropertyFactory.textMaxWidth(8f),
        PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
    )

private fun trackShadowLayer(): LineLayer = LineLayer("nokk-track-shadow", SRC_TRACK).withProperties(
    PropertyFactory.lineColor(TRACK_SHADOW),
    PropertyFactory.lineOpacity(0.35f),
    PropertyFactory.lineWidth(12f),
    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
)

private fun trackCasingLayer(): LineLayer = LineLayer("nokk-track-casing", SRC_TRACK).withProperties(
    PropertyFactory.lineColor(TRACK_CASING),
    PropertyFactory.lineOpacity(0.92f),
    PropertyFactory.lineWidth(7.5f),
    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
)

private fun trackLineLayer(): LineLayer = LineLayer("nokk-track-line", SRC_TRACK).withProperties(
    PropertyFactory.lineColor(TRACK_COLOR),
    PropertyFactory.lineOpacity(1f),
    PropertyFactory.lineWidth(5f),
    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
)

private fun selectedPisteLayer(): LineLayer = LineLayer("nokk-selected-piste", SRC_SELECTED).withProperties(
    PropertyFactory.lineColor("#FFD600"),
    PropertyFactory.lineOpacity(1f),
    PropertyFactory.lineWidth(8f),
    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
)

private fun accuracyFillLayer(): FillLayer = FillLayer("nokk-accuracy-fill", SRC_ACCURACY).withProperties(
    PropertyFactory.fillColor(ACCURACY_FILL),
    PropertyFactory.fillOpacity(0.14f),
)

private fun accuracyLineLayer(): LineLayer = LineLayer("nokk-accuracy-line", SRC_ACCURACY).withProperties(
    PropertyFactory.lineColor(ACCURACY_FILL),
    PropertyFactory.lineOpacity(0.4f),
    PropertyFactory.lineWidth(1.5f),
)

private fun dotLayer(id: String, sourceId: String, color: String, radius: Float): CircleLayer =
    CircleLayer(id, sourceId).withProperties(
        PropertyFactory.circleColor(color),
        PropertyFactory.circleRadius(radius),
        PropertyFactory.circleStrokeColor("#FFFFFF"),
        PropertyFactory.circleStrokeWidth(2f),
    )

private class SkiMapController(
    val mapView: MapView,
    val density: Float,
    val onMapTap: (Double, Double) -> Unit = { _, _ -> },
) {
    var map: MapLibreMap? = null
    var onUserMove: () -> Unit = {}

    private var style: Style? = null
    private var styleDark: Boolean? = null
    private var fallbackUsed = false

    private var fittedTrack = false
    private var centered = false
    private var defaulted = false

    // Ultimi valori arrivati da Compose.
    private var points: List<SkiPoint> = emptyList()
    private var sampled: List<SkiPoint> = emptyList()
    private var live = false
    private var follow = true
    private var here: MapFix? = null
    private var dark = false
    private var selectedPiste: List<SkiGeoPoint> = emptyList()

    private var trackSrc: GeoJsonSource? = null
    private var startSrc: GeoJsonSource? = null
    private var endSrc: GeoJsonSource? = null
    private var accuracySrc: GeoJsonSource? = null
    private var hereSrc: GeoJsonSource? = null
    private var selectedSrc: GeoJsonSource? = null

    fun onMapReady(m: MapLibreMap) {
        map = m
        m.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) onUserMove()
        }
        m.addOnMapClickListener { point ->
            onMapTap(point.latitude, point.longitude)
            true
        }
        applyStyle()
        applyCamera()
    }

    fun onStyleFailed() {
        if (fallbackUsed) return
        fallbackUsed = true
        loadStyle(fromFallback = true)
    }

    fun update(
        points: List<SkiPoint>,
        sampled: List<SkiPoint>,
        live: Boolean,
        follow: Boolean,
        here: MapFix?,
        dark: Boolean,
        selectedPiste: List<SkiGeoPoint> = emptyList(),
    ) {
        this.points = points
        this.sampled = sampled
        this.live = live
        this.follow = follow
        this.here = here
        this.dark = dark
        this.selectedPiste = selectedPiste
        applyStyle()
        pushData()
        applyCamera()
    }

    fun zoomBy(zoomIn: Boolean) {
        val m = map ?: return
        runCatching {
            m.animateCamera(
                if (zoomIn) CameraUpdateFactory.zoomIn() else CameraUpdateFactory.zoomOut(),
                200,
            )
        }
    }

    fun recenter() {
        applyCamera(forceFit = true)
    }

    private fun applyStyle() {
        val m = map ?: return
        val wantDark = dark
        if (styleDark == wantDark && style != null) return
        styleDark = wantDark
        style = null
        fallbackUsed = false
        loadStyle(fromFallback = false)
    }

    /**
     * Carica lo stile di base (OpenFreeMap) e ci aggiunge sopra le piste
     * OpenSnowMap, le cime, la traccia, partenza/arrivo, precisione e pallino
     * della posizione. Se la rete manca, [onStyleFailed] carica lo stile
     * minimo offline, così la traccia resta visibile lo stesso.
     */
    private fun loadStyle(fromFallback: Boolean) {
        val m = map ?: return
        val isDark = styleDark == true

        val tileSet = TileSet("nokk-opensnowmap-pistes", PISTES_TILE_URL).apply {
            minZoom = 10f
            maxZoom = 17f
        }
        val pistes = RasterSource(SRC_PISTES, tileSet, 256)
        val track = GeoJsonSource(SRC_TRACK, emptyFc())
        val start = GeoJsonSource(SRC_START, emptyFc())
        val end = GeoJsonSource(SRC_END, emptyFc())
        val accuracy = GeoJsonSource(SRC_ACCURACY, emptyFc())
        val hereSrc = GeoJsonSource(SRC_HERE, emptyFc())
        val selected = GeoJsonSource(SRC_SELECTED, emptyFc())
        trackSrc = track
        startSrc = start
        endSrc = end
        accuracySrc = accuracy
        this.hereSrc = hereSrc
        selectedSrc = selected

        val layers: List<Layer> = buildList {
            // Nello stile offline manca la sorgente vettoriale: niente cime.
            if (!fromFallback) add(peaksLayer(isDark))
            add(RasterLayer("nokk-pistes", SRC_PISTES).withProperties(
                PropertyFactory.rasterOpacity(0.9f),
                PropertyFactory.rasterFadeDuration(0f),
            ))
            add(accuracyFillLayer())
            add(accuracyLineLayer())
            add(selectedPisteLayer())
            add(trackShadowLayer())
            add(trackCasingLayer())
            add(trackLineLayer())
            add(dotLayer("nokk-start", SRC_START, START_COLOR, 7f))
            add(dotLayer("nokk-end", SRC_END, END_COLOR, 7f))
            add(
                CircleLayer("nokk-here-halo", SRC_HERE).withProperties(
                    PropertyFactory.circleColor(HERE_COLOR),
                    PropertyFactory.circleRadius(14f),
                    PropertyFactory.circleOpacity(0.2f),
                ),
            )
            add(
                CircleLayer("nokk-here-ring", SRC_HERE).withProperties(
                    PropertyFactory.circleColor("#FFFFFF"),
                    PropertyFactory.circleRadius(7f),
                ),
            )
            add(
                CircleLayer("nokk-here-core", SRC_HERE).withProperties(
                    PropertyFactory.circleColor(HERE_COLOR),
                    PropertyFactory.circleRadius(5f),
                ),
            )
        }

        val builder = if (fromFallback) {
            Style.Builder().fromJson(offlineStyleJson(isDark))
        } else {
            Style.Builder().fromUri(if (isDark) DARK_STYLE_URL else LIGHT_STYLE_URL)
        }
        builder
            .withSource(pistes)
            .withSource(track)
            .withSource(start)
            .withSource(end)
            .withSource(accuracy)
            .withSource(hereSrc)
            .withSource(selected)
        for (layer in layers) builder.withLayer(layer)

        m.setStyle(builder) { loaded ->
            style = loaded
            pushData()
        }
    }

    private fun pushData() {
        if (style == null) return
        val geo = sampled.map { Point.fromLngLat(it.lon, it.lat) }
        val hasTrack = geo.size >= 2

        trackSrc?.setGeoJson(if (hasTrack) lineFc(geo) else emptyFc())
        startSrc?.setGeoJson(if (hasTrack) pointFc(sampled.first().lat, sampled.first().lon) else emptyFc())
        endSrc?.setGeoJson(if (hasTrack) pointFc(sampled.last().lat, sampled.last().lon) else emptyFc())

        val fix = here
        val accuracyM = fix?.accuracyM ?: 0f
        val ring = if (live && fix != null && accuracyM > 0f && accuracyM <= MAX_ACCURACY_M) {
            SkiMapCalc.accuracyCircle(fix.lat, fix.lon, accuracyM.toDouble())
                .map { Point.fromLngLat(it.lon, it.lat) }
        } else {
            emptyList()
        }
        accuracySrc?.setGeoJson(if (ring.size >= 3) polygonFc(ring) else emptyFc())
        hereSrc?.setGeoJson(if (live && fix != null) pointFc(fix.lat, fix.lon) else emptyFc())
        val selectedGeo = selectedPiste.map { Point.fromLngLat(it.lon, it.lat) }
        selectedSrc?.setGeoJson(
            if (selectedGeo.size >= 2) lineFc(selectedGeo) else emptyFc(),
        )
    }

    private fun visibleBounds(m: MapLibreMap): LatLngBounds? =
        runCatching { m.projection.visibleRegion.latLngBounds }.getOrNull()

    private fun applyCamera(forceFit: Boolean = false) {
        val m = map ?: return

        val box = SkiMapCalc.bounds(points)
        if (box == null) {
            val fix = here ?: lastKnownLocation(mapView.context)
            if (fix != null) {
                val target = LatLng(fix.lat, fix.lon)
                val inside = visibleBounds(m)?.contains(target) ?: false
                if (!centered || forceFit || (live && follow && !inside)) {
                    val first = !centered || forceFit
                    centered = true
                    val zoom = if (first) POSITION_ZOOM else m.cameraPosition.zoom
                    m.animateCamera(
                        CameraUpdateFactory.newCameraPosition(
                            CameraPosition.Builder().target(target).zoom(zoom).build(),
                        ),
                        250,
                    )
                }
            } else if (!defaulted || forceFit) {
                defaulted = true
                m.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(DEFAULT_LAT, DEFAULT_LON))
                            .zoom(DEFAULT_ZOOM)
                            .build(),
                    ),
                )
            }
            return
        }

        val last = points.last()
        when {
            !fittedTrack || forceFit -> fitTrack(m, box)
            live && follow -> {
                val inside = visibleBounds(m)?.contains(LatLng(last.lat, last.lon)) ?: true
                if (!inside) fitTrack(m, box)
            }
        }
    }

    private fun fitTrack(m: MapLibreMap, box: SkiBox, attempt: Int = 0) {
        if (mapView.width <= 0 || mapView.height <= 0) {
            if (attempt < 10) mapView.post { fitTrack(m, box, attempt + 1) }
            return
        }
        val spanLat = box.maxLat - box.minLat
        val spanLon = box.maxLon - box.minLon
        if (spanLat < 0.00002 && spanLon < 0.00002) {
            fittedTrack = true
            m.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng((box.minLat + box.maxLat) / 2.0, (box.minLon + box.maxLon) / 2.0),
                    16.0,
                ),
                250,
            )
        } else {
            fittedTrack = true
            // lat nord, lon est, lat sud, lon ovest.
            val bounds = LatLngBounds.from(box.maxLat, box.maxLon, box.minLat, box.minLon)
            val pad = (40f * density).toInt()
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, pad), 300)
        }
    }
}

private fun createSkiMap(
    context: Context,
    onUserMove: () -> Unit,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
): SkiMapController {
    configureTileHttp(context)
    val options = MapLibreMapOptions()
        .logoEnabled(false)
        .attributionEnabled(false)
        .compassEnabled(false)
        .rotateGesturesEnabled(false)
        .tiltGesturesEnabled(false)
        .minZoomPreference(5.0)
        .maxZoomPreference(19.0)
    val mapView = MapView(context, options)
    mapView.onCreate(null)
    mapView.onStart()
    mapView.onResume()
    // Dentro una schermata che scorre, il trascinamento sulla mappa non deve
    // far scorrere la pagina.
    mapView.setOnTouchListener { view, event ->
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            view.parent?.requestDisallowInterceptTouchEvent(true)
        }
        false
    }
    val controller = SkiMapController(mapView, context.resources.displayMetrics.density, onMapTap)
    controller.onUserMove = onUserMove
    mapView.addOnDidFailLoadingMapListener { controller.onStyleFailed() }
    mapView.getMapAsync { map -> controller.onMapReady(map) }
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
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    selectedPiste: List<SkiGeoPoint> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sampled = remember(points) { SkiMapCalc.sampleForMap(points) }
    var controllerRef by remember { mutableStateOf<SkiMapController?>(null) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val view = mapViewRef
            if (view != null) {
                runCatching {
                    when (event) {
                        Lifecycle.Event.ON_START -> view.onStart()
                        Lifecycle.Event.ON_RESUME -> view.onResume()
                        Lifecycle.Event.ON_PAUSE -> view.onPause()
                        Lifecycle.Event.ON_STOP -> view.onStop()
                        Lifecycle.Event.ON_DESTROY -> view.onDestroy()
                        else -> Unit
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val controller = createSkiMap(ctx, { onFollowChange(false) }, onMapTap)
                controllerRef = controller
                mapViewRef = controller.mapView
                controller.mapView
            },
            update = update@{ map ->
                val controller = controllerRef ?: return@update
                if (controller.mapView !== map) return@update
                controller.update(
                    points = points,
                    sampled = sampled,
                    live = live,
                    follow = follow,
                    here = here,
                    dark = dark,
                    selectedPiste = selectedPiste,
                )
            },
            onRelease = { map ->
                controllerRef = null
                mapViewRef = null
                runCatching {
                    map.onPause()
                    map.onStop()
                    map.onDestroy()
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
                    controllerRef?.recenter()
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
                onClick = { controllerRef?.zoomBy(true) },
            )
            MapButton(
                text = "−",
                description = "Zoom indietro",
                square = true,
                onClick = { controllerRef?.zoomBy(false) },
            )
        }

        if (fullscreen) {
            Text(
                "Mappa © OpenFreeMap · © OpenMapTiles · dati © OpenStreetMap · piste © OpenSnowMap (CC-BY-SA)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, end = 64.dp, bottom = 10.dp)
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
 * Mappa della sezione Sci: base vettoriale OpenFreeMap (nitida a ogni zoom,
 * stile scuro con i temi scuri), piste da sci colorate di OpenSnowMap, cime
 * con quota, traccia del percorso (rosa con bordo bianco) e posizione attuale
 * (pallino blu con alone e cerchio di precisione). Con [live] la mappa segue
 * il percorso; se la sposti compare «Ricentra». «Ingrandisci» apre la mappa a
 * schermo intero. Senza rete restano visibili traccia e marker, non la mappa
 * di base.
 */
@Composable
fun SkiTrackMap(
    points: List<SkiPoint>,
    live: Boolean,
    hint: String?,
    modifier: Modifier = Modifier,
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    selectedPiste: List<SkiGeoPoint> = emptyList(),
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
                    onMapTap = onMapTap,
                    selectedPiste = selectedPiste,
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
        onMapTap = onMapTap,
        selectedPiste = selectedPiste,
        modifier = modifier,
    )
}
