package emsoft.weather.core.domain.trend

import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayPart
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.WeatherCondition
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Horyzont czasowy nadchodzącej zmiany: najbliższe 3 dni albo tydzień (dni 4–7). */
enum class TrendHorizon(val days: Long) {
    DAYS_3(3L),
    DAYS_7(7L),
}

/** Rodzaj znaczącej zmiany pogody. */
enum class TrendKind {
    COOLING,
    WARMING,
    FREEZING_RAIN,
    STORM,
    RAIN,
    SNOW,
    FOG,
    WIND,
}

/**
 * Znacząca zmiana pogody w najbliższych dniach.
 *
 * @param horizon przedział czasu, w którym zmiana się zaczyna (`DAYS_3` dla dni 1–3, `DAYS_7` dla 4–7)
 * @param date pierwszy dzień wystąpienia zmiany — stuknięcie kafelka otwiera jego prognozę
 */
data class Trend(
    val kind: TrendKind,
    val horizon: TrendHorizon,
    val date: LocalDate,
)

/**
 * Znaczące zmiany pogody w najbliższych 7 dniach, wyliczane z prognozy dziennej i godzinowej
 * (serwis takich podsumowań nie podaje). Czysta logika: dane i „dziś” przychodzą w parametrach.
 *
 * Algorytm filtruje pojedyncze wahnięcia i mało prawdopodobne sygnały (bez *false positives*):
 *  - ochłodzenie / ocieplenie: porównanie średniej dobowej `(max + min) / 2` i skrajnych temperatur
 *    względem dziś, z wymogiem utrwalenia na co najmniej dwóch kolejnych dniach (dla dnia 7.
 *    weryfikowanym dniem 8.) i bez sprzecznych kierunków w tym samym oknie;
 *  - znaczne opady deszczu / śniegu: wysokie progi dobowe albo suma dwudniowa (dla opadu przez
 *    północ) przy wystarczającym prawdopodobieństwie opadu; opad śniegu nie dubluje się z deszczem;
 *  - marznący deszcz, burze: kody warunków (i `thunderIndex` dla burz) z progiem prawdopodobieństwa
 *    różnicowanym dla zjawisk pewnych i rozproszonych;
 *  - mgły: wyłącznie kod mgły `20` (bez zamglenia/pyłu/dymu) albo niska widzialność przez ≥ 3 godz.
 *    z wykluczeniem godzin opadowych;
 *  - silny wiatr: wysoka prędkość średnia albo utrzymujące się silne porywy.
 *
 * Każdego rodzaju najwyżej jedna zmiana (najwcześniejsze wystąpienie wyznacza horyzont 3 albo 7 dni).
 */
object ForecastTrends {
    const val SHORT_HORIZON_DAYS = 3L
    const val HORIZON_DAYS = 7L

    // Temperatura (°C) — średnia dobowa i skrajna; przed fałszywymi alarmami chroni wymóg utrwalenia.
    const val TEMP_MEAN_CHANGE = 5.0
    const val TEMP_EXTREME_CHANGE = 6.0
    const val TEMP_PERSIST_MEAN_CHANGE = 4.5
    const val TEMP_FALLBACK_MAX_CHANGE = 7.0
    const val TEMP_FALLBACK_PERSIST_MAX = 5.5

    // Opady (mm deszczu, cm śniegu) i prawdopodobieństwo (%).
    const val MIN_PRECIP_CHANCE_3D = 50
    const val MIN_PRECIP_CHANCE_7D = 60
    const val HEAVY_RAIN_3D = 20.0
    const val HEAVY_RAIN_7D = 25.0
    const val TWO_DAY_RAIN_MIN = 10.0
    const val TWO_DAY_RAIN_TOTAL = 30.0
    const val HEAVY_SNOW_3D = 8.0
    const val HEAVY_SNOW_7D = 10.0
    const val TWO_DAY_SNOW_MIN = 5.0
    const val TWO_DAY_SNOW_TOTAL = 14.0
    private const val SIGNIFICANT_SNOW_CM = 1.0

    // Burze i marznący deszcz.
    const val STORM_THUNDER_INDEX_MIN = 2
    const val STRONG_EVENT_CHANCE_3D = 40
    const val STRONG_EVENT_CHANCE_7D = 50
    const val STRONG_SINGLE_HOUR_CHANCE_3D = 50
    const val STRONG_SINGLE_HOUR_CHANCE_7D = 60
    const val SCATTERED_STORM_CHANCE_3D = 55
    const val SCATTERED_STORM_CHANCE_7D = 65
    const val EVENT_MIN_HOURS = 2

    // Mgły (widzialność w km).
    const val FOG_VISIBILITY_3D = 1.0
    const val FOG_VISIBILITY_7D = 0.5
    const val FOG_MIN_HOURS = 3
    private const val FOG_MAX_HOURLY_RAIN = 0.2
    private const val FOG_MAX_HOURLY_SNOW = 0.1

    // Wiatr (km/h).
    const val STRONG_WIND_3D = 45.0
    const val STRONG_WIND_7D = 50.0
    const val STRONG_GUST = 70.0
    const val EXTREME_GUST = 80.0
    const val WIND_MIN_HOURS = 2

    fun detect(forecast: Forecast, today: LocalDate): List<Trend> {
        val horizon = forecast.days
            .filter { it.date > today && it.date <= today.plusDays(HORIZON_DAYS) }
            .sortedBy { it.date }
        if (horizon.isEmpty()) return emptyList()

        val confirmationDay = forecast.days.firstOrNull { it.date == today.plusDays(HORIZON_DAYS + 1) }
        val referenceTemp = forecast.days.firstOrNull { it.date == today }?.let(::dayTemp)
        val hoursByDate = forecast.hours.groupBy { it.time.toLocalDate() }

        val snowDates = heavySnowDates(horizon, confirmationDay, today)
        val snowTrend = snowDates.firstOrNull()?.let { Trend(TrendKind.SNOW, horizonOf(today, it), it) }

        return buildList {
            addAll(temperatures(horizon, confirmationDay, referenceTemp, today))
            freezingRain(horizon, hoursByDate, today)?.let(::add)
            storm(horizon, hoursByDate, today)?.let(::add)
            rain(horizon, confirmationDay, today, snowDates)?.let(::add)
            snowTrend?.let(::add)
            fog(horizon, hoursByDate, today)?.let(::add)
            wind(horizon, hoursByDate, today)?.let(::add)
        }.sortedWith(compareBy<Trend> { it.horizon }.thenBy { it.date }.thenBy { it.kind.ordinal })
    }

    private fun horizonOf(today: LocalDate, date: LocalDate): TrendHorizon =
        if (ChronoUnit.DAYS.between(today, date) <= SHORT_HORIZON_DAYS) TrendHorizon.DAYS_3 else TrendHorizon.DAYS_7

    // --- Temperatura -----------------------------------------------------------------------------

    private data class DayTemp(val max: Double, val min: Double?) {
        val mean: Double get() = if (min != null) (max + min) / 2.0 else max
    }

    private data class TempCandidate(val trend: Trend, val strength: Double)

    /** Maksimum pory dziennej (po zmierzchu doby bieżącej — maksimum doby kalendarzowej) i minimum. */
    private fun dayTemp(day: DailyForecast): DayTemp? {
        val max = day.highTemp ?: day.calendarDayTempMax ?: return null
        val min = day.lowTemp ?: day.calendarDayTempMin
        return DayTemp(max, min)
    }

    private fun temperatures(
        horizon: List<DailyForecast>,
        confirmationDay: DailyForecast?,
        reference: DayTemp?,
        today: LocalDate,
    ): List<Trend> {
        reference ?: return emptyList()
        val cooling = temperatureCandidate(horizon, confirmationDay, reference, today, cooling = true)
        val warming = temperatureCandidate(horizon, confirmationDay, reference, today, cooling = false)
        return when {
            cooling == null && warming == null -> emptyList()
            cooling != null && warming == null -> listOf(cooling.trend)
            cooling == null && warming != null -> listOf(warming.trend)
            cooling!!.trend.horizon != warming!!.trend.horizon -> listOf(cooling.trend, warming.trend)
            cooling.strength > warming.strength -> listOf(cooling.trend)
            warming.strength > cooling.strength -> listOf(warming.trend)
            else -> listOf(if (cooling.trend.date <= warming.trend.date) cooling.trend else warming.trend)
        }
    }

    private fun temperatureCandidate(
        horizon: List<DailyForecast>,
        confirmationDay: DailyForecast?,
        reference: DayTemp,
        today: LocalDate,
        cooling: Boolean,
    ): TempCandidate? {
        val sign = if (cooling) -1.0 else 1.0
        val series = horizon + listOfNotNull(confirmationDay)
        for (i in horizon.indices) {
            val day = horizon[i]
            val temp = dayTemp(day) ?: continue
            val bucket = horizonOf(today, day.date)
            if (!meetsTempThreshold(temp, reference, sign)) continue

            val prev = if (i > 0) horizon[i - 1].takeIf { it.date == day.date.minusDays(1) }?.let(::dayTemp) else null
            val next = series.getOrNull(i + 1)?.takeIf { it.date == day.date.plusDays(1) }?.let(::dayTemp)
            val confirmed = (prev != null && meetsTempPersistence(prev, reference, sign)) ||
                (next != null && meetsTempPersistence(next, reference, sign))
            if (!confirmed) continue

            val peakStrength = horizon.drop(i)
                .takeWhile { horizonOf(today, it.date) == bucket }
                .mapNotNull { dayTemp(it)?.let { t -> tempShift(t, reference, sign) } }
                .maxOrNull() ?: tempShift(temp, reference, sign)
            return TempCandidate(
                trend = Trend(if (cooling) TrendKind.COOLING else TrendKind.WARMING, bucket, day.date),
                strength = peakStrength,
            )
        }
        return null
    }

    private fun meetsTempThreshold(temp: DayTemp, ref: DayTemp, sign: Double): Boolean {
        val dMax = sign * (temp.max - ref.max)
        if (temp.min != null && ref.min != null) {
            val dMin = sign * (temp.min - ref.min)
            val dMean = sign * (temp.mean - ref.mean)
            return dMean >= TEMP_MEAN_CHANGE && maxOf(dMax, dMin) >= TEMP_EXTREME_CHANGE
        }
        return dMax >= TEMP_FALLBACK_MAX_CHANGE
    }

    private fun meetsTempPersistence(temp: DayTemp, ref: DayTemp, sign: Double): Boolean =
        if (temp.min != null && ref.min != null) {
            sign * (temp.mean - ref.mean) >= TEMP_PERSIST_MEAN_CHANGE
        } else {
            sign * (temp.max - ref.max) >= TEMP_FALLBACK_PERSIST_MAX
        }

    private fun tempShift(temp: DayTemp, ref: DayTemp, sign: Double): Double =
        if (temp.min != null && ref.min != null) sign * (temp.mean - ref.mean) else sign * (temp.max - ref.max)

    // --- Opady śniegu i deszczu ------------------------------------------------------------------

    private fun precipChance(day: DailyForecast): Int? =
        listOfNotNull(day.day?.precipChance, day.night?.precipChance, day.precipChance).maxOrNull()

    private fun meetsPrecipChance(day: DailyForecast, horizon: TrendHorizon): Boolean {
        val chance = precipChance(day) ?: return true
        val min = if (horizon == TrendHorizon.DAYS_3) MIN_PRECIP_CHANCE_3D else MIN_PRECIP_CHANCE_7D
        return chance >= min
    }

    private fun heavySnowDates(
        horizon: List<DailyForecast>,
        confirmationDay: DailyForecast?,
        today: LocalDate,
    ): Set<LocalDate> {
        val series = horizon + listOfNotNull(confirmationDay)
        val dates = LinkedHashSet<LocalDate>()
        for (i in horizon.indices) {
            val day = horizon[i]
            val bucket = horizonOf(today, day.date)
            if (!meetsPrecipChance(day, bucket)) continue
            val snow = day.snowAmount ?: 0.0
            val singleLimit = if (bucket == TrendHorizon.DAYS_3) HEAVY_SNOW_3D else HEAVY_SNOW_7D
            if (snow >= singleLimit) {
                dates += day.date
                continue
            }
            val next = series.getOrNull(i + 1)?.takeIf { it.date == day.date.plusDays(1) } ?: continue
            val nextBucket = if (ChronoUnit.DAYS.between(today, next.date) <= SHORT_HORIZON_DAYS) {
                TrendHorizon.DAYS_3
            } else {
                TrendHorizon.DAYS_7
            }
            val nextSnow = next.snowAmount ?: 0.0
            if (snow >= TWO_DAY_SNOW_MIN && nextSnow >= TWO_DAY_SNOW_MIN &&
                snow + nextSnow >= TWO_DAY_SNOW_TOTAL && meetsPrecipChance(next, nextBucket)
            ) {
                dates += day.date
                if (next.date <= today.plusDays(HORIZON_DAYS)) dates += next.date
            }
        }
        return dates
    }

    private fun liquidRain(day: DailyForecast): Double {
        val precip = day.precipAmount ?: 0.0
        val snow = day.snowAmount ?: 0.0
        // Śladowy śnieg (< 1 cm) pomijamy; przy większym odejmujemy jego przybliżony ekwiwalent wodny (1 cm ≈ 1 mm).
        return if (snow >= SIGNIFICANT_SNOW_CM) (precip - snow).coerceAtLeast(0.0) else precip
    }

    private fun rain(
        horizon: List<DailyForecast>,
        confirmationDay: DailyForecast?,
        today: LocalDate,
        snowDates: Set<LocalDate>,
    ): Trend? {
        val series = horizon + listOfNotNull(confirmationDay)
        for (i in horizon.indices) {
            val day = horizon[i]
            if (day.date in snowDates) continue
            val bucket = horizonOf(today, day.date)
            if (!meetsPrecipChance(day, bucket)) continue
            val amount = liquidRain(day)
            val singleLimit = if (bucket == TrendHorizon.DAYS_3) HEAVY_RAIN_3D else HEAVY_RAIN_7D
            if (amount >= singleLimit) {
                return Trend(TrendKind.RAIN, bucket, day.date)
            }
            val next = series.getOrNull(i + 1)?.takeIf { it.date == day.date.plusDays(1) } ?: continue
            if (next.date in snowDates) continue
            val nextBucket = if (ChronoUnit.DAYS.between(today, next.date) <= SHORT_HORIZON_DAYS) {
                TrendHorizon.DAYS_3
            } else {
                TrendHorizon.DAYS_7
            }
            val nextAmount = liquidRain(next)
            if (amount >= TWO_DAY_RAIN_MIN && nextAmount >= TWO_DAY_RAIN_MIN &&
                amount + nextAmount >= TWO_DAY_RAIN_TOTAL && meetsPrecipChance(next, nextBucket)
            ) {
                return Trend(TrendKind.RAIN, bucket, day.date)
            }
        }
        return null
    }

    // --- Marznący deszcz -------------------------------------------------------------------------

    private fun freezingRain(
        horizon: List<DailyForecast>,
        hoursByDate: Map<LocalDate, List<HourlyEntry>>,
        today: LocalDate,
    ): Trend? {
        for (day in horizon) {
            val bucket = horizonOf(today, day.date)
            if (hasFreezingRain(day, hoursByDate[day.date].orEmpty(), bucket)) {
                return Trend(TrendKind.FREEZING_RAIN, bucket, day.date)
            }
        }
        return null
    }

    private fun hasFreezingRain(day: DailyForecast, hours: List<HourlyEntry>, horizon: TrendHorizon): Boolean {
        val minStrong = if (horizon == TrendHorizon.DAYS_3) STRONG_EVENT_CHANCE_3D else STRONG_EVENT_CHANCE_7D
        val minDrizzle = if (horizon == TrendHorizon.DAYS_3) MIN_PRECIP_CHANCE_3D else MIN_PRECIP_CHANCE_7D
        val minSingleHour = if (horizon == TrendHorizon.DAYS_3) STRONG_SINGLE_HOUR_CHANCE_3D else STRONG_SINGLE_HOUR_CHANCE_7D

        val parts = listOfNotNull(day.day, day.night)
        if (parts.any { part -> isFreezingRainCondition(part.conditionKind, part.precipChance, minStrong, minDrizzle) }) return true
        if (parts.isEmpty() && isFreezingRainCondition(day.conditionKind, day.precipChance, minStrong, minDrizzle)) return true

        var freezingHours = 0
        for (hour in hours) {
            val kind = hour.conditionKind
            val chance = hour.precipChance
            val strong = kind == WeatherCondition.FREEZING_RAIN && (chance == null || chance >= minStrong)
            val drizzle = kind == WeatherCondition.FREEZING_DRIZZLE && chance != null && chance >= minDrizzle
            if (kind == WeatherCondition.FREEZING_RAIN && (chance ?: 0) >= minSingleHour) return true
            if (strong || drizzle) freezingHours++
        }
        return freezingHours >= EVENT_MIN_HOURS
    }

    private fun isFreezingRainCondition(
        kind: WeatherCondition?,
        chance: Int?,
        minStrong: Int,
        minDrizzle: Int,
    ): Boolean = when (kind) {
        WeatherCondition.FREEZING_RAIN -> chance == null || chance >= minStrong
        WeatherCondition.FREEZING_DRIZZLE -> chance != null && chance >= minDrizzle
        else -> false
    }

    // --- Burze -----------------------------------------------------------------------------------

    private fun storm(
        horizon: List<DailyForecast>,
        hoursByDate: Map<LocalDate, List<HourlyEntry>>,
        today: LocalDate,
    ): Trend? {
        for (day in horizon) {
            val bucket = horizonOf(today, day.date)
            if (hasStorm(day, hoursByDate[day.date].orEmpty(), bucket)) {
                return Trend(TrendKind.STORM, bucket, day.date)
            }
        }
        return null
    }

    private fun hasStorm(day: DailyForecast, hours: List<HourlyEntry>, horizon: TrendHorizon): Boolean {
        val minStrong = if (horizon == TrendHorizon.DAYS_3) STRONG_EVENT_CHANCE_3D else STRONG_EVENT_CHANCE_7D
        val minScattered = if (horizon == TrendHorizon.DAYS_3) SCATTERED_STORM_CHANCE_3D else SCATTERED_STORM_CHANCE_7D
        val minSingleHour = if (horizon == TrendHorizon.DAYS_3) STRONG_SINGLE_HOUR_CHANCE_3D else STRONG_SINGLE_HOUR_CHANCE_7D

        val parts = listOfNotNull(day.day, day.night)
        if (parts.any { part -> isStormPart(part, minStrong, minScattered) }) return true
        if (parts.isEmpty() && isStormCondition(day.conditionKind, day.precipChance, null, minStrong, minScattered)) return true

        var stormHours = 0
        for (hour in hours) {
            val kind = hour.conditionKind
            val chance = hour.precipChance
            val strong = kind?.isStrongStorm == true && (chance == null || chance >= minStrong)
            val scattered = kind?.isScatteredStorm == true && chance != null && chance >= minScattered
            if (kind?.isStrongStorm == true && (chance ?: 0) >= minSingleHour) return true
            if (strong || scattered) stormHours++
        }
        return stormHours >= EVENT_MIN_HOURS
    }

    private fun isStormPart(part: DayPart, minStrong: Int, minScattered: Int): Boolean =
        isStormCondition(part.conditionKind, part.precipChance, part.thunderIndex, minStrong, minScattered)

    private fun isStormCondition(
        kind: WeatherCondition?,
        chance: Int?,
        thunderIndex: Int?,
        minStrong: Int,
        minScattered: Int,
    ): Boolean {
        val strongSignal = kind?.isStrongStorm == true || (thunderIndex ?: 0) >= STORM_THUNDER_INDEX_MIN
        if (strongSignal) return chance == null || chance >= minStrong
        if (kind?.isScatteredStorm == true) return chance != null && chance >= minScattered
        return false
    }

    // --- Mgły ------------------------------------------------------------------------------------

    private fun fog(
        horizon: List<DailyForecast>,
        hoursByDate: Map<LocalDate, List<HourlyEntry>>,
        today: LocalDate,
    ): Trend? {
        for (day in horizon) {
            val bucket = horizonOf(today, day.date)
            if (hasFog(day, hoursByDate[day.date].orEmpty(), bucket)) {
                return Trend(TrendKind.FOG, bucket, day.date)
            }
        }
        return null
    }

    private fun hasFog(day: DailyForecast, hours: List<HourlyEntry>, horizon: TrendHorizon): Boolean {
        if (day.day?.conditionKind == WeatherCondition.FOG ||
            day.night?.conditionKind == WeatherCondition.FOG ||
            day.conditionKind == WeatherCondition.FOG
        ) {
            return true
        }
        val visLimit = if (horizon == TrendHorizon.DAYS_3) FOG_VISIBILITY_3D else FOG_VISIBILITY_7D
        val foggyHours = hours.count { hour ->
            hour.conditionKind == WeatherCondition.FOG || (
                hour.visibility != null &&
                    hour.visibility <= visLimit &&
                    hour.conditionKind?.isPrecipitationOrStorm != true &&
                    (hour.precipAmount ?: 0.0) < FOG_MAX_HOURLY_RAIN &&
                    (hour.snowAmount ?: 0.0) < FOG_MAX_HOURLY_SNOW
                )
        }
        return foggyHours >= FOG_MIN_HOURS
    }

    // --- Silny wiatr -----------------------------------------------------------------------------

    private fun wind(
        horizon: List<DailyForecast>,
        hoursByDate: Map<LocalDate, List<HourlyEntry>>,
        today: LocalDate,
    ): Trend? {
        for (day in horizon) {
            val bucket = horizonOf(today, day.date)
            if (hasStrongWind(day, hoursByDate[day.date].orEmpty(), bucket)) {
                return Trend(TrendKind.WIND, bucket, day.date)
            }
        }
        return null
    }

    private fun hasStrongWind(day: DailyForecast, hours: List<HourlyEntry>, horizon: TrendHorizon): Boolean {
        val daySpeedLimit = if (horizon == TrendHorizon.DAYS_3) STRONG_WIND_3D else STRONG_WIND_7D
        val daySpeed = listOfNotNull(day.day?.wind?.speed, day.night?.wind?.speed, day.wind.speed).maxOrNull() ?: 0.0
        if (daySpeed >= daySpeedLimit) return true

        var strongSpeedHours = 0
        var strongGustHours = 0
        for (hour in hours) {
            if ((hour.wind.speed ?: 0.0) >= daySpeedLimit) strongSpeedHours++
            val gust = hour.wind.gust ?: 0.0
            if (gust >= EXTREME_GUST) return true
            if (gust >= STRONG_GUST) strongGustHours++
        }
        return strongSpeedHours >= WIND_MIN_HOURS || strongGustHours >= WIND_MIN_HOURS
    }
}
