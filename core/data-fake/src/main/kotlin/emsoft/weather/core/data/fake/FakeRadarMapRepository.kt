package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.LegendMiniStripSpec
import emsoft.weather.core.domain.model.LegendRowSpec
import emsoft.weather.core.domain.model.LegendSectionSpec
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.RadarTimeline
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.RadarMapRepository
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Atrapa serii czasowej warstw mapy dla testów: odzwierciedla trzy typy osi
 * z produkcyjnego backendu (mieszana 15-min, obserwacyjna −1h45m oraz prognoza godzinowa +47h).
 */
class FakeRadarMapRepository(
    private val clock: Clock = Clock.systemUTC(),
    private val simulatedDelayMillis: Long = 0L,
    supportedLayers: List<WeatherMapLayer> = WeatherMapLayer.entries,
    private val legends: Map<WeatherMapLayer, MapLegendSpec> = DEFAULT_LEGENDS,
) : RadarMapRepository {

    private val layers = MutableStateFlow(supportedLayers)

    var failure: WeatherError? = null
    var unavailable: Boolean = false
    val requestedLayers = mutableListOf<WeatherMapLayer>()
    val loadCalls: Int get() = requestedLayers.size

    fun setSupportedLayers(supportedLayers: List<WeatherMapLayer>) {
        layers.value = supportedLayers
    }

    override fun observeSupportedLayers(): Flow<List<WeatherMapLayer>> = layers

    override fun legend(layer: WeatherMapLayer): MapLegendSpec? = legends[layer]

    override suspend fun loadPrecipitationTimeline(
        layer: WeatherMapLayer,
        forceRefresh: Boolean,
    ): RadarTimelineOutcome {
        requestedLayers += layer
        if (simulatedDelayMillis > 0L) delay(simulatedDelayMillis)
        if (unavailable || layer !in layers.value) return RadarTimelineOutcome.Unavailable
        failure?.let { return RadarTimelineOutcome.Failed(it) }

        val now = clock.instant()
        val anchorEpoch = (now.epochSecond / QUARTER_HOUR_SECONDS) * QUARTER_HOUR_SECONDS
        val tag = layer.name.lowercase()
        val (frames, initialIndex) = when (layer) {
            WeatherMapLayer.SNOW_FORECAST -> {
                val firstHourEpoch = ((now.epochSecond / HOUR_SECONDS) + 1L) * HOUR_SECONDS
                val runEpoch = firstHourEpoch - HOUR_SECONDS
                val hourly = (0 until SNOW_FORECAST_HOURS).map { h ->
                    val fts = firstHourEpoch + h * HOUR_SECONDS
                    RadarFrame(
                        timestamp = Instant.ofEpochSecond(fts),
                        tileUrlTemplate = "https://demo.invalid/v3/TileServer/tile/${tag}_fcst?ts=$runEpoch&fts=$fts&xyz={x}:{y}:{z}",
                        isForecast = true,
                        maxZoom = 13,
                    )
                }
                hourly to 0
            }
            WeatherMapLayer.WIND_GUST,
            WeatherMapLayer.TEMP_CHANGE,
            WeatherMapLayer.PRECIP_24H,
            WeatherMapLayer.SNOW_24H,
            WeatherMapLayer.ROAD_WEATHER,
            -> {
                val obsOnly = (-(OBS_ONLY_STEPS - 1)..0).map { step ->
                    val ts = anchorEpoch + step * QUARTER_HOUR_SECONDS
                    RadarFrame(
                        timestamp = Instant.ofEpochSecond(ts),
                        tileUrlTemplate = "https://demo.invalid/v3/TileServer/tile/${tag}_obs?ts=$ts&xyz={x}:{y}:{z}",
                        isForecast = false,
                        maxZoom = 13,
                    )
                }
                obsOnly to obsOnly.lastIndex
            }
            else -> {
                val mixed = (-PAST_QUARTERS..FUTURE_QUARTERS).map { step ->
                    val ts = anchorEpoch + step * QUARTER_HOUR_SECONDS
                    val isForecast = step > 0
                    val url = if (isForecast) {
                        "https://demo.invalid/v3/TileServer/tile/${tag}_fcst?ts=$anchorEpoch&fts=$ts&xyz={x}:{y}:{z}"
                    } else {
                        "https://demo.invalid/v3/TileServer/tile/${tag}_obs?ts=$ts&xyz={x}:{y}:{z}"
                    }
                    RadarFrame(
                        timestamp = Instant.ofEpochSecond(ts),
                        tileUrlTemplate = url,
                        isForecast = isForecast,
                        maxZoom = if (isForecast && layer == WeatherMapLayer.PRECIPITATION) 15 else 13,
                    )
                }
                mixed to PAST_QUARTERS
            }
        }
        return RadarTimelineOutcome.Ready(
            RadarTimeline(
                frames = frames,
                initialFrameIndex = initialIndex,
                fetchedAt = now,
            ),
        )
    }

    companion object {
        private const val QUARTER_HOUR_SECONDS = 900L
        private const val HOUR_SECONDS = 3600L
        private const val PAST_QUARTERS = 8 // 2 godziny wstecz
        private const val FUTURE_QUARTERS = 27 // +6 godz. 45 min
        private const val OBS_ONLY_STEPS = 8 // −1 godz. 45 min .. teraz
        private const val SNOW_FORECAST_HOURS = 48 // +47 godz.

        val DEFAULT_LEGENDS: Map<WeatherMapLayer, MapLegendSpec> = mapOf(
            WeatherMapLayer.PRECIPITATION to MapLegendSpec(
                collapsedLeftMetric = LocalizedText.of("Light", "Lekkie"),
                collapsedRightMetric = LocalizedText.of("Heavy", "Obfite"),
                miniStrips = listOf(
                    LegendMiniStripSpec(listOf(0xFF6AD44E, 0xFFF6E05E, 0xFFE89238), segmentWidthDp = 16),
                ),
                sections = listOf(
                    LegendSectionSpec(
                        metricTitle = LocalizedText.of("Rain (mm/hr)", "Deszcz (mm/godz.)"),
                        imperialTitle = LocalizedText.of("Rain (in/hr)", "Deszcz (cal/godz.)"),
                        rows = listOf(
                            LegendRowSpec(0xFFE89238, LocalizedText.of("Heavy (>15)", "Obfite (>15)")),
                            LegendRowSpec(0xFF6AD44E, LocalizedText.of("Light (0,2–1)", "Lekkie (0,2–1)")),
                        ),
                    ),
                ),
            ),
            WeatherMapLayer.TEMPERATURE to MapLegendSpec(
                collapsedLeftMetric = LocalizedText("−25°"),
                collapsedLeftImperial = LocalizedText("−13°"),
                collapsedRightMetric = LocalizedText("+30°"),
                collapsedRightImperial = LocalizedText("+86°"),
                miniStrips = listOf(
                    LegendMiniStripSpec(listOf(0xFF24299E, 0xFFE9DB4D, 0xFFB3263C), segmentWidthDp = 18),
                ),
                sections = listOf(
                    LegendSectionSpec(
                        metricTitle = LocalizedText.of("Temperature (°C)", "Temperatura (°C)"),
                        imperialTitle = LocalizedText.of("Temperature (°F)", "Temperatura (°F)"),
                        rows = listOf(
                            LegendRowSpec(0xFFB3263C, LocalizedText(">30°"), LocalizedText(">86°")),
                            LegendRowSpec(0xFF24299E, LocalizedText("0–5°"), LocalizedText("32–41°")),
                        ),
                    ),
                ),
            ),
        )
    }
}
