package emsoft.weather.core.ui.mapper

import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Wind
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.HumidityTileUi
import emsoft.weather.core.ui.model.PrecipKind
import emsoft.weather.core.ui.model.PrecipTileUi
import emsoft.weather.core.ui.model.PressureTileUi
import emsoft.weather.core.ui.model.TilesUi
import emsoft.weather.core.ui.model.UvTileUi
import emsoft.weather.core.ui.model.VisibilityTileUi
import emsoft.weather.core.ui.model.WindTileUi
import kotlin.math.roundToInt

/** Mapowanie kafelków warunków bieżących i dziennych. */
internal class TilesUiMapper(
    private val format: WeatherFormatter,
    private val sun: SunUiMapper,
    private val airQuality: AirQualityUiMapper,
) {

    fun currentTiles(forecast: Forecast, today: DailyForecast?): TilesUi {
        val current = forecast.current
        return TilesUi(
            precipitation = precipTile(today?.precipAmount, today?.snowAmount),
            wind = current?.wind?.let(::windTile),
            sun = sun.tile(current?.sun?.takeIf { it.sunrise != null || it.sunset != null } ?: today?.sun, current?.observedAt),
            uv = uvTile(current?.uvIndex, current?.uvDescription),
            airQuality = airQuality.tile(forecast.airQuality),
            visibility = current?.visibility?.let { VisibilityTileUi(format.distance(it)) },
            humidity = humidityTile(current?.humidity, current?.dewPoint),
            pressure = pressureTile(current?.pressure, current?.surfacePressure),
        )
    }

    fun dayTiles(forecast: Forecast, day: DailyForecast, dayHours: List<HourlyEntry>): TilesUi {
        val windiest = dayHours.filter { it.wind.speed != null }.maxByOrNull { it.wind.speed ?: 0.0 }
        val uvPeak = dayHours.filter { it.uvIndex != null }.maxByOrNull { it.uvIndex ?: 0 }
        val part = day.visiblePart
        val hourlyHumidity = dayHours.mapNotNull { it.humidity }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        return TilesUi(
            precipitation = precipTile(day.precipAmount, day.snowAmount),
            wind = windTile(windiest?.wind ?: day.wind),
            sun = sun.tile(day.sun, forecast.current?.observedAt?.takeIf { it.toLocalDate() == day.date }),
            uv = uvTile(uvPeak?.uvIndex ?: day.effectiveUvIndex, uvPeak?.uvDescription ?: part?.uvDescription),
            humidity = humidityTile(day.effectiveHumidity ?: hourlyHumidity, dewPoint = null),
        )
    }

    fun precipTile(rainMillimeters: Double?, snowCentimeters: Double?): PrecipTileUi? = when {
        snowCentimeters != null && snowCentimeters > 0.0 -> PrecipTileUi(format.snow(snowCentimeters), PrecipKind.SNOW)
        rainMillimeters != null -> PrecipTileUi(format.rain(rainMillimeters), PrecipKind.RAIN)
        snowCentimeters != null -> PrecipTileUi(format.snow(snowCentimeters), PrecipKind.SNOW)
        else -> null
    }

    /**
     * Grot pokazuje, dokąd wieje wiatr — przeciwnie do kierunku, z którego nadchodzi: wiatr
     * południowy (z 180°) wieje na północ, więc grot wskazuje 0°. `null`, gdy kierunek nieznany.
     */
    fun arrowRotation(wind: Wind): Float? = wind.directionDegrees?.let { ((it + HALF_TURN) % FULL_TURN).toFloat() }

    fun pressureFraction(hectopascals: Double): Float =
        ((hectopascals - WeatherUiMapper.PRESSURE_SCALE_MIN) /
            (WeatherUiMapper.PRESSURE_SCALE_MAX - WeatherUiMapper.PRESSURE_SCALE_MIN))
            .toFloat()
            .coerceIn(0f, 1f)

    private fun windTile(wind: Wind): WindTileUi? {
        val speed = wind.speed ?: return null
        return WindTileUi(
            speed = format.speed(speed),
            from = wind.directionCardinal?.takeIf { it.isNotBlank() },
            arrowRotation = arrowRotation(wind),
        )
    }

    private fun uvTile(index: Int?, description: String?): UvTileUi? {
        index ?: return null
        val level = WeatherUiMapper.uvLevel(index)
        return UvTileUi(
            index = index.toString(),
            description = description?.takeIf { it.isNotBlank() } ?: format.uvLevelName(level),
            level = level,
        )
    }

    private fun humidityTile(humidity: Int?, dewPoint: Double?): HumidityTileUi? {
        humidity ?: return null
        return HumidityTileUi(
            percent = format.percent(humidity),
            fraction = (humidity / PERCENT).coerceIn(0f, 1f),
            dewPoint = dewPoint?.let(format::temperature),
        )
    }

    private fun pressureTile(hectopascals: Double?, surfaceHectopascals: Double?): PressureTileUi? {
        hectopascals ?: return null
        return PressureTileUi(
            value = format.pressure(hectopascals),
            fraction = pressureFraction(hectopascals),
            surfaceValue = surfaceHectopascals?.let(format::pressure),
        )
    }

    private companion object {
        const val PERCENT = 100f
        const val HALF_TURN = 180
        const val FULL_TURN = 360
    }
}
