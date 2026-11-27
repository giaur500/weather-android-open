package emsoft.weather.core.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.RadarFrame
import java.util.Locale
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Point

/**
 * Pełnoekranowa, interaktywna wektorowa mapa pogodowa (MapLibre Native + OpenFreeMap + warstwy
 * rastrowe z aktywnego backendu).
 *
 * - Warstwa opadów jest wstawiana **pod granicami państw i etykietami miast** (jak na makiecie),
 *   z wąskim oknem wstępnie załadowanych klatek ([RadarLayerWindow]) przełączanych przez `rasterOpacity`
 *   dla płynnej animacji bez mrugania.
 * - Etykiety miast i krajów są dynamicznie lokalizowane według języka urządzenia (`name:pl` itd.).
 * - Czerwona pinezka jest warstwą symbolową zakotwiczoną w punkcie lokalizacji (porusza się z mapą).
 * - W środowisku JVM (Robolectric) oraz w `@Preview` renderuje bezpieczne tło zastępcze.
 */
@Composable
fun InteractiveRadarMap(
    geocode: Geocode,
    darkTheme: Boolean,
    frames: List<RadarFrame>,
    selectedFrameIndex: Int,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = 0.dp,
    overlayOpacity: Float = DEFAULT_OVERLAY_OPACITY,
    controller: RadarMapController = rememberRadarMapController(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val inspectionMode = LocalInspectionMode.current
    val entryPoint = remember(context, inspectionMode) {
        if (!inspectionMode && MapLibreRuntime.isNativeSupported()) {
            MapLibreRuntime.entryPointOrNull(context)
        } else {
            null
        }
    }

    if (entryPoint == null) {
        Box(modifier) {
            MapPlaceholderBackground(darkTheme = darkTheme, modifier = Modifier.fillMaxSize())
        }
        return
    }

    val configuration = LocalConfiguration.current
    val languageCode = remember(configuration) {
        configuration.locales.get(0)?.language ?: Locale.getDefault().language
    }

    // Inicjalizacja MapLibre przed utworzeniem instancji MapView.
    val mapView = remember(context) {
        MapLibreRuntime.ensureInitialized(context, entryPoint.mapHttpClient())
        MapView(context).apply { onCreate(null) }
    }

    var mapController by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }
    var radarAnchorLayerId by remember { mutableStateOf<String?>(null) }
    var attachedFrames by remember { mutableStateOf<Map<Int, FrameLayerHandle>>(emptyMap()) }
    var patchedStyle by remember(darkTheme, languageCode) { mutableStateOf<PatchedStyle?>(null) }

    LaunchedEffect(darkTheme, languageCode) {
        patchedStyle = entryPoint.styleRepository().loadPatchedStyle(
            darkTheme = darkTheme,
            languageCode = languageCode,
            embeddedRadarFrame = null,
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!started) {
                        mapView.onStart()
                        started = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!resumed) {
                        mapView.onResume()
                        resumed = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        mapView.onPause()
                        resumed = false
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (started) {
                        mapView.onStop()
                        started = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            controller.detach()
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    val latestGeocode by rememberUpdatedState(geocode)
    val bottomPaddingPx = with(density) { bottomContentPadding.roundToPx() }
    val pinBitmap = remember(density.density) { MapPinBitmap.create(density.density, sizeDp = 36f) }

    // Ładowanie stylu (z fallbackiem na bezpośredni URL, gdyby wstępne pobranie JSON zawiodło).
    LaunchedEffect(mapController, patchedStyle, darkTheme) {
        val map = mapController ?: return@LaunchedEffect
        val builder = patchedStyle?.let { Style.Builder().fromJson(it.json) }
            ?: Style.Builder().fromUri(entryPoint.styleConfig().styleUrl(darkTheme))
        loadedStyle = null
        attachedFrames = emptyMap()
        radarAnchorLayerId = patchedStyle?.radarAnchorLayerId
        map.setStyle(builder) { style ->
            loadedStyle = style
            if (radarAnchorLayerId == null) {
                radarAnchorLayerId = findAnchorLayerIdInStyle(style)
            }
            installLocationPin(style, pinBitmap, latestGeocode)
        }
    }

    // Aktualizacja pozycji pinezki przy zmianie współrzędnych.
    LaunchedEffect(loadedStyle, geocode) {
        val style = loadedStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(PIN_SOURCE_ID)
        if (source != null) {
            source.setGeoJson(Point.fromLngLat(geocode.longitude, geocode.latitude))
        }
    }

    // Synchronizacja okna aktywnych warstw radaru z wybraną klatką (płynna animacja przez opacity).
    LaunchedEffect(loadedStyle, frames, selectedFrameIndex, radarAnchorLayerId, overlayOpacity) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        attachedFrames = syncRadarWindow(
            style = style,
            frames = frames,
            selectedIndex = selectedFrameIndex,
            anchorLayerId = radarAnchorLayerId,
            overlayOpacity = overlayOpacity,
            currentHandles = attachedFrames,
        )
    }

    AndroidView(
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    map.uiSettings.apply {
                        isLogoEnabled = false
                        isAttributionEnabled = false
                        isCompassEnabled = false
                        isTiltGesturesEnabled = false
                        isRotateGesturesEnabled = false
                    }
                    map.setMinZoomPreference(RadarMapController.DEFAULT_MIN_ZOOM)
                    map.setMaxZoomPreference(RadarMapController.DEFAULT_MAX_ZOOM)
                    map.cameraPosition = CameraPosition.Builder()
                        .target(LatLng(latestGeocode.latitude, latestGeocode.longitude))
                        .zoom(controller.zoom)
                        .padding(0.0, 0.0, 0.0, bottomPaddingPx.toDouble())
                        .build()
                    controller.attach(map)
                    mapController = map
                }
            }
        },
        modifier = modifier,
    )
}

/** Zwraca tekst i adres atrybucji skonfigurowanego podkładu (np. OpenFreeMap + OpenStreetMap). */
@Composable
fun rememberMapAttribution(): Pair<String, String> {
    val context = LocalContext.current
    val inspectionMode = LocalInspectionMode.current
    return remember(context, inspectionMode) {
        val config = if (!inspectionMode) MapLibreRuntime.entryPointOrNull(context)?.styleConfig() else null
        val resolved = config ?: MapStyleConfig()
        resolved.attributionText to resolved.attributionUrl
    }
}

private data class FrameLayerHandle(
    val sourceId: String,
    val layerId: String,
    val urlTemplate: String,
)

private fun syncRadarWindow(
    style: Style,
    frames: List<RadarFrame>,
    selectedIndex: Int,
    anchorLayerId: String?,
    overlayOpacity: Float,
    currentHandles: Map<Int, FrameLayerHandle>,
): Map<Int, FrameLayerHandle> {
    val desiredIndices = RadarLayerWindow.activeIndices(frames.size, selectedIndex)
    val updated = LinkedHashMap<Int, FrameLayerHandle>(desiredIndices.size)

    // 1. Usuwamy warstwy spoza okna (albo ze zmienionym URL po zmianie warstwy / odświeżeniu serii).
    for ((index, handle) in currentHandles) {
        val frame = frames.getOrNull(index)
        val keep = index in desiredIndices && frame != null && frame.tileUrlTemplate == handle.urlTemplate
        if (keep) {
            updated[index] = handle
        } else {
            style.removeLayer(handle.layerId)
            style.removeSource(handle.sourceId)
        }
    }

    // 2. Dodajemy brakujące klatki z okna poniżej warstwy granic / etykiet.
    for (index in desiredIndices) {
        if (index in updated) continue
        val frame = frames[index]
        val sourceId = RadarLayerWindow.sourceId(frame.tileUrlTemplate)
        val layerId = RadarLayerWindow.layerId(frame.tileUrlTemplate)

        // Bezpieczne oczyszczenie na wypadek zbieżności ID po odświeżeniu.
        if (style.getLayer(layerId) != null) style.removeLayer(layerId)
        if (style.getSource(sourceId) != null) style.removeSource(sourceId)

        val tileSet = TileSet("2.2.0", frame.tileUrlTemplate).apply {
            minZoom = 0f
            maxZoom = frame.maxZoom.toFloat()
        }
        style.addSource(RasterSource(sourceId, tileSet, TILE_SIZE_PX))

        val initialOpacity = if (index == selectedIndex) overlayOpacity else 0f
        val layer = RasterLayer(layerId, sourceId).withProperties(
            PropertyFactory.rasterOpacity(initialOpacity),
            PropertyFactory.rasterFadeDuration(0f),
        )
        if (anchorLayerId != null && style.getLayer(anchorLayerId) != null) {
            style.addLayerBelow(layer, anchorLayerId)
        } else {
            style.addLayer(layer)
        }
        updated[index] = FrameLayerHandle(sourceId, layerId, frame.tileUrlTemplate)
    }

    // 3. Przełączamy widoczność wyłącznie przez rasterOpacity (bez mrugania).
    for ((index, handle) in updated) {
        val targetOpacity = if (index == selectedIndex) overlayOpacity else 0f
        style.getLayerAs<RasterLayer>(handle.layerId)?.setProperties(
            PropertyFactory.rasterOpacity(targetOpacity),
        )
    }

    return updated
}

private fun installLocationPin(style: Style, pinBitmap: android.graphics.Bitmap, geocode: Geocode) {
    style.addImage(PIN_IMAGE_ID, pinBitmap)
    val point = Point.fromLngLat(geocode.longitude, geocode.latitude)
    if (style.getSource(PIN_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(PIN_SOURCE_ID, point))
    }
    if (style.getLayer(PIN_LAYER_ID) == null) {
        style.addLayer(
            SymbolLayer(PIN_LAYER_ID, PIN_SOURCE_ID).withProperties(
                PropertyFactory.iconImage(PIN_IMAGE_ID),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }
}

private fun findAnchorLayerIdInStyle(style: Style): String? {
    val layers = style.layers
    val boundary = layers.firstOrNull { layer ->
        val id = layer.id.lowercase()
        id.startsWith("boundary") || id.contains("border")
    }
    if (boundary != null) return boundary.id
    return layers.firstOrNull { it is SymbolLayer }?.id
}

private const val TILE_SIZE_PX = 256
private const val DEFAULT_OVERLAY_OPACITY = 0.72f
private const val PIN_IMAGE_ID = "wx-location-pin-image"
private const val PIN_SOURCE_ID = "wx-location-pin-source"
private const val PIN_LAYER_ID = "wx-location-pin-layer"
