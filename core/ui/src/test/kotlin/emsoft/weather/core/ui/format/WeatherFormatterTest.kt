package emsoft.weather.core.ui.format

import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.ui.TestFormat
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class WeatherFormatterTest {
    private val polish = TestFormat.formatter()
    private val american = TestFormat.formatter(locale = TestFormat.american, units = UnitSystem.IMPERIAL, is24Hour = false)

    @Test
    fun `temperature is rounded and has no scale name`() {
        assertEquals("6°", polish.temperature(6.4))
        assertEquals("-44°", polish.temperature(-43.6))
        assertEquals("0°", polish.temperature(-0.4))
        assertEquals("—", polish.temperature(null))
    }

    @Test
    fun `imperial temperature is fahrenheit`() {
        assertEquals("32°", american.temperature(0.0))
        assertEquals("-40°", american.temperature(-40.0))
        assertEquals("63°", american.temperature(17.0))
    }

    @Test
    fun `wind speed carries the unit of the interface language`() {
        assertEquals(Measure("14", "km/godz."), polish.speed(14.2))
        assertEquals("14 km/godz.", polish.speed(14.2).text)
        assertEquals(Measure("10", "mph"), american.speed(16.09))
    }

    @Test
    fun `rain total shows a fraction only when it matters`() {
        assertEquals(Measure("0", "mm"), polish.rain(0.0))
        assertEquals(Measure("<0,1", "mm"), polish.rain(0.04))
        assertEquals(Measure("1,3", "mm"), polish.rain(1.3))
        assertEquals(Measure("3", "mm"), polish.rain(3.0))
        assertEquals(Measure("12", "mm"), polish.rain(12.4))
    }

    @Test
    fun `snow total is in centimeters`() {
        assertEquals(Measure("<0,1", "cm"), polish.snow(0.05))
        assertEquals(Measure("2,5", "cm"), polish.snow(2.5))
    }

    @Test
    fun `imperial precipitation is in inches`() {
        assertEquals(Measure("1", "in"), american.rain(25.4))
        assertEquals(Measure("0.15", "in"), american.rain(3.9))
        assertEquals(Measure("<0.01", "in"), american.rain(0.1))
        assertEquals(Measure("1", "in"), american.snow(2.54))
    }

    @Test
    fun `pressure and distance`() {
        assertEquals(Measure("1002", "hPa"), polish.pressure(1002.4))
        assertEquals(Measure("16", "km"), polish.distance(16.09))
        assertEquals(Measure("4,8", "km"), polish.distance(4.83))
        assertEquals(Measure("29.92", "inHg"), american.pressure(1013.25))
        assertEquals(Measure("10", "mi"), american.distance(16.09))
    }

    @Test
    fun `forecast times stay in the time of the forecast place`() {
        val sunrise = OffsetDateTime.parse("2026-11-16T06:57:00+01:00")
        val evening = OffsetDateTime.parse("2026-11-16T22:00:00-03:00")

        assertEquals("06:57", polish.time(sunrise))
        assertEquals("22:00", polish.hour(evening))
        assertEquals("6:57 AM", american.time(sunrise))
        assertEquals("10 PM", american.hour(evening))
    }

    @Test
    fun `quarter of an hour on the timeline keeps its minutes`() {
        val quarter = OffsetDateTime.parse("2026-11-16T13:45:00+01:00")

        assertEquals("13:45", polish.hour(quarter))
        assertEquals("1:45 PM", american.hour(quarter))
    }

    @Test
    fun `dates follow the layout of the language`() {
        val friday = LocalDate.parse("2026-11-20")

        assertEquals("20.11", polish.shortDate(friday))
        assertEquals("20 listopada", polish.longDate(friday))
        assertEquals("pt., 20 lis", polish.dayAndDate(friday))
        assertEquals("11/20", american.shortDate(friday))
        assertEquals("November 20", american.longDate(friday))
        assertEquals("Fri, Nov 20", american.dayAndDate(friday))
    }

    @Test
    fun `day names are capitalized abbreviations and today has its own name`() {
        val monday = LocalDate.parse("2026-11-16")

        assertEquals("Dziś", polish.shortDay(monday, today = monday))
        assertEquals(
            listOf("Wt.", "Śr.", "Czw.", "Pt.", "Sob.", "Niedz.", "Pon."),
            (1L..7L).map { polish.shortDay(monday.plusDays(it), today = monday) },
        )
        assertEquals("Today", american.shortDay(monday, today = monday))
        assertEquals("Tue", american.shortDay(monday.plusDays(1), today = monday))
        assertEquals("Pon.", polish.shortDay(monday, today = null))
    }

    @Test
    fun `fallback names for categories`() {
        assertEquals("Niski", polish.uvLevelName(0))
        assertEquals("Ekstremalny", polish.uvLevelName(4))
        assertEquals(null, polish.uvLevelName(5))
        assertEquals("Dobra", polish.airQualityCategoryName(1))
        assertEquals("Skrajnie zła", polish.airQualityCategoryName(6))
        assertEquals(null, polish.airQualityCategoryName(0))
    }

    @Test
    fun `air quality headline and pollutants with the decimal separator of the language`() {
        assertEquals("Przeciętna jakość powietrza", polish.airQualityHeadline("Przeciętna"))
        assertEquals("PM2,5", polish.pollutant("PM2.5"))
        assertEquals("O3", polish.pollutant("O3"))
        val english = TestFormat.formatter(locale = TestFormat.american)
        assertEquals("Fair air quality", english.airQualityHeadline("Fair"))
        assertEquals("PM2.5", english.pollutant("PM2.5"))
    }

    @Test
    fun `region decides about units when the user has not chosen`() {
        fun units(tag: String) = DeviceFormat(Locale.forLanguageTag(tag), is24Hour = true).regionUnits

        assertEquals(UnitSystem.METRIC, units("pl-PL"))
        assertEquals(UnitSystem.METRIC, units("en-GB"))
        assertEquals(UnitSystem.IMPERIAL, units("en-US"))
        assertEquals(UnitSystem.IMPERIAL, units("es-US"))
        assertEquals(UnitSystem.METRIC, units("pl"))
    }
}
