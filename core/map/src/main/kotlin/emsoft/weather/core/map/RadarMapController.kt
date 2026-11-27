package emsoft.weather.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap

/**
 * Kontroler kamery mapy [InteractiveRadarMap]: udostępnia płynne przybliżanie i oddalanie (`+` / `−`)
 * oraz informuje UI, czy osiągnięto granice przybliżenia ([canZoomIn], [canZoomOut]).
 */
@Stable
class RadarMapController(
    initialZoom: Double = DEFAULT_INITIAL_ZOOM,
    private val minZoom: Double = DEFAULT_MIN_ZOOM,
    private val maxZoom: Double = DEFAULT_MAX_ZOOM,
) {
    private var map: MapLibreMap? = null

    /** Bieżący poziom przybliżenia mapy (aktualizowany również przy gestach uszczypnięcia). */
    var zoom: Double by mutableDoubleStateOf(initialZoom.coerceIn(minZoom, maxZoom))
        private set

    val canZoomIn: Boolean get() = zoom < maxZoom - ZOOM_EPSILON
    val canZoomOut: Boolean get() = zoom > minZoom + ZOOM_EPSILON

    fun zoomIn() {
        val target = (zoom + ZOOM_STEP).coerceAtMost(maxZoom)
        zoom = target
        map?.animateCamera(CameraUpdateFactory.zoomTo(target), ZOOM_ANIMATION_MS)
    }

    fun zoomOut() {
        val target = (zoom - ZOOM_STEP).coerceAtLeast(minZoom)
        zoom = target
        map?.animateCamera(CameraUpdateFactory.zoomTo(target), ZOOM_ANIMATION_MS)
    }

    internal fun attach(mapLibreMap: MapLibreMap) {
        map = mapLibreMap
        zoom = mapLibreMap.cameraPosition.zoom.coerceIn(minZoom, maxZoom)
        mapLibreMap.addOnCameraMoveListener {
            zoom = mapLibreMap.cameraPosition.zoom.coerceIn(minZoom, maxZoom)
        }
        mapLibreMap.addOnCameraIdleListener {
            zoom = mapLibreMap.cameraPosition.zoom.coerceIn(minZoom, maxZoom)
        }
    }

    internal fun detach() {
        map = null
    }

    internal companion object {
        const val DEFAULT_INITIAL_ZOOM = 5.6
        const val DEFAULT_MIN_ZOOM = 2.0
        const val DEFAULT_MAX_ZOOM = 14.0
        private const val ZOOM_STEP = 1.0
        private const val ZOOM_EPSILON = 0.05
        private const val ZOOM_ANIMATION_MS = 220
    }
}

/** Tworzy i zapamiętuje [RadarMapController] dla ekranu pełnoekranowej mapy. */
@Composable
fun rememberRadarMapController(): RadarMapController = remember { RadarMapController() }
