package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.backend.openmeteo.remote.dto.AirQualityResponseDto
import emsoft.weather.backend.openmeteo.remote.dto.CurrentDto
import emsoft.weather.backend.openmeteo.remote.dto.DailyDto
import emsoft.weather.backend.openmeteo.remote.dto.ForecastResponseDto
import emsoft.weather.backend.openmeteo.remote.dto.HourlyDto
import emsoft.weather.backend.openmeteo.remote.dto.Minutely15Dto
import emsoft.weather.core.domain.model.Accumulation
import emsoft.weather.core.domain.model.CurrentConditions
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.DetailSource
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Granularity
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Moon
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.domain.model.TemperatureRange24h
import emsoft.weather.core.domain.model.Twilight
import emsoft.weather.core.domain.model.Wind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Normalizuje odpowiedź Open-Meteo (`current`, `minutely_15`, `hourly`, `daily`) oraz opcjonalną
 * jakość powietrza (`air-quality`) do wspólnego modelu domeny [Forecast].
 */
internal class OpenMeteoForecastMapper(
    private val airQualityMapper: OpenMeteoAirQualityMapper = OpenMeteoAirQualityMapper(),
) {
    fun map(
        forecastDto: ForecastResponseDto,
        airQualityDto: AirQualityResponseDto?,
        latitude: Double,
        longitude: Double,
        languageTag: String,
        freshness: Freshness,
    ): Forecast {
        val offset = ZoneOffset.ofTotalSeconds(forecastDto.utcOffsetSeconds)
        val polish = WmoConditionMapper.isPolish(languageTag)

        val lat = forecastDto.latitude ?: latitude
        val lon = forecastDto.longitude ?: longitude

        val hours = mapHours(forecastDto.hourly, offset, polish)
        val hoursByPrefix = hours.associateBy { it.time.toLocalDateTime().toString().take(13) }
        val quarters = mapQuarters(forecastDto.minutely15, hoursByPrefix, offset, polish)
        val days = mapDays(forecastDto.daily, offset, polish)
        val current = mapCurrent(forecastDto.current, forecastDto.daily, hours, offset, polish)
        val twilights: List<Twilight> = days.map { day ->
            SolarTwilightCalculator.compute(lat, lon, day.date, offset)
        }
        val airQuality = airQualityDto?.let { airQualityMapper.map(it, languageTag) }

        return Forecast(
            current = current,
            days = days,
            hours = hours,
            quarters = quarters,
            freshness = freshness,
            airQuality = airQuality,
            twilights = twilights,
            alerts = emptyList(),
        )
    }

    private fun mapCurrent(
        cur: CurrentDto?,
        daily: DailyDto?,
        hours: List<HourlyEntry>,
        offset: ZoneOffset,
        polish: Boolean,
    ): CurrentConditions? {
        if (cur == null) return null
        val isDay = cur.isDay != 0
        val mapped = WmoConditionMapper.map(cur.weatherCode, isDay, polish)
        val windDir = cur.windDirection10m?.roundToInt()
        val observedAt = parseLocalDateTime(cur.time, offset)
        val matchingHour = observedAt?.let { obs ->
            val prefix = obs.toLocalDateTime().toString().take(13)
            hours.firstOrNull { it.time.toLocalDateTime().toString().take(13) == prefix }
        } ?: hours.firstOrNull()

        return CurrentConditions(
            observedAt = observedAt,
            temperature = cur.temperature2m,
            feelsLike = cur.apparentTemperature,
            condition = mapped.text,
            conditionKind = mapped.kind,
            dayOrNight = if (isDay) DayOrNight.DAY else DayOrNight.NIGHT,
            cloudCover = cur.cloudCover?.roundToInt(),
            cloudCoverPhrase = null,
            cloudCeiling = null,
            humidity = cur.relativeHumidity2m?.roundToInt(),
            dewPoint = matchingHour?.dewPoint,
            pressure = cur.pressureMsl,
            pressureAltimeter = null,
            pressureTrend = null,
            pressureChange = null,
            visibility = matchingHour?.visibility,
            uvIndex = matchingHour?.uvIndex,
            uvDescription = null,
            wind = Wind(
                speed = cur.windSpeed10m,
                gust = cur.windGusts10m?.takeIf { it >= GUST_THRESHOLD_KMH },
                directionCardinal = WmoConditionMapper.windDirectionCardinal(windDir, polish),
                directionDegrees = windDir,
            ),
            precip = Accumulation(last1h = cur.precipitation, last6h = null, last24h = null),
            snow = Accumulation(last1h = cur.snowfall, last6h = null, last24h = null),
            temperature24h = TemperatureRange24h(max = null, min = null, change = null, maxSince7am = null),
            heatIndex = null,
            windChill = null,
            qualifier = null,
            sun = SunTimes(
                sunrise = parseLocalDateTime(daily?.sunrise?.getOrNull(0), offset),
                sunset = parseLocalDateTime(daily?.sunset?.getOrNull(0), offset),
            ),
        )
    }

    private fun mapDays(daily: DailyDto?, offset: ZoneOffset, polish: Boolean): List<DailyForecast> {
        if (daily == null || daily.time.isEmpty()) return emptyList()
        return daily.time.mapIndexedNotNull { idx, rawDate ->
            val date = runCatching { LocalDate.parse(rawDate.take(10)) }.getOrNull() ?: return@mapIndexedNotNull null
            val mapped = WmoConditionMapper.map(daily.weatherCode.getOrNull(idx), isDay = true, polish = polish)
            val windDir = daily.windDirection10mDominant.getOrNull(idx)?.roundToInt()
            val tempMax = daily.temperature2mMax.getOrNull(idx)
            val tempMin = daily.temperature2mMin.getOrNull(idx)
            DailyForecast(
                date = date,
                tempMax = tempMax,
                tempMin = tempMin,
                calendarDayTempMax = tempMax,
                calendarDayTempMin = tempMin,
                precipChance = daily.precipitationProbabilityMax.getOrNull(idx),
                precipAmount = daily.precipitationSum.getOrNull(idx),
                snowAmount = daily.snowfallSum.getOrNull(idx),
                wind = Wind(
                    speed = daily.windSpeed10mMax.getOrNull(idx),
                    gust = null,
                    directionCardinal = WmoConditionMapper.windDirectionCardinal(windDir, polish),
                    directionDegrees = windDir,
                ),
                narrative = null,
                sun = SunTimes(
                    sunrise = parseLocalDateTime(daily.sunrise.getOrNull(idx), offset),
                    sunset = parseLocalDateTime(daily.sunset.getOrNull(idx), offset),
                ),
                moon = Moon(moonrise = null, moonset = null, phase = null, phaseCode = null, phaseDay = null),
                day = null,
                night = null,
                conditionKind = mapped.kind,
                conditionText = mapped.text,
                uvIndex = daily.uvIndexMax.getOrNull(idx)?.roundToInt(),
                humidity = null,
            )
        }
    }

    private fun mapHours(hourly: HourlyDto?, offset: ZoneOffset, polish: Boolean): List<HourlyEntry> {
        if (hourly == null || hourly.time.isEmpty()) return emptyList()
        return hourly.time.mapIndexedNotNull { idx, rawTime ->
            val time = parseLocalDateTime(rawTime, offset) ?: return@mapIndexedNotNull null
            val isDay = hourly.isDay.getOrNull(idx) != 0
            val mapped = WmoConditionMapper.map(hourly.weatherCode.getOrNull(idx), isDay, polish)
            val windDir = hourly.windDirection10m.getOrNull(idx)?.roundToInt()
            val visMeters = hourly.visibility.getOrNull(idx)
            val precip = hourly.precipitation.getOrNull(idx)
            val snow = hourly.snowfall.getOrNull(idx)

            HourlyEntry(
                time = time,
                granularity = Granularity.HOUR,
                detailSource = DetailSource.SELF,
                dayOrNight = if (isDay) DayOrNight.DAY else DayOrNight.NIGHT,
                temperature = hourly.temperature2m.getOrNull(idx),
                feelsLike = hourly.apparentTemperature.getOrNull(idx),
                condition = mapped.text,
                conditionKind = mapped.kind,
                precipChance = hourly.precipitationProbability.getOrNull(idx),
                precipType = resolvePrecipType(precip, snow),
                precipAmount = precip,
                precipRate = null,
                snowAmount = snow,
                snowRate = null,
                humidity = hourly.relativeHumidity2m.getOrNull(idx)?.roundToInt(),
                dewPoint = hourly.dewPoint2m.getOrNull(idx),
                cloudCover = hourly.cloudCover.getOrNull(idx)?.roundToInt(),
                pressure = hourly.pressureMsl.getOrNull(idx),
                uvIndex = hourly.uvIndex.getOrNull(idx)?.roundToInt(),
                uvDescription = null,
                visibility = visMeters?.let { round1(it / 1000.0) },
                wind = Wind(
                    speed = hourly.windSpeed10m.getOrNull(idx),
                    gust = hourly.windGusts10m.getOrNull(idx)?.takeIf { it >= GUST_THRESHOLD_KMH },
                    directionCardinal = WmoConditionMapper.windDirectionCardinal(windDir, polish),
                    directionDegrees = windDir,
                ),
            )
        }
    }

    private fun mapQuarters(
        minutely15: Minutely15Dto?,
        hoursByPrefix: Map<String, HourlyEntry>,
        offset: ZoneOffset,
        polish: Boolean,
    ): List<HourlyEntry> {
        if (minutely15 == null || minutely15.time.isEmpty()) return emptyList()
        return minutely15.time.mapIndexedNotNull { idx, rawTime ->
            val temp = minutely15.temperature2m.getOrNull(idx) ?: return@mapIndexedNotNull null
            val time = parseLocalDateTime(rawTime, offset) ?: return@mapIndexedNotNull null
            val isDay = minutely15.isDay.getOrNull(idx) != 0
            val mapped = WmoConditionMapper.map(minutely15.weatherCode.getOrNull(idx), isDay, polish)
            val windDir = minutely15.windDirection10m.getOrNull(idx)?.roundToInt()
            val visMeters = minutely15.visibility.getOrNull(idx)
            val precip = minutely15.precipitation.getOrNull(idx)
            val snow = minutely15.snowfall.getOrNull(idx)
            val enclosingHour = hoursByPrefix[time.toLocalDateTime().toString().take(13)]

            HourlyEntry(
                time = time,
                granularity = Granularity.QUARTER,
                detailSource = if (enclosingHour != null) DetailSource.HOUR else DetailSource.SELF,
                dayOrNight = if (isDay) DayOrNight.DAY else DayOrNight.NIGHT,
                temperature = temp,
                feelsLike = minutely15.apparentTemperature.getOrNull(idx),
                condition = mapped.text,
                conditionKind = mapped.kind,
                precipChance = enclosingHour?.precipChance,
                precipType = resolvePrecipType(precip, snow),
                precipAmount = enclosingHour?.precipAmount ?: precip,
                precipRate = precip?.let { round1(it * 4.0) },
                snowAmount = enclosingHour?.snowAmount ?: snow,
                snowRate = snow?.let { round1(it * 4.0) },
                humidity = minutely15.relativeHumidity2m.getOrNull(idx)?.roundToInt() ?: enclosingHour?.humidity,
                dewPoint = minutely15.dewPoint2m.getOrNull(idx) ?: enclosingHour?.dewPoint,
                cloudCover = enclosingHour?.cloudCover,
                pressure = enclosingHour?.pressure,
                uvIndex = enclosingHour?.uvIndex,
                uvDescription = null,
                visibility = visMeters?.let { round1(it / 1000.0) } ?: enclosingHour?.visibility,
                wind = Wind(
                    speed = minutely15.windSpeed10m.getOrNull(idx),
                    gust = minutely15.windGusts10m.getOrNull(idx)?.takeIf { it >= GUST_THRESHOLD_KMH },
                    directionCardinal = WmoConditionMapper.windDirectionCardinal(windDir, polish),
                    directionDegrees = windDir,
                ),
            )
        }
    }

    private fun resolvePrecipType(precip: Double?, snow: Double?): String? = when {
        (snow ?: 0.0) > 0.0 -> "snow"
        (precip ?: 0.0) > 0.0 -> "rain"
        else -> null
    }

    private fun parseLocalDateTime(raw: String?, offset: ZoneOffset): OffsetDateTime? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(trimmed) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(trimmed).atOffset(offset) }.getOrNull()
    }

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    private companion object {
        const val GUST_THRESHOLD_KMH = 25.0
    }
}
