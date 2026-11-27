package emsoft.weather.core.ui.mapper

import emsoft.weather.core.domain.astronomy.SolarPosition
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.core.ui.model.SunTileUi
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Mapowanie kafelka i ekranu szczegółów wschodu oraz zachodu słońca. */
internal class SunUiMapper(private val format: WeatherFormatter) {

    fun tile(sun: SunTimes?, at: OffsetDateTime?): SunTileUi? {
        val sunrise = sun?.sunrise
        val sunset = sun?.sunset
        if (sunrise == null && sunset == null) return null
        val progress = if (at != null && sunrise != null && sunset != null && !at.isBefore(sunrise) && at.isBefore(sunset)) {
            val span = Duration.between(sunrise, sunset).seconds
            if (span > 0L) (Duration.between(sunrise, at).seconds.toFloat() / span.toFloat()).coerceIn(0f, 1f) else null
        } else {
            null
        }
        return SunTileUi(sunrise = sunrise?.let(format::time), sunset = sunset?.let(format::time), progress = progress)
    }

    fun details(forecast: Forecast, date: LocalDate?, today: LocalDate?, geocode: Geocode?): SunDetailsUi? {
        val day = date ?: today ?: return null
        val isToday = day == today
        val observedSun = forecast.current?.sun?.takeIf { isToday && (it.sunrise != null || it.sunset != null) }
        val sun = observedSun ?: forecast.days.firstOrNull { it.date == day }?.sun
        val twilight = forecast.twilights.firstOrNull { it.date == day }
        val tile = tile(sun, forecast.current?.observedAt?.takeIf { isToday })
        if (tile == null && twilight?.dawn == null && twilight?.dusk == null && twilight?.solarNoon == null) return null
        val sunrise = sun?.sunrise
        val sunset = sun?.sunset
        val daylight = if (sunrise != null && sunset != null && sunset.isAfter(sunrise)) Duration.between(sunrise, sunset) else null
        val nextSunrise = forecast.days.firstOrNull { it.date == day.plusDays(1) }?.sun?.sunrise
        val night = when {
            daylight == null || sunset == null -> null
            nextSunrise != null && nextSunrise.isAfter(sunset) -> Duration.between(sunset, nextSunrise)
            else -> Duration.ofDays(1).minus(daylight)
        }
        val noon = twilight?.solarNoon ?: daylight?.let { sunrise?.plus(it.dividedBy(2)) }
        val noonElevation = if (noon != null && geocode != null) {
            val degrees = SolarPosition.elevation(noon.toInstant(), geocode.latitude, geocode.longitude).roundToInt()
            // Gdy dzień ma wschód i zachód, słońce w południe stoi nad horyzontem (nie ujemnie).
            format.angle(if (daylight != null) max(degrees, 0) else degrees)
        } else {
            null
        }
        val at = forecast.current?.observedAt?.takeIf { isToday }
        val marker = if (at != null && sunrise != null && sunset != null && daylight != null) {
            sunMarker(at, sunrise, sunset, geocode)
        } else {
            null
        }
        return SunDetailsUi(
            dawn = twilight?.dawn?.let(format::time),
            sunrise = tile?.sunrise,
            sunset = tile?.sunset,
            dusk = twilight?.dusk?.let(format::time),
            position = marker?.position,
            elevation = marker?.elevation,
            belowHorizon = marker?.belowHorizon == true,
            solarNoon = noon?.let(format::time),
            solarNoonElevation = noonElevation,
            dayLength = daylight?.let(format::duration),
            nightLength = night?.let(format::duration),
        )
    }

    /** Znacznik słońca w chwili [at]: miejsce na fali, strona horyzontu i kąt (z [geocode]). */
    private fun sunMarker(at: OffsetDateTime, sunrise: OffsetDateTime, sunset: OffsetDateTime, geocode: Geocode?): SunMarker {
        val below = at.isBefore(sunrise) || !at.isBefore(sunset)
        val elevation = geocode?.let {
            val degrees = SolarPosition.elevation(at.toInstant(), it.latitude, it.longitude).roundToInt()
            // Strona horyzontu zgodna ze znacznikiem, mimo ułamka stopnia różnicy z godzinami serwisu.
            format.angle(if (below) min(degrees, 0) else max(degrees, 0))
        }
        return SunMarker(sunPosition(at, sunrise, sunset), below, elevation)
    }

    private data class SunMarker(val position: Float, val belowHorizon: Boolean, val elevation: String?)

    /**
     * Miejsce słońca na schematycznej fali doby (0–1): od północy do wschodu lewe zbocze (0–¼),
     * od wschodu do zachodu łuk nad horyzontem (¼–¾), od zachodu do północy prawe zbocze (¾–1).
     */
    private fun sunPosition(at: OffsetDateTime, sunrise: OffsetDateTime, sunset: OffsetDateTime): Float {
        fun fraction(from: OffsetDateTime, to: OffsetDateTime): Float {
            val span = Duration.between(from, to).seconds
            return if (span <= 0) 0f else (Duration.between(from, at).seconds.toFloat() / span).coerceIn(0f, 1f)
        }
        val midnight = at.truncatedTo(ChronoUnit.DAYS)
        return when {
            at.isBefore(sunrise) -> WeatherUiMapper.SUNRISE_POSITION * fraction(midnight, sunrise)
            at.isBefore(sunset) -> WeatherUiMapper.SUNRISE_POSITION +
                (WeatherUiMapper.SUNSET_POSITION - WeatherUiMapper.SUNRISE_POSITION) * fraction(sunrise, sunset)
            else -> WeatherUiMapper.SUNSET_POSITION +
                (1f - WeatherUiMapper.SUNSET_POSITION) * fraction(sunset, midnight.plusDays(1))
        }
    }
}
