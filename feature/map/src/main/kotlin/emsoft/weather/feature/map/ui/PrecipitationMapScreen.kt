package emsoft.weather.feature.map.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.designsystem.theme.isAppInDarkTheme
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.map.InteractiveRadarMap
import emsoft.weather.core.map.RadarMapController
import emsoft.weather.core.map.rememberMapAttribution
import emsoft.weather.core.map.rememberRadarMapController
import emsoft.weather.core.ui.appearance.locationScreenIsDark
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.SCREEN_PADDING
import emsoft.weather.core.ui.component.ScreenTopBar
import emsoft.weather.core.ui.component.SystemBarIcons
import emsoft.weather.feature.map.R
import emsoft.weather.feature.map.presentation.PrecipitationMapUiState
import emsoft.weather.feature.map.presentation.RadarFrameUi
import emsoft.weather.feature.map.presentation.RadarOverlayUi
import java.time.Instant

/** Znaczniki testowe pełnoekranowej mapy pogody. */
object MapTestTags {
    const val SURFACE = "map_surface"
    const val LAYER_SWITCHER = "map_layer_switcher"
    const val LEGEND_PILL = "map_legend_pill"
    const val LEGEND_CARD = "map_legend_card"
    const val LEGEND_COLLAPSE = "map_legend_collapse"
    const val TIMELINE_CARD = "map_timeline_card"
    const val TIMELINE_TIME = "map_timeline_time"
    const val TIMELINE_SCRUBBER = "map_timeline_scrubber"
    const val TIMELINE_TICK = "map_timeline_tick"
    const val TIMELINE_CENTER_INDICATOR = "map_timeline_center_indicator"
    const val PLAY_PAUSE = "map_play_pause"
    const val ZOOM_IN = "map_zoom_in"
    const val ZOOM_OUT = "map_zoom_out"
    const val RADAR_ERROR = "map_radar_error"
    const val ATTRIBUTION = "map_attribution"

    fun layerChip(layer: WeatherMapLayer): String = "map_layer_${layer.name.lowercase()}"
}

/**
 * Pełnoekranowy ekran mapy pogody (wektorowy podkład mapowy + przełącznik warstw aktywnego
 * dostawcy + generyczna legenda z wtyczki + kontrolki zoomu + dolna oś czasu).
 */
@Composable
internal fun PrecipitationMapScreen(
    uiState: PrecipitationMapUiState,
    onBack: () -> Unit,
    onSelectLayer: (WeatherMapLayer) -> Unit,
    onToggleLegend: () -> Unit,
    onSelectFrame: (Int) -> Unit,
    onTogglePlayback: () -> Unit,
    onRetryRadar: () -> Unit,
    modifier: Modifier = Modifier,
    mapController: RadarMapController = rememberRadarMapController(),
) {
    when (uiState) {
        is PrecipitationMapUiState.Loading -> LocationScreenFrame(
            isNight = uiState.isNight,
            title = stringResource(R.string.map_title),
            onBack = onBack,
            modifier = modifier,
        ) {
            LoadingPane()
        }
        is PrecipitationMapUiState.Missing -> LocationScreenFrame(
            isNight = uiState.isNight,
            title = stringResource(R.string.map_title),
            onBack = onBack,
            modifier = modifier,
        ) {
            MessagePane(stringResource(R.string.map_missing))
        }
        is PrecipitationMapUiState.Content -> PrecipitationMapContent(
            state = uiState,
            mapController = mapController,
            onBack = onBack,
            onSelectLayer = onSelectLayer,
            onToggleLegend = onToggleLegend,
            onSelectFrame = onSelectFrame,
            onTogglePlayback = onTogglePlayback,
            onRetryRadar = onRetryRadar,
            modifier = modifier,
        )
    }
}

@Composable
private fun PrecipitationMapContent(
    state: PrecipitationMapUiState.Content,
    mapController: RadarMapController,
    onBack: () -> Unit,
    onSelectLayer: (WeatherMapLayer) -> Unit,
    onToggleLegend: () -> Unit,
    onSelectFrame: (Int) -> Unit,
    onTogglePlayback: () -> Unit,
    onRetryRadar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = locationScreenIsDark(isAppInDarkTheme(), state.isNight)
    val uriHandler = LocalUriHandler.current
    val (attributionText, attributionUrl) = rememberMapAttribution()

    WeatherTheme(darkTheme = dark) {
        val colors = WeatherThemeTokens.colors
        SystemBarIcons(dark = !dark)

        val ready = state.overlay as? RadarOverlayUi.Ready
        val radarFrames = remember(ready?.frames) { ready?.frames?.map { it.frame }.orEmpty() }
        val selectedIndex = ready?.selectedIndex ?: 0
        val overlayOpacity = when (state.selectedLayer) {
            WeatherMapLayer.TEMPERATURE, WeatherMapLayer.TEMP_CHANGE -> 0.58f
            else -> 0.72f
        }

        Box(modifier.fillMaxSize().background(colors.background)) {
            // 1. Pełnoekranowa interaktywna mapa wektorowa (edge-to-edge).
            InteractiveRadarMap(
                geocode = state.geocode,
                darkTheme = dark,
                frames = radarFrames,
                selectedFrameIndex = selectedIndex,
                bottomContentPadding = TIMELINE_SHEET_HEIGHT + 56.dp,
                overlayOpacity = overlayOpacity,
                controller = mapController,
                modifier = Modifier.fillMaxSize().testTag(MapTestTags.SURFACE),
            )

            // 2. Subtelny gradient u góry, żeby nagłówek i pasek warstw były czytelne na każdej mapie.
            val topScrimColor = if (dark) Color(0xCC0D111A) else Color(0xCCF4F6F9)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(topScrimColor, Color.Transparent))),
            )

            // 3. Górna sekcja pływająca: pasek tytułu z atrybucją + poziomy przełącznik warstw.
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                    ScreenTopBar(
                        title = stringResource(state.selectedLayer.labelRes()),
                        onBack = onBack,
                        actions = {
                            AttributionChip(
                                text = attributionText,
                                onClick = { runCatching { uriHandler.openUri(attributionUrl) } },
                            )
                        },
                    )
                }
                if (state.availableLayers.size > 1) {
                    MapLayerSwitcher(
                        layers = state.availableLayers,
                        selectedLayer = state.selectedLayer,
                        onSelectLayer = onSelectLayer,
                    )
                }
            }

            // 4. Dolne sterowanie: kontrolki przybliżenia po lewej i legenda wybranej warstwy po prawej.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = SCREEN_PADDING, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    MapZoomControls(
                        canZoomIn = mapController.canZoomIn,
                        canZoomOut = mapController.canZoomOut,
                        onZoomIn = mapController::zoomIn,
                        onZoomOut = mapController::zoomOut,
                        modifier = Modifier.align(Alignment.BottomStart),
                    )
                    state.legend?.let { legend ->
                        PrecipitationLegend(
                            legend = legend,
                            expanded = state.isLegendExpanded,
                            unitSystem = state.unitSystem,
                            onToggle = onToggleLegend,
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }

                PrecipitationTimelineSheet(
                    overlay = state.overlay,
                    onSelectFrame = onSelectFrame,
                    onTogglePlayback = onTogglePlayback,
                    onRetryRadar = onRetryRadar,
                )
            }
        }
    }
}

/** Poziomy pasek pastylek przełączający wspierane warstwy pogodowe. */
@Composable
private fun MapLayerSwitcher(
    layers: List<WeatherMapLayer>,
    selectedLayer: WeatherMapLayer,
    onSelectLayer: (WeatherMapLayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val unselectedBg = if (colors.isDark) colors.listCard.copy(alpha = 0.92f) else colors.accentMuted.copy(alpha = 0.94f)

    LazyRow(
        contentPadding = PaddingValues(horizontal = SCREEN_PADDING),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().testTag(MapTestTags.LAYER_SWITCHER),
    ) {
        items(items = layers, key = { it.name }) { layer ->
            val isSelected = layer == selectedLayer
            Surface(
                onClick = { onSelectLayer(layer) },
                shape = RoundedCornerShape(18.dp),
                color = if (isSelected) colors.action else unselectedBg,
                contentColor = if (isSelected) colors.onAction else colors.onBackground,
                shadowElevation = if (isSelected) 3.dp else 1.5.dp,
                modifier = Modifier
                    .testTag(MapTestTags.layerChip(layer))
                    .semantics { selected = isSelected },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UiIcon(layer.glyph(), Modifier.size(16.dp))
                    Text(
                        text = stringResource(layer.labelRes()),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Pionowa pastylka przycisków przybliżania i oddalania mapy (`+` / `−`). */
@Composable
private fun MapZoomControls(
    canZoomIn: Boolean,
    canZoomOut: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val containerColor = if (colors.isDark) colors.listCard.copy(alpha = 0.94f) else colors.accentMuted.copy(alpha = 0.95f)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = colors.onBackground,
        shadowElevation = 2.dp,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(
                onClick = onZoomIn,
                enabled = canZoomIn,
                modifier = Modifier.size(42.dp).testTag(MapTestTags.ZOOM_IN),
            ) {
                UiIcon(
                    glyph = UiGlyph.ADD,
                    modifier = Modifier.size(20.dp),
                    contentDescription = stringResource(R.string.map_zoom_in),
                )
            }
            HorizontalDivider(
                modifier = Modifier.width(24.dp),
                color = colors.onBackground.copy(alpha = 0.16f),
            )
            IconButton(
                onClick = onZoomOut,
                enabled = canZoomOut,
                modifier = Modifier.size(42.dp).testTag(MapTestTags.ZOOM_OUT),
            ) {
                UiIcon(
                    glyph = UiGlyph.REMOVE,
                    modifier = Modifier.size(20.dp),
                    contentDescription = stringResource(R.string.map_zoom_out),
                )
            }
        }
    }
}

@Composable
private fun AttributionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val desc = stringResource(R.string.map_attribution_description)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.card.copy(alpha = 0.78f),
        contentColor = colors.textSecondary,
        modifier = modifier
            .testTag(MapTestTags.ATTRIBUTION)
            .semantics { contentDescription = desc },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@StringRes
private fun WeatherMapLayer.labelRes(): Int = when (this) {
    WeatherMapLayer.PRECIPITATION -> R.string.map_layer_precipitation
    WeatherMapLayer.CLOUDS_AND_PRECIPITATION -> R.string.map_layer_clouds_and_precipitation
    WeatherMapLayer.TEMPERATURE -> R.string.map_layer_temperature
    WeatherMapLayer.WIND -> R.string.map_layer_wind
    WeatherMapLayer.UV -> R.string.map_layer_uv
    WeatherMapLayer.WIND_GUST -> R.string.map_layer_wind_gust
    WeatherMapLayer.TEMP_CHANGE -> R.string.map_layer_temp_change
    WeatherMapLayer.PRECIP_24H -> R.string.map_layer_precip_24h
    WeatherMapLayer.SNOW_24H -> R.string.map_layer_snow_24h
    WeatherMapLayer.SNOW_FORECAST -> R.string.map_layer_snow_forecast
    WeatherMapLayer.ROAD_WEATHER -> R.string.map_layer_road_weather
}

private fun WeatherMapLayer.glyph(): UiGlyph = when (this) {
    WeatherMapLayer.PRECIPITATION -> UiGlyph.PRECIPITATION
    WeatherMapLayer.CLOUDS_AND_PRECIPITATION -> UiGlyph.CLOUD
    WeatherMapLayer.TEMPERATURE -> UiGlyph.THERMOMETER
    WeatherMapLayer.WIND -> UiGlyph.WIND
    WeatherMapLayer.UV -> UiGlyph.UV
    WeatherMapLayer.WIND_GUST -> UiGlyph.AIR
    WeatherMapLayer.TEMP_CHANGE -> UiGlyph.TRENDS
    WeatherMapLayer.PRECIP_24H -> UiGlyph.HUMIDITY
    WeatherMapLayer.SNOW_24H -> UiGlyph.SNOW
    WeatherMapLayer.SNOW_FORECAST -> UiGlyph.SNOW
    WeatherMapLayer.ROAD_WEATHER -> UiGlyph.ROAD
}

@Preview(showBackground = true)
@Composable
private fun PrecipitationMapScreenPreview() {
    val base = Instant.parse("2026-11-24T13:45:00Z")
    val frames = (0..12).map { i ->
        val ts = base.plusSeconds(i * 900L)
        val totalMin = 14 * 60 + 45 + i * 15
        val hh = (totalMin / 60) % 24
        val mm = totalMin % 60
        RadarFrameUi(
            frame = RadarFrame(ts, "https://tiles.example/{x}:{y}:{z}", isForecast = i > 0, maxZoom = 15),
            timeLabel = "%02d:%02d".format(hh, mm),
            hourTickLabel = if (mm == 0) hh.toString() else null,
        )
    }
    PrecipitationMapScreen(
        uiState = PrecipitationMapUiState.Content(
            locationName = "Białystok",
            geocode = Geocode(53.132, 23.168),
            isNight = false,
            unitSystem = UnitSystem.METRIC,
            selectedLayer = WeatherMapLayer.PRECIPITATION,
            overlay = RadarOverlayUi.Ready(frames = frames, selectedIndex = 0, isPlaying = false),
            isLegendExpanded = false,
        ),
        onBack = {},
        onSelectLayer = {},
        onToggleLegend = {},
        onSelectFrame = {},
        onTogglePlayback = {},
        onRetryRadar = {},
    )
}
