package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.domain.model.Accumulation
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.AlertText
import emsoft.weather.core.domain.model.CurrentConditions
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.DayPart
import emsoft.weather.core.domain.model.DetailSource
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.ForecastPart
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Granularity
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.Moon
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.domain.model.RadarTimeline
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.domain.model.SynopticCommentary
import emsoft.weather.core.domain.model.TemperatureRange24h
import emsoft.weather.core.domain.model.Twilight
import emsoft.weather.core.domain.model.WeatherAlert
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.Wind
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// ---------------------------------------------------------------------------
// Koperta wywołania JS oraz błędy
// ---------------------------------------------------------------------------

@Serializable
internal data class JsInvokeEnvelopeDto(
    val ok: Boolean,
    val value: JsonElement? = null,
    val error: JsErrorDto? = null,
)

@Serializable
internal data class JsErrorDto(
    val code: String? = null,
    val message: String? = null,
    val httpCode: Int? = null,
) {
    fun toWeatherError(): WeatherError = when (code?.trim()?.uppercase()) {
        "NO_CONNECTION" -> WeatherError.NoConnection
        "HTTP" -> WeatherError.Http(httpCode ?: 500)
        "API_KEY_REJECTED" -> WeatherError.ApiKeyRejected
        "CONFIGURATION_REQUIRED" -> WeatherError.ConfigurationRequired
        "LOCATION_NOT_SUPPORTED" -> WeatherError.LocationNotSupported
        "MALFORMED" -> WeatherError.Malformed(message)
        else -> WeatherError.Unknown(message ?: code)
    }
}

// ---------------------------------------------------------------------------
// Mostek HTTP hosta
// ---------------------------------------------------------------------------

@Serializable
internal data class HostHttpRequestDto(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val contentType: String? = null,
)

@Serializable
internal data class HostHttpResponseDto(
    val status: Int,
    val ok: Boolean,
    val headers: Map<String, String>,
    val body: String,
)

// ---------------------------------------------------------------------------
// Żądania z aplikacji do wtyczki JS
// ---------------------------------------------------------------------------

@Serializable
internal data class LocationDto(
    val id: String? = null,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val adminDistrict: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val timeZone: String? = null,
    val providerKey: String? = null,
) {
    fun toDomain(backendIdValue: String): Location {
        val geocode = Geocode(latitude = latitude, longitude = longitude)
        val locationId = LocationId(id?.trim()?.takeIf { it.isNotEmpty() } ?: geocode.asQuery())
        val keys = providerKey?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { mapOf(backendIdValue to it) }
            .orEmpty()
        return Location(
            id = locationId,
            name = name.trim().ifEmpty { geocode.asQuery() },
            geocode = geocode,
            address = address?.takeIf { it.isNotBlank() },
            adminDistrict = adminDistrict?.takeIf { it.isNotBlank() },
            country = country?.takeIf { it.isNotBlank() },
            countryCode = countryCode?.takeIf { it.isNotBlank() },
            timeZone = timeZone?.takeIf { it.isNotBlank() },
            providerKeys = keys,
        )
    }

    companion object {
        fun fromDomain(location: Location, backendIdValue: String): LocationDto = LocationDto(
            id = location.id.value,
            name = location.name,
            latitude = location.geocode.latitude,
            longitude = location.geocode.longitude,
            address = location.address,
            adminDistrict = location.adminDistrict,
            country = location.country,
            countryCode = location.countryCode,
            timeZone = location.timeZone,
            providerKey = location.providerKeys[backendIdValue],
        )
    }
}

@Serializable
internal data class RefreshForecastRequestDto(
    val location: LocationDto,
    val languageTag: String,
    val hourlyRange: String,
    val hourlyRangeHours: Int,
    val includeQuarters: Boolean,
    val scope: String,
    val mode: String,
    val config: Map<String, String>,
)

@Serializable
internal data class SearchLocationsRequestDto(
    val query: String,
    val languageTag: String,
    val config: Map<String, String>,
)

@Serializable
internal data class ReverseGeocodeRequestDto(
    val latitude: Double,
    val longitude: Double,
    val languageTag: String,
    val config: Map<String, String>,
)

@Serializable
internal data class LoadRadarTimelineRequestDto(
    val layer: String,
    val forceRefresh: Boolean,
    val config: Map<String, String>,
)

// ---------------------------------------------------------------------------
// Odpowiedzi z wtyczki JS i rekordy cache prognozy
// ---------------------------------------------------------------------------

@Serializable
internal data class CachedForecastEnvelopeDto(
    val fullScope: Boolean,
    val fetchedAtEpochMs: Long,
    val expiresAtEpochMs: Long? = null,
    val forecast: ForecastPayloadDto,
) {
    fun toDomain(): Forecast = forecast.toDomain(
        freshness = Freshness(
            fetchedAt = Instant.ofEpochMilli(fetchedAtEpochMs),
            expiresAt = expiresAtEpochMs?.let(Instant::ofEpochMilli),
        ),
    )
}

@Serializable
internal data class ForecastPayloadDto(
    val ttlSeconds: Long? = null,
    val fetchedParts: List<String>? = null,
    val current: CurrentConditionsDto? = null,
    val days: List<DailyForecastDto> = emptyList(),
    val hours: List<HourlyEntryDto> = emptyList(),
    val quarters: List<HourlyEntryDto> = emptyList(),
    val airQuality: AirQualityDto? = null,
    val twilights: List<TwilightDto> = emptyList(),
    val alerts: List<WeatherAlertDto> = emptyList(),
    val synopticCommentary: SynopticCommentaryDto? = null,
) {
    fun resolveFetchedParts(): Set<ForecastPart> {
        val explicit = fetchedParts?.mapNotNull { parseEnumOrNull<ForecastPart>(it) }?.toSet()
        if (!explicit.isNullOrEmpty()) return explicit
        return buildSet {
            if (current != null) add(ForecastPart.OBSERVATIONS)
            if (days.isNotEmpty()) add(ForecastPart.DAILY)
            if (hours.isNotEmpty()) add(ForecastPart.HOURLY)
            if (quarters.isNotEmpty()) add(ForecastPart.QUARTER_HOURLY)
            if (airQuality != null) add(ForecastPart.AIR_QUALITY)
            if (twilights.isNotEmpty()) add(ForecastPart.ASTRONOMY)
            if (alerts.isNotEmpty()) add(ForecastPart.ALERTS)
        }
    }

    fun toDomain(freshness: Freshness): Forecast = Forecast(
        current = current?.toDomain(),
        days = days.mapNotNull { it.toDomainOrNull() },
        hours = hours.mapNotNull { it.toDomainOrNull(Granularity.HOUR) }.sortedBy { it.time.toInstant() },
        quarters = quarters.mapNotNull { it.toDomainOrNull(Granularity.QUARTER) }.sortedBy { it.time.toInstant() },
        freshness = freshness,
        airQuality = airQuality?.toDomain(),
        twilights = twilights.mapNotNull { it.toDomainOrNull() },
        alerts = alerts.mapNotNull { it.toDomainOrNull() },
        synopticCommentary = synopticCommentary?.toDomainOrNull(),
    )
}

@Serializable
internal data class WindDto(
    val speed: Double? = null,
    val gust: Double? = null,
    val directionCardinal: String? = null,
    val directionDegrees: Int? = null,
    val phrase: String? = null,
) {
    fun toDomain(): Wind = Wind(
        speed = speed,
        gust = gust,
        directionCardinal = directionCardinal,
        directionDegrees = directionDegrees,
        phrase = phrase,
    )
}

@Serializable
internal data class SunTimesDto(
    val sunrise: String? = null,
    val sunset: String? = null,
) {
    fun toDomain(): SunTimes = SunTimes(
        sunrise = parseOffsetDateTimeOrNull(sunrise),
        sunset = parseOffsetDateTimeOrNull(sunset),
    )
}

@Serializable
internal data class MoonDto(
    val moonrise: String? = null,
    val moonset: String? = null,
    val phase: String? = null,
    val phaseCode: String? = null,
    val phaseDay: Int? = null,
) {
    fun toDomain(): Moon = Moon(
        moonrise = parseOffsetDateTimeOrNull(moonrise),
        moonset = parseOffsetDateTimeOrNull(moonset),
        phase = phase,
        phaseCode = phaseCode,
        phaseDay = phaseDay,
    )
}

@Serializable
internal data class AccumulationDto(
    val last1h: Double? = null,
    val last6h: Double? = null,
    val last24h: Double? = null,
) {
    fun toDomain(): Accumulation = Accumulation(
        last1h = last1h,
        last6h = last6h,
        last24h = last24h,
    )
}

@Serializable
internal data class TemperatureRange24hDto(
    val max: Double? = null,
    val min: Double? = null,
    val change: Double? = null,
    val maxSince7am: Double? = null,
) {
    fun toDomain(): TemperatureRange24h = TemperatureRange24h(
        max = max,
        min = min,
        change = change,
        maxSince7am = maxSince7am,
    )
}

@Serializable
internal data class CurrentConditionsDto(
    val observedAt: String? = null,
    val temperature: Double? = null,
    val feelsLike: Double? = null,
    val condition: String? = null,
    val conditionKind: String? = null,
    val dayOrNight: String? = null,
    val cloudCover: Int? = null,
    val cloudCoverPhrase: String? = null,
    val cloudCeiling: Double? = null,
    val humidity: Int? = null,
    val dewPoint: Double? = null,
    val pressure: Double? = null,
    val pressureAltimeter: Double? = null,
    val pressureTrend: String? = null,
    val pressureChange: Double? = null,
    val visibility: Double? = null,
    val uvIndex: Int? = null,
    val uvDescription: String? = null,
    val wind: WindDto = WindDto(),
    val precip: AccumulationDto = AccumulationDto(),
    val snow: AccumulationDto = AccumulationDto(),
    val temperature24h: TemperatureRange24hDto = TemperatureRange24hDto(),
    val heatIndex: Double? = null,
    val windChill: Double? = null,
    val qualifier: String? = null,
    val sun: SunTimesDto = SunTimesDto(),
    val surfacePressure: Double? = null,
    val groundTemperature: Double? = null,
    val groundTemperatureMin: Double? = null,
    val groundTemperatureMax: Double? = null,
) {
    fun toDomain(): CurrentConditions = CurrentConditions(
        observedAt = parseOffsetDateTimeOrNull(observedAt),
        temperature = temperature,
        feelsLike = feelsLike,
        condition = condition,
        conditionKind = parseEnumOrNull<WeatherCondition>(conditionKind),
        dayOrNight = parseEnumOrNull<DayOrNight>(dayOrNight),
        cloudCover = cloudCover,
        cloudCoverPhrase = cloudCoverPhrase,
        cloudCeiling = cloudCeiling,
        humidity = humidity,
        dewPoint = dewPoint,
        pressure = pressure,
        pressureAltimeter = pressureAltimeter,
        pressureTrend = pressureTrend,
        pressureChange = pressureChange,
        visibility = visibility,
        uvIndex = uvIndex,
        uvDescription = uvDescription,
        wind = wind.toDomain(),
        precip = precip.toDomain(),
        snow = snow.toDomain(),
        temperature24h = temperature24h.toDomain(),
        heatIndex = heatIndex,
        windChill = windChill,
        qualifier = qualifier,
        sun = sun.toDomain(),
        surfacePressure = surfacePressure,
        groundTemperature = groundTemperature,
        groundTemperatureMin = groundTemperatureMin,
        groundTemperatureMax = groundTemperatureMax,
    )
}

@Serializable
internal data class DayPartDto(
    val name: String? = null,
    val dayOrNight: String? = null,
    val temperature: Double? = null,
    val condition: String? = null,
    val conditionKind: String? = null,
    val narrative: String? = null,
    val precipChance: Int? = null,
    val precipType: String? = null,
    val precipAmount: Double? = null,
    val snowAmount: Double? = null,
    val snowRange: String? = null,
    val humidity: Int? = null,
    val uvIndex: Int? = null,
    val uvDescription: String? = null,
    val cloudCover: Int? = null,
    val thunderCategory: String? = null,
    val qualifier: String? = null,
    val wind: WindDto = WindDto(),
    val heatIndex: Double? = null,
    val windChill: Double? = null,
    val thunderIndex: Int? = null,
) {
    fun toDomain(): DayPart = DayPart(
        name = name,
        dayOrNight = parseEnumOrNull<DayOrNight>(dayOrNight),
        temperature = temperature,
        condition = condition,
        conditionKind = parseEnumOrNull<WeatherCondition>(conditionKind),
        narrative = narrative,
        precipChance = precipChance,
        precipType = precipType,
        precipAmount = precipAmount,
        snowAmount = snowAmount,
        snowRange = snowRange,
        humidity = humidity,
        uvIndex = uvIndex,
        uvDescription = uvDescription,
        cloudCover = cloudCover,
        thunderCategory = thunderCategory,
        qualifier = qualifier,
        wind = wind.toDomain(),
        heatIndex = heatIndex,
        windChill = windChill,
        thunderIndex = thunderIndex,
    )
}

@Serializable
internal data class DailyForecastDto(
    val date: String,
    val tempMax: Double? = null,
    val tempMin: Double? = null,
    val calendarDayTempMax: Double? = null,
    val calendarDayTempMin: Double? = null,
    val precipChance: Int? = null,
    val precipAmount: Double? = null,
    val snowAmount: Double? = null,
    val wind: WindDto = WindDto(),
    val narrative: String? = null,
    val sun: SunTimesDto = SunTimesDto(),
    val moon: MoonDto = MoonDto(),
    val day: DayPartDto? = null,
    val night: DayPartDto? = null,
    val conditionKind: String? = null,
    val conditionText: String? = null,
    val uvIndex: Int? = null,
    val humidity: Int? = null,
) {
    fun toDomainOrNull(): DailyForecast? {
        val parsedDate = parseLocalDateOrNull(date) ?: return null
        return DailyForecast(
            date = parsedDate,
            tempMax = tempMax,
            tempMin = tempMin,
            calendarDayTempMax = calendarDayTempMax,
            calendarDayTempMin = calendarDayTempMin,
            precipChance = precipChance,
            precipAmount = precipAmount,
            snowAmount = snowAmount,
            wind = wind.toDomain(),
            narrative = narrative,
            sun = sun.toDomain(),
            moon = moon.toDomain(),
            day = day?.toDomain(),
            night = night?.toDomain(),
            conditionKind = parseEnumOrNull<WeatherCondition>(conditionKind),
            conditionText = conditionText,
            uvIndex = uvIndex,
            humidity = humidity,
        )
    }
}

@Serializable
internal data class HourlyEntryDto(
    val time: String,
    val granularity: String? = null,
    val detailSource: String? = null,
    val dayOrNight: String? = null,
    val temperature: Double? = null,
    val feelsLike: Double? = null,
    val condition: String? = null,
    val conditionKind: String? = null,
    val precipChance: Int? = null,
    val precipType: String? = null,
    val precipAmount: Double? = null,
    val precipRate: Double? = null,
    val snowAmount: Double? = null,
    val snowRate: Double? = null,
    val humidity: Int? = null,
    val dewPoint: Double? = null,
    val cloudCover: Int? = null,
    val pressure: Double? = null,
    val uvIndex: Int? = null,
    val uvDescription: String? = null,
    val visibility: Double? = null,
    val wind: WindDto = WindDto(),
    val surfacePressure: Double? = null,
    val groundTemperature: Double? = null,
    val groundTemperatureMin: Double? = null,
    val groundTemperatureMax: Double? = null,
) {
    fun toDomainOrNull(defaultGranularity: Granularity): HourlyEntry? {
        val parsedTime = parseOffsetDateTimeOrNull(time) ?: return null
        return HourlyEntry(
            time = parsedTime,
            granularity = parseEnumOrNull<Granularity>(granularity) ?: defaultGranularity,
            detailSource = parseEnumOrNull<DetailSource>(detailSource),
            dayOrNight = parseEnumOrNull<DayOrNight>(dayOrNight),
            temperature = temperature,
            feelsLike = feelsLike,
            condition = condition,
            conditionKind = parseEnumOrNull<WeatherCondition>(conditionKind),
            precipChance = precipChance,
            precipType = precipType,
            precipAmount = precipAmount,
            precipRate = precipRate,
            snowAmount = snowAmount,
            snowRate = snowRate,
            humidity = humidity,
            dewPoint = dewPoint,
            cloudCover = cloudCover,
            pressure = pressure,
            uvIndex = uvIndex,
            uvDescription = uvDescription,
            visibility = visibility,
            wind = wind.toDomain(),
            surfacePressure = surfacePressure,
            groundTemperature = groundTemperature,
            groundTemperatureMin = groundTemperatureMin,
            groundTemperatureMax = groundTemperatureMax,
        )
    }
}

@Serializable
internal data class AirQualityDto(
    val index: Int? = null,
    val category: String? = null,
    val categoryIndex: Int? = null,
    val primaryPollutant: String? = null,
    val generalMessage: String? = null,
    val sensitiveMessage: String? = null,
    val scale: String? = null,
    val maxCategoryIndex: Int? = null,
) {
    fun toDomain(): AirQuality {
        val resolvedScale = parseEnumOrNull<AirQualityScale>(scale) ?: AirQualityScale.EAQI
        return AirQuality(
            index = index,
            category = category,
            categoryIndex = categoryIndex,
            primaryPollutant = primaryPollutant,
            generalMessage = generalMessage,
            sensitiveMessage = sensitiveMessage,
            scale = resolvedScale,
            maxCategoryIndex = maxCategoryIndex ?: resolvedScale.levels,
        )
    }
}

@Serializable
internal data class TwilightDto(
    val date: String,
    val dawn: String? = null,
    val dusk: String? = null,
    val solarNoon: String? = null,
) {
    fun toDomainOrNull(): Twilight? {
        val parsedDate = parseLocalDateOrNull(date) ?: return null
        return Twilight(
            date = parsedDate,
            dawn = parseOffsetDateTimeOrNull(dawn),
            dusk = parseOffsetDateTimeOrNull(dusk),
            solarNoon = parseOffsetDateTimeOrNull(solarNoon),
        )
    }
}

@Serializable
internal data class AlertTextDto(
    val languageTag: String,
    val description: String? = null,
    val instruction: String? = null,
    val overview: String? = null,
) {
    fun toDomain(): AlertText = AlertText(
        languageTag = languageTag,
        description = description,
        instruction = instruction,
        overview = overview,
    )
}

@Serializable
internal data class WeatherAlertDto(
    val id: String,
    val title: String,
    val severity: String? = null,
    val start: String? = null,
    val end: String? = null,
    val issuer: String? = null,
    val source: String? = null,
    val area: String? = null,
    val texts: List<AlertTextDto> = emptyList(),
    val disclaimer: String? = null,
) {
    fun toDomainOrNull(): WeatherAlert? {
        if (id.isBlank() || title.isBlank()) return null
        return WeatherAlert(
            id = id,
            title = title,
            severity = parseEnumOrNull<AlertSeverity>(severity) ?: AlertSeverity.UNKNOWN,
            start = parseOffsetDateTimeOrNull(start),
            end = parseOffsetDateTimeOrNull(end),
            issuer = issuer,
            source = source,
            area = area,
            texts = texts.map { it.toDomain() },
            disclaimer = disclaimer,
        )
    }
}

@Serializable
internal data class SynopticCommentaryDto(
    val id: String? = null,
    val title: String,
    val body: String,
    val author: String? = null,
    val publishedAt: String? = null,
    val source: String? = null,
    val sourceUrl: String? = null,
) {
    fun toDomainOrNull(): SynopticCommentary? {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isEmpty() || cleanBody.isEmpty()) return null
        val safeUrl = sourceUrl?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        return SynopticCommentary(
            id = id?.trim().orEmpty().ifEmpty { cleanTitle },
            title = cleanTitle,
            body = cleanBody,
            author = author?.trim()?.takeIf { it.isNotEmpty() },
            publishedAt = parseOffsetDateTimeOrNull(publishedAt),
            source = source?.trim()?.takeIf { it.isNotEmpty() },
            sourceUrl = safeUrl,
        )
    }
}

@Serializable
internal data class SearchLocationsResponseDto(
    val locations: List<LocationDto> = emptyList(),
)

@Serializable
internal data class ReverseGeocodeResponseDto(
    val location: LocationDto? = null,
)

@Serializable
internal data class RadarFrameDto(
    val timestampEpochSec: Long? = null,
    val timestampIso: String? = null,
    val tileUrlTemplate: String,
    val isForecast: Boolean = false,
    val maxZoom: Int = 10,
) {
    fun toDomainOrNull(): RadarFrame? {
        val instant = timestampEpochSec?.let(Instant::ofEpochSecond)
            ?: timestampIso?.let { parseInstantOrNull(it) }
            ?: return null
        if (tileUrlTemplate.isBlank()) return null
        return RadarFrame(
            timestamp = instant,
            tileUrlTemplate = tileUrlTemplate,
            isForecast = isForecast,
            maxZoom = maxZoom.coerceIn(1, 22),
        )
    }
}

@Serializable
internal data class RadarTimelineResponseDto(
    val frames: List<RadarFrameDto> = emptyList(),
    val initialFrameIndex: Int? = null,
) {
    fun toDomainOrNull(fetchedAt: Instant): RadarTimeline? {
        val mapped = frames.mapNotNull { it.toDomainOrNull() }.sortedBy { it.timestamp }
        if (mapped.isEmpty()) return null
        val index = initialFrameIndex?.takeIf { it in mapped.indices }
            ?: mapped.indexOfLast { !it.timestamp.isAfter(fetchedAt) }.takeIf { it >= 0 }
            ?: 0
        return RadarTimeline(
            frames = mapped,
            initialFrameIndex = index,
            fetchedAt = fetchedAt,
        )
    }
}

@Serializable
internal data class ConnectionTestResponseDto(
    val ok: Boolean = true,
    val error: JsErrorDto? = null,
)

private inline fun <reified T : Enum<T>> parseEnumOrNull(raw: String?): T? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return enumValues<T>().firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
}

private fun parseLocalDateOrNull(raw: String?): LocalDate? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
}

private fun parseOffsetDateTimeOrNull(raw: String?): OffsetDateTime? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(trimmed) }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atOffset(ZoneOffset.UTC) }.getOrNull()
}

private fun parseInstantOrNull(raw: String?): Instant? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return runCatching { Instant.parse(trimmed) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
}
