package emsoft.weather.core.domain.trend

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayPart
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.WeatherCondition
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Znaczące zmiany pogody w horyzoncie 3 i 7 dni oraz odporność algorytmu na *false positives*.
 * Bazą jest stabilna pogoda z danych przykładowych, w której modyfikujemy wybrane dni lub godziny.
 */
class ForecastTrendsTest {
    private val observedAt = OffsetDateTime.parse("2026-11-19T10:00:00+01:00")
    private val today: LocalDate = observedAt.toLocalDate()
    private val stable = SampleForecasts.forecast(observedAt = observedAt, profile = SampleProfile.DEFAULT)
    private val todayMax = checkNotNull(stable.days.first().highTemp)
    private val todayMin = checkNotNull(stable.days.first().lowTemp)

    private fun Forecast.day(index: Int, change: (DailyForecast) -> DailyForecast) =
        copy(days = days.mapIndexed { i, day -> if (i == index) change(day) else day })

    private fun Forecast.dayRange(indices: IntRange, change: (DailyForecast) -> DailyForecast) =
        copy(days = days.mapIndexed { i, day -> if (i in indices) change(day) else day })

    private fun Forecast.hoursOn(
        daysAhead: Long,
        hoursOfDay: IntRange,
        change: (HourlyEntry) -> HourlyEntry,
    ): Forecast {
        val targetDate = this@ForecastTrendsTest.today.plusDays(daysAhead)
        return copy(
            hours = hours.map { entry ->
                if (entry.time.toLocalDate() == targetDate && entry.time.hour in hoursOfDay) change(entry) else entry
            },
        )
    }

    private fun DailyForecast.withDayPart(change: (DayPart) -> DayPart) =
        copy(day = day?.let(change))

    private fun DailyForecast.withNightPart(change: (DayPart) -> DayPart) =
        copy(night = night?.let(change))

    private fun DailyForecast.withPrecipChance(chance: Int) =
        copy(
            precipChance = chance,
            day = day?.copy(precipChance = chance),
            night = night?.copy(precipChance = chance),
        )

    private fun detect(forecast: Forecast) = ForecastTrends.detect(forecast, today)

    // --- Podstawy i horyzonty --------------------------------------------------------------------

    @Test
    fun `stable weather has no trends`() {
        assertTrue(detect(stable).isEmpty())
    }

    @Test
    fun `no days ahead means no trends`() {
        assertTrue(detect(stable.copy(days = stable.days.take(1))).isEmpty())
        assertTrue(detect(stable.copy(days = emptyList())).isEmpty())
    }

    @Test
    fun `today and days beyond seven do not trigger trends`() {
        assertTrue(
            detect(stable.day(0) { it.copy(precipAmount = 40.0).withPrecipChance(90) }).isEmpty(),
            "dziś to nie nadchodząca zmiana",
        )
        assertTrue(
            detect(stable.day(8) { it.copy(snowAmount = 25.0).withPrecipChance(90) }).isEmpty(),
            "za daleko (dzień 8.)",
        )
    }

    // --- Temperatura: ochłodzenie i ocieplenie ---------------------------------------------------

    @Test
    fun `sustained cooling in the next three days`() {
        val forecast = stable.dayRange(2..3) { it.copy(tempMax = todayMax - 8, tempMin = todayMin - 6) }

        val trend = detect(forecast).single()

        assertEquals(TrendKind.COOLING, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)
        assertEquals(today.plusDays(2), trend.date)
    }

    @Test
    fun `cooling starting on day three and confirmed by day four stays in the three-day horizon`() {
        val forecast = stable.dayRange(3..4) { it.copy(tempMax = todayMax - 8, tempMin = todayMin - 6) }

        val trend = detect(forecast).single()

        assertEquals(TrendKind.COOLING, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)
        assertEquals(today.plusDays(3), trend.date)
    }

    @Test
    fun `sustained cooling in days four to seven uses the seven-day horizon`() {
        val forecast = stable.dayRange(5..6) { it.copy(tempMax = todayMax - 7, tempMin = todayMin - 4) }

        val trend = detect(forecast).single()

        assertEquals(TrendKind.COOLING, trend.kind)
        assertEquals(TrendHorizon.DAYS_7, trend.horizon)
        assertEquals(today.plusDays(5), trend.date)
    }

    @Test
    fun `gradual real-world cooling into frost next week is detected while a mild four-degree dip is ignored`() {
        // Rzeczywiste dane dla Augustowa (20.11.2026): 7/-1 → 4/1, 3/1, 3/-1, 1/-2, 1/-4, 0/-4, -1/-5, -1/-4.
        val augustow = listOf(
            7.0 to -1.0, 4.0 to 1.0, 3.0 to 1.0, 3.0 to -1.0,
            1.0 to -2.0, 1.0 to -4.0, 0.0 to -4.0, -1.0 to -5.0, -1.0 to -4.0,
        ).foldIndexed(stable) { i, acc, (max, min) ->
            acc.day(i) { it.copy(tempMax = max, tempMin = min) }
        }
        val trend = detect(augustow).single()
        assertEquals(TrendKind.COOLING, trend.kind)
        assertEquals(TrendHorizon.DAYS_7, trend.horizon)
        assertEquals(today.plusDays(6), trend.date)

        // Łagodne ochłodzenie o 4° (jak nad morzem: 5/2 → 1/-2) nie wywołuje alarmu.
        val mildDip = stable
            .day(0) { it.copy(tempMax = 5.0, tempMin = 2.0) }
            .dayRange(1..8) { it.copy(tempMax = 1.0, tempMin = -2.0) }
        assertTrue(detect(mildDip).isEmpty())
    }

    @Test
    fun `cooling on day seven confirmed by day eight is detected, unconfirmed is ignored`() {
        val unconfirmed = stable.day(7) { it.copy(tempMax = todayMax - 9, tempMin = todayMin - 7) }
        assertTrue(detect(unconfirmed).isEmpty(), "pojedynczy chłodny dzień 7. bez potwierdzenia")

        val confirmed = stable.dayRange(7..8) { it.copy(tempMax = todayMax - 9, tempMin = todayMin - 7) }
        val trend = detect(confirmed).single()
        assertEquals(TrendKind.COOLING, trend.kind)
        assertEquals(TrendHorizon.DAYS_7, trend.horizon)
        assertEquals(today.plusDays(7), trend.date)
    }

    @Test
    fun `single-day temperature blip is not a trend`() {
        val forecast = stable.day(2) { it.copy(tempMax = todayMax - 10, tempMin = todayMin - 8) }

        assertTrue(detect(forecast).isEmpty())
    }

    @Test
    fun `cloudy daytime drop with warmer night does not falsely report cooling`() {
        // Dziś 21/13 (śr. 17), kolejne dwa dni pochmurne 14/18 (śr. 16) — Δmax = -7°, ale Δśr = -1°.
        val forecast = stable.dayRange(2..3) { it.copy(tempMax = todayMax - 7, tempMin = todayMin + 5) }

        assertTrue(detect(forecast).isEmpty())
    }

    @Test
    fun `sustained warming after dusk uses calendar day maximum as reference`() {
        val evening = stable
            .day(0) { it.copy(tempMax = null, calendarDayTempMax = 10.0, tempMin = 4.0) }
            .dayRange(1..2) { it.copy(tempMax = 18.0, tempMin = 10.0) }

        val trend = detect(evening).single()

        assertEquals(TrendKind.WARMING, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)
        assertEquals(today.plusDays(1), trend.date)
    }

    @Test
    fun `same horizon keeps only the stronger temperature direction, different horizons can have both`() {
        // W oknie 3 dni najpierw +7° śr., potem -9° śr. — wygrywa silniejsze ochłodzenie.
        val sameHorizon = stable
            .day(1) { it.copy(tempMax = todayMax + 8, tempMin = todayMin + 6) }
            .day(2) { it.copy(tempMax = todayMax + 6, tempMin = todayMin + 5) }
            .day(3) { it.copy(tempMax = todayMax - 10, tempMin = todayMin - 8) }
            .day(4) { it.copy(tempMax = todayMax - 10, tempMin = todayMin - 8) }

        val one = detect(sameHorizon).single()
        assertEquals(TrendKind.COOLING, one.kind)
        assertEquals(TrendHorizon.DAYS_3, one.horizon)

        // Ocieplenie w 3 dniach, a potem ochłodzenie w 7 dniach — spójna para między horyzontami.
        val splitHorizons = stable
            .dayRange(1..2) { it.copy(tempMax = todayMax + 8, tempMin = todayMin + 6) }
            .dayRange(5..6) { it.copy(tempMax = todayMax - 9, tempMin = todayMin - 7) }

        assertEquals(
            listOf(TrendKind.WARMING to TrendHorizon.DAYS_3, TrendKind.COOLING to TrendHorizon.DAYS_7),
            detect(splitHorizons).map { it.kind to it.horizon },
        )
    }

    // --- Opady deszczu i śniegu ------------------------------------------------------------------

    @Test
    fun `heavy rain requires enough amount and probability and picks the earliest qualifying day`() {
        val lowChance = stable.day(2) { it.copy(precipAmount = 25.0).withPrecipChance(35) }
        assertTrue(detect(lowChance).isEmpty(), "niskie prawdopodobieństwo to false positive")

        val belowThreshold = stable.day(2) { it.copy(precipAmount = 19.9).withPrecipChance(80) }
        assertTrue(detect(belowThreshold).isEmpty())

        val twoRainDays = stable
            .day(2) { it.copy(precipAmount = 21.0).withPrecipChance(75) }
            .day(5) { it.copy(precipAmount = 35.0).withPrecipChance(90) }
        val trend = detect(twoRainDays).single()
        assertEquals(TrendKind.RAIN, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon, "pierwszy dzień, nie maksimum w dniu 5.")
        assertEquals(today.plusDays(2), trend.date)
    }

    @Test
    fun `rain split across two consecutive days is detected`() {
        val midnightRain = stable
            .day(2) { it.copy(precipAmount = 15.0).withPrecipChance(70) }
            .day(3) { it.copy(precipAmount = 16.0).withPrecipChance(75) }

        val trend = detect(midnightRain).single()

        assertEquals(TrendKind.RAIN, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)
        assertEquals(today.plusDays(2), trend.date)
    }

    @Test
    fun `heavy snow does not double-count as rain, while mixed rain with a little snow still counts as rain`() {
        val snowOnly = stable.day(2) { it.copy(precipAmount = 25.0, snowAmount = 12.0).withPrecipChance(80) }
        assertEquals(listOf(TrendKind.SNOW), detect(snowOnly).map { it.kind })

        val mixedMostlyRain = stable.day(2) { it.copy(precipAmount = 23.0, snowAmount = 2.0).withPrecipChance(80) }
        assertEquals(listOf(TrendKind.RAIN), detect(mixedMostlyRain).map { it.kind })

        val snowSplitAcrossMidnight = stable
            .day(4) { it.copy(snowAmount = 7.0).withPrecipChance(70) }
            .day(5) { it.copy(snowAmount = 7.5).withPrecipChance(70) }
        val snowTrend = detect(snowSplitAcrossMidnight).single()
        assertEquals(TrendKind.SNOW, snowTrend.kind)
        assertEquals(TrendHorizon.DAYS_7, snowTrend.horizon)
        assertEquals(today.plusDays(4), snowTrend.date)
    }

    @Test
    fun `nighttime rain chance unlocks precipitation when day is dry`() {
        val nightRain = stable.day(2) { day ->
            day.copy(precipAmount = 22.0, precipChance = 10)
                .withDayPart { it.copy(precipChance = 10) }
                .withNightPart { it.copy(precipChance = 80) }
        }

        assertEquals(listOf(TrendKind.RAIN), detect(nightRain).map { it.kind })
    }

    // --- Marznący deszcz -------------------------------------------------------------------------

    @Test
    fun `freezing rain from day part or sustained hours, ignoring low-probability drizzle`() {
        val lowChanceDrizzle = stable.day(2) { it.withDayPart { p -> p.copy(conditionKind = WeatherCondition.FREEZING_DRIZZLE, precipChance = 30) } }
        assertTrue(detect(lowChanceDrizzle).isEmpty())

        val freezingRainDay = stable.day(2) { it.withNightPart { p -> p.copy(conditionKind = WeatherCondition.FREEZING_RAIN, precipChance = 60) } }
        val trend = detect(freezingRainDay).single()
        assertEquals(TrendKind.FREEZING_RAIN, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)

        val freezingRainHours = stable.hoursOn(daysAhead = 5, hoursOfDay = 6..7) {
            it.copy(conditionKind = WeatherCondition.FREEZING_RAIN, precipChance = 65)
        }
        val weekTrend = detect(freezingRainHours).single()
        assertEquals(TrendKind.FREEZING_RAIN, weekTrend.kind)
        assertEquals(TrendHorizon.DAYS_7, weekTrend.horizon)
    }

    // --- Burze -----------------------------------------------------------------------------------

    @Test
    fun `isolated low-probability thunderstorms are ignored, real storms are detected`() {
        // Klasyczny letni false positive: izolowane burze z 30% szansą.
        val weakIsolated = stable.day(2) { it.withDayPart { p -> p.copy(conditionKind = WeatherCondition.THUNDERSTORM_DAY, precipChance = 30) } }
        assertTrue(detect(weakIsolated).isEmpty())

        // thunderIndex = 1 („możliwe”) bez silnej ikony również nie wywołuje alarmu.
        val weakIndex = stable.day(2) { it.withDayPart { p -> p.copy(thunderIndex = 1, precipChance = 40) } }
        assertTrue(detect(weakIndex).isEmpty())

        // Spodziewane burze (thunderIndex = 2) z rozsądną szansą — wykryte.
        val expectedByIndex = stable.day(2) { it.withDayPart { p -> p.copy(thunderIndex = 2, precipChance = 50) } }
        assertEquals(TrendKind.STORM, detect(expectedByIndex).single().kind)

        // Silne burze w godzinach (2 godziny) w horyzoncie 7 dni.
        val hourlyStorm = stable.hoursOn(daysAhead = 5, hoursOfDay = 16..17) {
            it.copy(conditionKind = WeatherCondition.THUNDERSTORM, precipChance = 60)
        }
        val stormTrend = detect(hourlyStorm).single()
        assertEquals(TrendKind.STORM, stormTrend.kind)
        assertEquals(TrendHorizon.DAYS_7, stormTrend.horizon)
    }

    // --- Mgły ------------------------------------------------------------------------------------

    @Test
    fun `haze, brief dawn fog, and low visibility during snow do not falsely report fog`() {
        // Zamglenie (HAZE) to nie gęsta mgła (FOG).
        val haze = stable.day(2) { it.withDayPart { p -> p.copy(conditionKind = WeatherCondition.HAZE) } }
        assertTrue(detect(haze).isEmpty())

        // Tylko 2 godziny z niską widzialnością (poniżej wymogu 3 godzin).
        val briefMist = stable.hoursOn(daysAhead = 2, hoursOfDay = 4..5) { it.copy(visibility = 0.6) }
        assertTrue(detect(briefMist).isEmpty())

        // Niska widzialność podczas opadu śniegu nie jest mgłą.
        val snowVisibility = stable.hoursOn(daysAhead = 2, hoursOfDay = 10..14) {
            it.copy(conditionKind = WeatherCondition.SNOW, visibility = 0.5, snowAmount = 1.0)
        }
        assertTrue(detect(snowVisibility).isEmpty())
    }

    @Test
    fun `fog from day part icon or three non-precipitating low-visibility hours`() {
        val dayPartFog = stable.day(1) { it.withNightPart { p -> p.copy(conditionKind = WeatherCondition.FOG) } }
        assertEquals(TrendKind.FOG, detect(dayPartFog).single().kind)

        val hourlyFog = stable.hoursOn(daysAhead = 2, hoursOfDay = 3..5) { it.copy(visibility = 0.8) }
        val trend = detect(hourlyFog).single()
        assertEquals(TrendKind.FOG, trend.kind)
        assertEquals(TrendHorizon.DAYS_3, trend.horizon)

        // W oknie 4–7 dni sama widzialność 0,8 km nie wystarcza (próg gęstej mgły 0,5 km).
        val distantModerateFog = stable.hoursOn(daysAhead = 5, hoursOfDay = 3..5) { it.copy(visibility = 0.8) }
        assertTrue(detect(distantModerateFog).isEmpty())

        val distantDenseFog = stable.hoursOn(daysAhead = 5, hoursOfDay = 3..5) { it.copy(visibility = 0.4) }
        assertEquals(TrendHorizon.DAYS_7, detect(distantDenseFog).single().horizon)
    }

    // --- Silny wiatr -----------------------------------------------------------------------------

    @Test
    fun `single marginal gust spike is ignored, sustained gusts or strong wind are detected`() {
        // Pojedyncza godzina z porywem 72 km/h (poniżej 80 km/h) nie wystarcza.
        val singleGust = stable.hoursOn(daysAhead = 2, hoursOfDay = 15..15) {
            it.copy(wind = it.wind.copy(gust = 72.0))
        }
        assertTrue(detect(singleGust).isEmpty())

        // Dwie godziny porywów ≥ 70 km/h — wykryte.
        val sustainedGusts = stable.hoursOn(daysAhead = 2, hoursOfDay = 15..16) {
            it.copy(wind = it.wind.copy(gust = 72.0))
        }
        assertEquals(TrendKind.WIND, detect(sustainedGusts).single().kind)

        // Pojedynczy skrajny poryw ≥ 80 km/h — wykryty.
        val extremeGust = stable.hoursOn(daysAhead = 2, hoursOfDay = 15..15) {
            it.copy(wind = it.wind.copy(gust = 82.0))
        }
        assertEquals(TrendKind.WIND, detect(extremeGust).single().kind)

        // Wiatr 46 km/h wystarcza w oknie 3 dni, ale w dniach 4–7 próg wynosi 50 km/h.
        val distantModerateWind = stable.day(5) { d -> d.withDayPart { it.copy(wind = it.wind.copy(speed = 46.0)) } }
        assertTrue(detect(distantModerateWind).isEmpty())

        val distantStrongWind = stable.day(5) { d -> d.withDayPart { it.copy(wind = it.wind.copy(speed = 52.0)) } }
        assertEquals(TrendHorizon.DAYS_7, detect(distantStrongWind).single().horizon)
    }
}
