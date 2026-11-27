package emsoft.weather.core.ui.mapper

import emsoft.weather.core.domain.model.CurrentConditions
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.Wind
import emsoft.weather.core.ui.format.Measure
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricExtraKind
import emsoft.weather.core.ui.model.MetricExtraUi
import emsoft.weather.core.ui.model.MetricHourUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.MetricSummaryUi
import java.time.LocalDate
import kotlin.math.roundToInt

/** Mapowanie ekranu godzinowych szczegółów wybranej miary pogodowej. */
internal class MetricUiMapper(
    private val format: WeatherFormatter,
    private val tiles: TilesUiMapper,
) {

    fun details(
        forecast: Forecast,
        kind: MetricKind,
        date: LocalDate?,
        today: LocalDate?,
        todayForecast: DailyForecast?,
    ): MetricDetailsUi? {
        val isToday = date == null || date == today
        val day = if (isToday) todayForecast else forecast.days.firstOrNull { it.date == date }
        val hours = if (isToday) {
            forecast.hours.take(WeatherUiMapper.HOURS_AHEAD)
        } else {
            forecast.hours.filter { it.time.toLocalDate() == date }
        }
        val spec = spec(kind)
        val current = forecast.current.takeIf { isToday }
        val now = current?.let { observation ->
            spec.now(observation)?.let { value ->
                Reading(
                    id = WeatherUiMapper.NOW_ID,
                    time = format.nowLabel,
                    value = value,
                    conditionKind = observation.conditionKind,
                    condition = observation.condition,
                    wind = observation.wind,
                    uvDescription = observation.uvDescription,
                    precipChance = forecast.nextHour?.precipChance,
                    dewPoint = observation.dewPoint,
                    surfacePressure = observation.surfacePressure,
                )
            }
        }
        val forecastReadings = hours.mapNotNull { hour ->
            spec.hour(hour)?.let { value ->
                Reading(
                    id = hour.time.toString(),
                    time = format.hour(hour.time),
                    value = value,
                    conditionKind = hour.conditionKind,
                    condition = hour.condition,
                    wind = hour.wind,
                    uvDescription = hour.uvDescription,
                    precipChance = hour.precipChance,
                    dewPoint = hour.dewPoint,
                    surfacePressure = hour.surfacePressure,
                )
            }
        }
        if (forecastReadings.isEmpty()) return null
        val readings = listOfNotNull(now) + forecastReadings
        val dateLabel = if (isToday) null else format.dayAndDate(date)
        return MetricDetailsUi(
            kind = kind,
            summary = summary(kind, readings, forecastReadings, day, current, dateLabel),
            hours = columns(kind, spec, readings).distinctBy { it.id },
        )
    }

    /** Wartość ogólna karty: suma, maksimum, średnia albo warunki bieżące — zależnie od miary. */
    private fun summary(
        kind: MetricKind,
        readings: List<Reading>,
        forecastReadings: List<Reading>,
        day: DailyForecast?,
        current: CurrentConditions?,
        dateLabel: String?,
    ): MetricSummaryUi {
        val today = dateLabel == null
        val values = readings.map { it.value }
        return when (kind) {
            MetricKind.PRECIPITATION -> MetricSummaryUi(
                caption = if (today) MetricCaption.TODAY_TOTAL else MetricCaption.DAY_TOTAL,
                date = dateLabel,
                // Jak kafelek: suma doby z prognozy dziennej; bez niej — suma godzin prognozy.
                value = tiles.precipTile(day?.precipAmount, day?.snowAmount)?.amount
                    ?: format.rain(forecastReadings.sumOf { it.value }),
                extras = listOfNotNull(current?.let(::lastDayPrecip)),
            )
            MetricKind.WIND -> {
                val gusts = readings.mapNotNull { it.wind?.gust }
                MetricSummaryUi(
                    caption = if (today) MetricCaption.TODAY_HIGHEST else MetricCaption.DAY_HIGHEST,
                    date = dateLabel,
                    value = format.speed(values.max()),
                    extras = listOfNotNull(
                        gusts.maxOrNull()?.let { MetricExtraUi(MetricExtraKind.GUSTS_UP_TO, format.speed(it).text) },
                    ),
                )
            }
            MetricKind.UV -> {
                val peak = readings.maxBy { it.value }
                val index = peak.value.roundToInt()
                MetricSummaryUi(
                    caption = if (today) MetricCaption.TODAY_HIGHEST else MetricCaption.DAY_HIGHEST,
                    date = dateLabel,
                    value = Measure(index.toString(), ""),
                    description = peak.uvDescription?.takeIf { it.isNotBlank() } ?: format.uvLevelName(WeatherUiMapper.uvLevel(index)),
                )
            }
            MetricKind.HUMIDITY -> MetricSummaryUi(
                caption = if (today) MetricCaption.TODAY_AVERAGE else MetricCaption.DAY_AVERAGE,
                date = dateLabel,
                value = Measure(format.percent(values.average().roundToInt()), ""),
                extras = listOfNotNull(
                    current?.dewPoint?.let { MetricExtraUi(MetricExtraKind.DEW_POINT_NOW, format.temperature(it)) },
                ),
            )
            MetricKind.PRESSURE -> {
                val observed = current?.pressure
                val value = observed ?: forecastReadings.map { it.value }.average()
                val surface = current?.surfacePressure
                    ?: forecastReadings.mapNotNull { it.surfacePressure }.takeIf { it.isNotEmpty() }?.average()
                MetricSummaryUi(
                    caption = when {
                        observed != null -> MetricCaption.CURRENT
                        today -> MetricCaption.TODAY_AVERAGE
                        else -> MetricCaption.DAY_AVERAGE
                    },
                    date = dateLabel,
                    value = format.pressure(value),
                    fraction = tiles.pressureFraction(value),
                    extras = listOfNotNull(
                        surface?.let { MetricExtraUi(MetricExtraKind.SURFACE_PRESSURE_NOW, format.pressure(it).text) },
                    ),
                )
            }
            MetricKind.VISIBILITY -> {
                val observed = current?.visibility
                val value = observed ?: forecastReadings.minOf { it.value }
                MetricSummaryUi(
                    caption = if (observed != null) MetricCaption.CURRENT else MetricCaption.DAY_LOWEST,
                    // Najniższa wartość zawsze z datą — dziś też, gdy nie ma obserwacji.
                    date = if (observed != null) null else dateLabel ?: day?.date?.let(format::dayAndDate),
                    value = format.distance(value),
                    fraction = (value / WeatherUiMapper.VISIBILITY_SCALE_MAX).toFloat().coerceIn(0f, 1f),
                )
            }
        }
    }

    /** Opad zmierzony w ostatniej dobie (śnieg, gdy był); `null`, gdy obserwacja go nie podaje. */
    private fun lastDayPrecip(current: CurrentConditions): MetricExtraUi? {
        val snow = current.snow.last24h
        val rain = current.precip.last24h
        val amount = when {
            snow != null && snow > 0.0 -> format.snow(snow)
            rain != null -> format.rain(rain)
            else -> return null
        }
        return MetricExtraUi(MetricExtraKind.PRECIP_LAST_24H, amount.text)
    }

    /** Kolumny wykresu w kolejności czasu; znacznik względem pozostałych kolumn (wilgotność — sama wartość). */
    private fun columns(kind: MetricKind, spec: MetricSpec, readings: List<Reading>): List<MetricHourUi> {
        val max = readings.maxOf { it.value }
        val min = readings.minOf { it.value }
        // Strzałka kierunku tylko w kolumnie najsilniejszego wiatru, jak na makiecie.
        val windiest = if (kind == MetricKind.WIND) readings.indexOfFirst { it.value == max } else -1
        return readings.mapIndexed { index, reading ->
            MetricHourUi(
                id = reading.id,
                time = reading.time,
                value = spec.text(reading.value),
                label = when (kind) {
                    MetricKind.WIND -> reading.wind?.directionCardinal?.takeIf { it.isNotBlank() }
                    MetricKind.PRECIPITATION -> reading.precipChance?.let(format::percent)
                    else -> null
                },
                level = when {
                    kind == MetricKind.HUMIDITY -> (reading.value / PERCENT).toFloat().coerceIn(0f, 1f)
                    max > min -> ((reading.value - min) / (max - min)).toFloat()
                    max > 0.0 -> FLAT_LEVEL
                    else -> 0f
                },
                glyph = if (kind == MetricKind.PRECIPITATION || kind == MetricKind.UV) WeatherIcons.glyph(reading.conditionKind) else null,
                condition = reading.condition,
                arrowRotation = if (index == windiest) reading.wind?.let(tiles::arrowRotation) else null,
                uvLevel = if (kind == MetricKind.UV) WeatherUiMapper.uvLevel(reading.value.roundToInt()) else null,
                secondary = when (kind) {
                    MetricKind.WIND -> reading.wind?.gust?.let { format.speed(it).value }
                    MetricKind.HUMIDITY -> reading.dewPoint?.let(format::temperature)
                    MetricKind.PRESSURE -> reading.surfacePressure?.let { format.pressure(it).value }
                    else -> null
                },
            )
        }
    }

    /** Odczyt miary w kolumnie: z obserwacji (`Teraz`) albo z godziny prognozy. */
    private data class Reading(
        val id: String,
        val time: String,
        val value: Double,
        val conditionKind: WeatherCondition?,
        val condition: String?,
        val wind: Wind?,
        val uvDescription: String?,
        val precipChance: Int?,
        val dewPoint: Double?,
        val surfacePressure: Double?,
    )

    /** Jak odczytać wartość miary z godziny prognozy i z obserwacji oraz jak ją zapisać. */
    private class MetricSpec(
        val hour: (HourlyEntry) -> Double?,
        val now: (CurrentConditions) -> Double?,
        val text: (Double) -> String,
    )

    private fun spec(kind: MetricKind): MetricSpec = when (kind) {
        MetricKind.WIND -> MetricSpec(hour = { it.wind.speed }, now = { it.wind.speed }, text = { format.speed(it).value })
        // Teraz: opad zmierzony w ostatniej godzinie.
        MetricKind.PRECIPITATION -> MetricSpec(hour = { it.precipAmount }, now = { it.precip.last1h }, text = { format.rain(it).value })
        MetricKind.UV -> MetricSpec(
            hour = { it.uvIndex?.toDouble() },
            now = { it.uvIndex?.toDouble() },
            text = { it.roundToInt().toString() },
        )
        MetricKind.HUMIDITY -> MetricSpec(
            hour = { it.humidity?.toDouble() },
            now = { it.humidity?.toDouble() },
            text = { format.percent(it.roundToInt()) },
        )
        MetricKind.PRESSURE -> MetricSpec(hour = { it.pressure }, now = { it.pressure }, text = { format.pressure(it).value })
        MetricKind.VISIBILITY -> MetricSpec(hour = { it.visibility }, now = { it.visibility }, text = { format.distance(it).value })
    }

    private companion object {
        const val PERCENT = 100f
        const val FLAT_LEVEL = 0.5f
    }
}
