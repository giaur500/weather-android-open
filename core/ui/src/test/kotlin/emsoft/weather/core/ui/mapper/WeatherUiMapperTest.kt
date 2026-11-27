package emsoft.weather.core.ui.mapper

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.model.Wind
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.ui.TestFormat
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.Measure
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricExtraKind
import emsoft.weather.core.ui.model.MetricExtraUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.MetricSummaryUi
import emsoft.weather.core.ui.model.PrecipKind
import emsoft.weather.core.ui.model.PrecipTileUi
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.core.ui.model.SunTileUi
import emsoft.weather.core.ui.model.UvTileUi
import emsoft.weather.core.ui.model.VisibilityTileUi
import emsoft.weather.core.ui.model.WindTileUi
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mapowanie na danych przykładowych: pochmurny poniedziałkowy wieczór 16 listopada, jak na makiecie. */
class WeatherUiMapperTest {
    private val mapper = WeatherUiMapper(TestFormat.formatter())

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val night = SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY)
    private val day = SampleForecasts.forecast()

    @Test
    fun `hourly strip starts with the observation and continues with the forecast`() {
        val hours = mapper.nowAndHours(night)

        assertEquals(25, hours.size)
        with(hours[0]) {
            assertEquals(WeatherUiMapper.NOW_ID, id)
            assertEquals("Teraz", time)
            assertEquals("5°", temperature)
            assertEquals(WeatherGlyph.CLOUDY, glyph)
            assertEquals("Pochmurno", condition)
            assertEquals("${night.hours.first().precipChance}%", precipChance)
        }
        assertEquals(listOf("22:00", "23:00", "00:00"), hours.drop(1).take(3).map { it.time })
        assertEquals(hours.size, hours.map { it.id }.distinct().size)
    }

    @Test
    fun `details strip shows every quarter first and then full hours`() {
        // Obserwacja 21:20 → kwadranse 21:30 … 04:15 (28), dalej pełne godziny od 05:00.
        val timeline = BuildHourlyTimelineUseCase()(night.quarters, night.hours)

        val strip = mapper.nowAndTimeline(night, timeline)

        assertEquals("Teraz", strip.first().time)
        val quarters = strip.drop(1).take(night.quarters.size)
        assertEquals(night.quarters.map { it.time.toString() }, quarters.map { it.id })
        assertEquals(listOf("21:30", "21:45", "22:00", "22:15"), quarters.take(4).map { it.time })
        val hours = strip.drop(1 + night.quarters.size)
        assertEquals("05:00", hours.first().time)
        assertTrue(hours.all { it.time.endsWith(":00") })
        // horyzont jak dawniej: doba od pierwszego wpisu
        assertEquals("21:00", hours.last().time)
        assertEquals(strip.size, strip.map { it.id }.distinct().size)
    }

    @Test
    fun `details strip without quarters shows the hours as before`() {
        assertEquals(mapper.nowAndHours(night), mapper.nowAndTimeline(night, night.hours))
        assertEquals(mapper.nowAndHours(night), mapper.nowAndTimeline(night, emptyList()))
    }

    @Test
    fun `twelve hour clock shows minutes only for the quarters`() {
        val american = WeatherUiMapper(TestFormat.formatter(locale = TestFormat.american, is24Hour = false))
        val timeline = BuildHourlyTimelineUseCase()(night.quarters, night.hours)

        val labels = american.nowAndTimeline(night, timeline).drop(1).map { it.time }

        assertEquals(listOf("9:30 PM", "9:45 PM", "10 PM", "10:15 PM"), labels.take(4))
        assertEquals("5 AM", labels[night.quarters.size])
    }

    @Test
    fun `zero chance of precipitation leaves the field empty`() {
        val dry = night.copy(hours = night.hours.map { it.copy(precipChance = 0) })

        assertTrue(mapper.nowAndHours(dry).all { it.precipChance == null })
    }

    @Test
    fun `strip without an observation has only the forecast hours`() {
        val hours = mapper.nowAndHours(night.copy(current = null), count = 5)

        assertEquals(listOf("22:00", "23:00", "00:00", "01:00", "02:00"), hours.map { it.time })
    }

    @Test
    fun `all days given by the service are shown and named from today`() {
        val days = mapper.days(night)

        assertEquals(15, days.size)
        with(days[0]) {
            assertEquals("2026-11-16", id)
            assertEquals("Dziś", dayName)
            assertEquals("16.11", date)
            assertEquals(WeatherGlyph.CLOUDY, glyph)
            assertEquals("20%", precipChance)
        }
        assertEquals(
            listOf("Wt.", "Śr.", "Czw.", "Pt.", "Sob.", "Niedz.", "Pon.", "Wt.", "Śr.", "Czw.", "Pt.", "Sob.", "Niedz.", "Pon."),
            days.drop(1).map { it.dayName },
        )
        assertEquals("30.11", days.last().date)
    }

    @Test
    fun `evening has no high for today, like weather com`() {
        // Wieczorem serwis nie podaje już prognozowanego maksimum dnia bieżącego; maksimum doby
        // kalendarzowej (6°) dotyczy minionych godzin i nie jest pokazywane.
        assertNull(night.days.first().tempMax)
        assertEquals(6.0, night.days.first().calendarDayTempMax)

        val today = mapper.days(night).first()

        assertEquals("—", today.high)
        assertEquals("3°", today.low)
        assertEquals("—" to "3°", mapper.highLow(night.days.first()))
    }

    @Test
    fun `high and low are the day part and the following night, not the calendar day`() {
        // Rano po mroźnej nocy (18.11.2026, Białystok): doba kalendarzowa 9°/0°, dzień + następna noc 9°/6°.
        val morning = night.days.first().copy(tempMax = 9.0, tempMin = 6.0, calendarDayTempMax = 9.0, calendarDayTempMin = 0.0)

        val day = mapper.day(morning, today = morning.date)

        assertEquals("9°", day.high)
        assertEquals("6°", day.low)
        assertEquals("9°" to "6°", mapper.highLow(morning))
        assertNull(mapper.highLow(morning.copy(tempMax = null, tempMin = null)))
    }

    @Test
    fun `after midnight the day that the service still lists first is skipped`() {
        // Tuż po północy serwis zaczyna prognozę dzienną od doby poprzedniej, bo trwa jej noc.
        val yesterday = night.days.first().copy(
            date = evening.toLocalDate().minusDays(1),
            calendarDayTempMax = 30.0,
            calendarDayTempMin = 19.0,
            precipAmount = 9.0,
            snowAmount = 0.0,
        )
        val afterMidnight = night.copy(days = listOf(yesterday) + night.days)

        val days = mapper.days(afterMidnight)

        assertEquals("2026-11-16", days.first().id)
        assertEquals("Dziś", days.first().dayName)
        // Maksimum dnia bieżącego wieczorem: brak (a nie 30° z doby wczorajszej).
        assertEquals("—", days.first().high)
        assertEquals(15, days.size)
        assertEquals(night.days.first(), mapper.todayForecast(afterMidnight))
        // suma opadu doby też pochodzi z dnia bieżącego, nie z wczorajszego
        assertEquals(PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW), mapper.currentTiles(afterMidnight).precipitation)
    }

    @Test
    fun `days are kept as they are when the observation is missing or ahead of them`() {
        assertEquals(night.days, mapper.upcomingDays(night.copy(current = null)))
        val late = night.copy(current = night.current?.copy(observedAt = evening.plusDays(40)))
        assertEquals(night.days, mapper.upcomingDays(late))
    }

    @Test
    fun `current tiles of a cloudy night`() {
        val tiles = mapper.currentTiles(night)

        assertEquals(PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW), tiles.precipitation)
        assertEquals(WindTileUi(Measure("14", "km/godz."), from = "płd.", arrowRotation = 0f), tiles.wind)
        assertEquals(SunTileUi(sunrise = "06:57", sunset = "17:28", progress = null), tiles.sun)
        assertEquals(UvTileUi(index = "0", description = "Niski", level = 0), tiles.uv)
        assertEquals(VisibilityTileUi(Measure("16", "km")), tiles.visibility)
        with(assertNotNull(tiles.airQuality)) {
            // skala EAQI: poziom 2 z 6 — znacznik na środku drugiego odcinka
            assertEquals("Przeciętna", caption)
            assertEquals(1.5f / 6f, position, 1e-4f)
        }
        with(assertNotNull(tiles.humidity)) {
            assertEquals("88%", percent)
            assertEquals(0.88f, fraction, 1e-6f)
            assertEquals("4°", dewPoint)
        }
        with(assertNotNull(tiles.pressure)) {
            assertEquals(Measure("1002", "hPa"), value)
            assertEquals(0.52f, fraction, 1e-4f)
        }
        assertFalse(tiles.isEmpty)
    }

    @Test
    fun `sun marker moves between sunrise and sunset`() {
        // 13:31:30 między 06:57 a 17:28
        val progress = assertNotNull(mapper.currentTiles(day).sun?.progress)

        assertEquals(23_670f / 37_860f, progress, 1e-4f)
    }

    @Test
    fun `wind arrow points where the wind blows to`() {
        fun rotation(from: Int?) = mapper.currentTiles(
            day.copy(current = day.current?.copy(wind = Wind(10.0, null, "x", from))),
        ).wind?.arrowRotation

        // wiatr południowy wieje z południa na północ — grot wskazuje północ
        assertEquals(0f, rotation(180))
        assertEquals(180f, rotation(0))
        assertEquals(90f, rotation(270))
        assertEquals(45f, rotation(225))
        assertEquals(350f, rotation(170))
        assertNull(rotation(null))
    }

    @Test
    fun `rain is shown when there is no snow`() {
        val rainy = day.copy(days = day.days.mapIndexed { i, d -> if (i == 0) d.copy(precipAmount = 3.9, snowAmount = 0.0) else d })

        assertEquals(PrecipTileUi(Measure("3,9", "mm"), PrecipKind.RAIN), mapper.currentTiles(rainy).precipitation)
    }

    @Test
    fun `tiles disappear when the data is missing`() {
        val bare = night.copy(current = null, days = emptyList(), airQuality = null)

        assertTrue(mapper.currentTiles(bare).isEmpty)
    }

    @Test
    fun `air quality falls back to names and positions of the category`() {
        fun tile(airQuality: AirQuality) = mapper.currentTiles(night.copy(airQuality = airQuality)).airQuality

        with(assertNotNull(tile(AirQuality(index = null, category = null, categoryIndex = 3, primaryPollutant = null)))) {
            assertEquals("Umiarkowana", caption)
            assertEquals(2.5f / 6f, position, 1e-4f)
        }
        // w EAQI indeks jest poziomem
        assertEquals("Dobra", tile(AirQuality(index = 1, category = " ", categoryIndex = null, primaryPollutant = null))?.caption)
        assertNull(tile(AirQuality(index = null, category = "Dobra", categoryIndex = null, primaryPollutant = null)))
    }

    @Test
    fun `day tiles describe the chosen day`() {
        val wednesday = night.days[2]

        val tiles = mapper.dayTiles(night, wednesday)

        assertEquals(PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW), tiles.precipitation)
        // najsilniejszy wiatr z godzin tej doby, nie średnia z prognozy dziennej
        assertEquals(Measure("17", "km/godz."), tiles.wind?.speed)
        assertEquals(SunTileUi(sunrise = "06:57", sunset = "17:28", progress = null), tiles.sun)
        assertEquals(UvTileUi(index = "1", description = "Niski", level = 0), tiles.uv)
        assertEquals("88%", tiles.humidity?.percent)
        assertNull(tiles.humidity?.dewPoint)
        assertNull(tiles.airQuality)
        assertNull(tiles.visibility)
        assertNull(tiles.pressure)
    }

    @Test
    fun `day tiles fall back to the daily forecast without hours`() {
        val withoutHours = night.copy(hours = emptyList())

        val tiles = mapper.dayTiles(withoutHours, withoutHours.days[2])

        assertEquals(Measure("16", "km/godz."), tiles.wind?.speed)
        assertEquals("1", tiles.uv?.index)
    }

    @Test
    fun `days beyond the hourly forecast keep what the daily forecast knows`() {
        // Prognoza godzinowa na dwie doby, dzienna na piętnaście.
        val shortHours = night.copy(hours = night.hours.take(48))
        val later = shortHours.days[9]

        assertTrue(mapper.hoursOfDay(shortHours, later.date).isEmpty())
        assertNull(mapper.metricDetails(shortHours, MetricKind.WIND, later.date))
        val tiles = mapper.dayTiles(shortHours, later)
        assertEquals(Measure("15", "km/godz."), tiles.wind?.speed)
        assertEquals("płd.", tiles.wind?.from)
        assertEquals(UvTileUi(index = "1", description = "Niski", level = 0), tiles.uv)
        assertEquals("88%", tiles.humidity?.percent)
        assertEquals(PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW), tiles.precipitation)
        assertEquals("06:57", tiles.sun?.sunrise)
        // dni objęte prognozą godzinową nadal z niej korzystają
        assertEquals(24, mapper.hoursOfDay(shortHours, shortHours.days[1].date).size)
        assertEquals(15, mapper.days(shortHours).size)
    }

    @Test
    fun `sun marker appears on the tile of today only`() {
        assertNotNull(mapper.dayTiles(day, day.days[0]).sun?.progress)
        assertNull(mapper.dayTiles(day, day.days[1]).sun?.progress)
    }

    @Test
    fun `sun details of today join the tile times with dawn and dusk`() {
        // przykładowe dane: wschód 06:57, zachód 17:28, świt i zmierzch pół godziny dalej
        assertEquals(
            SunDetailsUi(
                dawn = "06:26",
                sunrise = "06:57",
                sunset = "17:28",
                dusk = "17:59",
                position = null,
                // bez danych astronomicznych o górowaniu: środek między wschodem a zachodem
                solarNoon = "12:12",
                dayLength = "10 godz. 31 min",
                nightLength = "13 godz. 29 min",
            ),
            mapper.sunDetails(night, date = null)?.copy(position = null, belowHorizon = false),
        )
        assertEquals(mapper.sunDetails(night, date = null), mapper.sunDetails(night, evening.toLocalDate()))
        // te same godziny wschodu i zachodu co na kafelku
        val tile = assertNotNull(mapper.currentTiles(night).sun)
        assertEquals(tile.sunrise to tile.sunset, mapper.sunDetails(night, null)?.let { it.sunrise to it.sunset })
    }

    @Test
    fun `sun marker stands where the sun is today, by day above and by night below the horizon`() {
        // Dzień (13:31:30): łuk nad horyzontem, jak dawny postęp między wschodem a zachodem.
        val noon = assertNotNull(mapper.sunDetails(day, date = null))
        assertEquals(0.25f + 0.5f * 23_670f / 37_860f, assertNotNull(noon.position), 1e-4f)
        assertFalse(noon.belowHorizon)
        // Wieczór (21:20): prawe zbocze pod horyzontem, między zachodem (17:28) a północą.
        val evening = assertNotNull(mapper.sunDetails(night, date = null))
        assertEquals(0.75f + 0.25f * 232f / 392f, assertNotNull(evening.position), 1e-4f)
        assertTrue(evening.belowHorizon)
        // Inny dzień: bez znacznika.
        assertNull(mapper.sunDetails(day, day.days[2].date)?.position)
    }

    @Test
    fun `before sunrise the marker is on the left slope`() {
        val dawn = OffsetDateTime.parse("2026-11-16T03:28:30+01:00")
        val early = SampleForecasts.forecast(observedAt = dawn, profile = SampleProfile.CLOUDY)

        val details = assertNotNull(mapper.sunDetails(early, date = null))

        // 03:28:30 to połowa drogi od północy do wschodu (06:57).
        assertEquals(0.125f, assertNotNull(details.position), 1e-3f)
        assertTrue(details.belowHorizon)
    }

    @Test
    fun `sun angle is computed from the coordinates of the place`() {
        val augustow = Geocode(53.843, 22.982)

        // Augustów 15.09.2026 13:31:30 — ok. 37°; 16.11.2026 21:20 — ok. 49° pod horyzontem.
        assertEquals("37°", mapper.sunDetails(day, date = null, geocode = augustow)?.elevation)
        assertEquals("-49°", mapper.sunDetails(night, date = null, geocode = augustow)?.elevation)
        // Kąt w południe słoneczne liczony jest zarówno dla dnia bieżącego, jak i dla innych dni.
        assertEquals("39°", mapper.sunDetails(day, date = null, geocode = augustow)?.solarNoonElevation)
        assertEquals("16°", mapper.sunDetails(night, date = null, geocode = augustow)?.solarNoonElevation)
        assertEquals("38°", mapper.sunDetails(day, day.days[2].date, augustow)?.solarNoonElevation)
        // Bez współrzędnych znacznik jest, ale bez kątów; inny dzień — bez znacznika i bieżącego kąta.
        assertNull(mapper.sunDetails(day, date = null)?.elevation)
        assertNull(mapper.sunDetails(day, date = null)?.solarNoonElevation)
        assertNull(mapper.sunDetails(day, day.days[2].date, augustow)?.elevation)
    }

    @Test
    fun `just after sunrise the angle is zero, not below the horizon`() {
        // Tuż po wschodzie serwisu środek tarczy bywa jeszcze ułamek stopnia pod horyzontem.
        val justRisen = OffsetDateTime.parse("2026-11-16T06:57:30+01:00")
        val forecast = SampleForecasts.forecast(observedAt = justRisen, profile = SampleProfile.CLOUDY)

        val details = assertNotNull(mapper.sunDetails(forecast, date = null, geocode = Geocode(53.843, 22.982)))

        assertFalse(details.belowHorizon)
        assertEquals("0°", details.elevation)
    }

    @Test
    fun `sun details of another day come from that day`() {
        val friday = night.copy(
            days = night.days.map { d ->
                if (d.date == LocalDate.parse("2026-11-20")) {
                    d.copy(sun = d.sun.copy(sunrise = OffsetDateTime.parse("2026-11-20T07:04:10+01:00")))
                } else {
                    d
                }
            },
        )

        val details = assertNotNull(mapper.sunDetails(friday, LocalDate.parse("2026-11-20")))

        assertEquals("07:04", details.sunrise)
        assertEquals("06:26", details.dawn)
        assertNull(details.position)
    }

    @Test
    fun `only the times that the service gave are shown`() {
        val withoutTwilight = night.copy(twilights = emptyList())
        assertEquals(
            SunDetailsUi(
                dawn = null,
                sunrise = "06:57",
                sunset = "17:28",
                dusk = null,
                position = null,
                solarNoon = "12:12",
                dayLength = "10 godz. 31 min",
                nightLength = "13 godz. 29 min",
            ),
            mapper.sunDetails(withoutTwilight, date = null)?.copy(position = null, belowHorizon = false),
        )

        // noc polarna: słońce nie wschodzi, ale świt i zmierzch są
        val noSun = emsoft.weather.core.domain.model.SunTimes(sunrise = null, sunset = null)
        val polarNight = night.copy(
            current = night.current?.copy(sun = noSun),
            days = night.days.map { it.copy(sun = noSun) },
        )
        // bez wschodu i zachodu nie ma też południa ani długości dnia i nocy
        assertEquals(
            SunDetailsUi(dawn = "06:26", sunrise = null, sunset = null, dusk = "17:59", position = null),
            mapper.sunDetails(polarNight, date = null),
        )
        assertNull(mapper.sunDetails(polarNight.copy(twilights = emptyList()), date = null))
        assertNull(mapper.sunDetails(night, LocalDate.parse("2027-01-01")))
    }

    @Test
    fun `solar noon comes from the astronomical data when there is one`() {
        val withNoon = night.copy(
            twilights = night.twilights.map { it.copy(solarNoon = it.date.atTime(11, 14, 38).atOffset(evening.offset)) },
        )

        val details = assertNotNull(mapper.sunDetails(withNoon, date = null, geocode = Geocode(53.843, 22.982)))
        assertEquals("11:14", details.solarNoon)
        assertEquals("17°", details.solarNoonElevation)
    }

    @Test
    fun `night lasts until the next sunrise and without it fills the rest of the day`() {
        val later = night.days.map { d ->
            if (d.date == LocalDate.parse("2026-11-17")) {
                d.copy(sun = d.sun.copy(sunrise = OffsetDateTime.parse("2026-11-17T07:00:00+01:00")))
            } else {
                d
            }
        }
        assertEquals("13 godz. 32 min", mapper.sunDetails(night.copy(days = later), date = null)?.nightLength)

        // ostatni dzień prognozy nie ma następnego wschodu: noc to reszta doby
        val last = night.days.last()
        assertEquals("13 godz. 29 min", mapper.sunDetails(night, last.date)?.nightLength)
    }

    @Test
    fun `day length counts real time across the change of clocks`() {
        // 25.10.2026 o 03:00 zegary cofają się do 02:00 — wschód w CEST, zachód w CET.
        val change = LocalDate.parse("2026-10-25")
        val sunrise = OffsetDateTime.parse("2026-10-25T06:30:00+02:00")
        val sunset = OffsetDateTime.parse("2026-10-25T16:30:00+01:00")
        val forecast = night.copy(
            current = null,
            days = listOf(night.days.first().copy(date = change, sun = SunTimes(sunrise, sunset))),
            twilights = emptyList(),
        )

        val details = assertNotNull(mapper.sunDetails(forecast, change))

        assertEquals("11 godz. 0 min", details.dayLength)
        assertEquals("13 godz. 0 min", details.nightLength)
    }

    @Test
    fun `wind of today starts with the observation and points the arrow at the strongest wind`() {
        val details = assertNotNull(mapper.metricDetails(night, MetricKind.WIND, date = null))

        assertEquals(25, details.hours.size)
        with(details.hours.first()) {
            assertEquals(WeatherUiMapper.NOW_ID, id)
            assertEquals("Teraz", time)
            assertEquals("14", value)
        }
        assertEquals("22:00", details.hours[1].time)
        assertEquals("21:00", details.hours.last().time)
        assertEquals(
            MetricSummaryUi(MetricCaption.TODAY_HIGHEST, date = null, value = Measure("17", "km/godz.")),
            details.summary,
        )
        assertTrue(details.hours.all { it.label == "płd." })
        assertEquals(1f, details.hours.maxOf { it.level })
        assertEquals(0f, details.hours.minOf { it.level })
        // Strzałka tylko w pierwszej kolumnie najsilniejszego wiatru; wiatr z południa wieje na północ (0°).
        val arrows = details.hours.filter { it.arrowRotation != null }
        val strongest = details.hours.first { it.value == "17" }
        assertEquals(listOf(strongest.time to 0f), arrows.map { it.time to it.arrowRotation })
        assertFalse(details.hoursSeparate)
    }

    @Test
    fun `gusts appear only when the service gives them`() {
        assertTrue(assertNotNull(mapper.metricDetails(night, MetricKind.WIND, null)).hours.all { it.secondary == null })

        val stormy = night.copy(
            hours = night.hours.mapIndexed { index, hour ->
                if (index == 3) hour.copy(wind = hour.wind.copy(gust = 34.0)) else hour
            },
        )
        val details = assertNotNull(mapper.metricDetails(stormy, MetricKind.WIND, null))

        assertEquals(listOf(MetricExtraUi(MetricExtraKind.GUSTS_UP_TO, "34 km/godz.")), details.summary?.extras)
        assertEquals(listOf("34"), details.hours.mapNotNull { it.secondary })
    }

    @Test
    fun `another day covers its hours from midnight under a dated caption`() {
        val friday = LocalDate.parse("2026-11-20")

        val details = assertNotNull(mapper.metricDetails(night, MetricKind.WIND, friday))

        assertEquals(24, details.hours.size)
        assertEquals("00:00", details.hours.first().time)
        assertEquals("23:00", details.hours.last().time)
        assertTrue(details.hours.none { it.id == WeatherUiMapper.NOW_ID })
        assertEquals(MetricCaption.DAY_HIGHEST, details.summary?.caption)
        assertEquals("pt., 20 lis", details.summary?.date)
    }

    @Test
    fun `today behaves like no date at all`() {
        assertEquals(
            mapper.metricDetails(night, MetricKind.PRESSURE, date = null),
            mapper.metricDetails(night, MetricKind.PRESSURE, evening.toLocalDate()),
        )
    }

    @Test
    fun `precipitation totals the day like the tile and adds what fell in the last day`() {
        val details = assertNotNull(mapper.metricDetails(night, MetricKind.PRECIPITATION, date = null))
        val summary = assertNotNull(details.summary)

        assertEquals(MetricCaption.TODAY_TOTAL, summary.caption)
        assertEquals(mapper.currentTiles(night).precipitation?.amount, summary.value)
        // Obserwacja: śnieg z ostatniej doby.
        assertEquals(listOf(MetricExtraUi(MetricExtraKind.PRECIP_LAST_24H, "<0,1 cm")), summary.extras)
        with(details.hours.first()) {
            assertEquals("Teraz", time)
            assertEquals("0", value)
            assertEquals("${night.nextHour?.precipChance}%", label)
            assertEquals(WeatherGlyph.CLOUDY, glyph)
        }
        assertTrue(details.hours.all { it.level == 0f && it.value == "0" && it.glyph != null })
        assertEquals("${night.hours.first().precipChance}%", details.hours[1].label)
    }

    @Test
    fun `precipitation of another day is its own total without the measured amount`() {
        val friday = LocalDate.parse("2026-11-20")

        val summary = assertNotNull(mapper.metricDetails(night, MetricKind.PRECIPITATION, friday)?.summary)

        assertEquals(MetricCaption.DAY_TOTAL, summary.caption)
        assertEquals("pt., 20 lis", summary.date)
        assertTrue(summary.extras.isEmpty())
    }

    @Test
    fun `uv shows the highest index with its description and colour category`() {
        val details = assertNotNull(mapper.metricDetails(night, MetricKind.UV, date = null))

        assertEquals(
            MetricSummaryUi(MetricCaption.TODAY_HIGHEST, null, Measure("1", ""), description = "Niski"),
            details.summary,
        )
        assertTrue(details.hours.all { it.uvLevel == 0 && it.glyph != null && it.label == null })
    }

    @Test
    fun `humidity averages the hours and shows the dew point`() {
        val details = assertNotNull(mapper.metricDetails(night, MetricKind.HUMIDITY, date = null))
        val summary = assertNotNull(details.summary)

        assertEquals(MetricCaption.TODAY_AVERAGE, summary.caption)
        assertTrue(summary.value.value.endsWith("%"))
        assertEquals(listOf(MetricExtraUi(MetricExtraKind.DEW_POINT_NOW, "4°")), summary.extras)
        with(details.hours.first()) {
            assertEquals("88%", value)
            // Kapsuła wypełniona do samej wilgotności, nie względem pozostałych godzin.
            assertEquals(0.88f, level, 1e-4f)
            assertEquals("4°", secondary)
        }
        assertTrue(details.hours.all { it.value.endsWith("%") && it.label == null })
    }

    @Test
    fun `visibility and pressure show current conditions with the hours in a separate card`() {
        val visibility = assertNotNull(mapper.metricDetails(night, MetricKind.VISIBILITY, date = null))
        val pressure = assertNotNull(mapper.metricDetails(night, MetricKind.PRESSURE, date = null))

        assertEquals(MetricSummaryUi(MetricCaption.CURRENT, null, Measure("16", "km"), fraction = 1f), visibility.summary)
        assertTrue(visibility.hoursSeparate)
        // Płaska seria: średnie znaczniki.
        assertTrue(visibility.hours.all { it.level == 0.5f && it.label == null && it.value == "16" })
        assertEquals(MetricSummaryUi(MetricCaption.CURRENT, null, Measure("1002", "hPa"), fraction = 0.52f), pressure.summary)
        assertTrue(pressure.hoursSeparate)
        assertEquals("1002", pressure.hours.first().value)
    }

    @Test
    fun `visibility and pressure of another day come from its hours`() {
        val friday = LocalDate.parse("2026-11-20")

        val visibility = assertNotNull(mapper.metricDetails(night, MetricKind.VISIBILITY, friday)?.summary)
        val pressure = assertNotNull(mapper.metricDetails(night, MetricKind.PRESSURE, friday)?.summary)

        assertEquals(MetricCaption.DAY_LOWEST, visibility.caption)
        assertEquals("pt., 20 lis", visibility.date)
        assertEquals(MetricCaption.DAY_AVERAGE, pressure.caption)
        assertEquals(Measure("1002", "hPa"), pressure.value)
    }

    @Test
    fun `there are no details without data`() {
        val calm = night.copy(hours = night.hours.map { it.copy(wind = it.wind.copy(speed = null)) })

        assertNull(mapper.metricDetails(calm, MetricKind.WIND, date = null))
        assertNull(mapper.metricDetails(night, MetricKind.WIND, LocalDate.parse("2027-01-01")))
    }

    @Test
    fun `hours of a day`() {
        assertEquals(listOf("22:00", "23:00"), mapper.hoursOfDay(night, evening.toLocalDate()).map { it.time })
        assertEquals(24, mapper.hoursOfDay(night, LocalDate.parse("2026-11-20")).size)
    }

    @Test
    fun `night is taken from the observation and otherwise from the sun`() {
        assertTrue(mapper.isNight(night))
        assertFalse(mapper.isNight(day))

        fun unmarked(forecast: emsoft.weather.core.domain.model.Forecast) =
            forecast.copy(current = forecast.current?.copy(dayOrNight = null))
        assertTrue(mapper.isNight(unmarked(night)))
        assertFalse(mapper.isNight(unmarked(day)))

        assertEquals(night.hours.first().dayOrNight == DayOrNight.NIGHT, mapper.isNight(night.copy(current = null)))
    }

    @Test
    fun `sky and today`() {
        assertEquals(SkyScene.CLOUDY, mapper.sky(night))
        assertEquals(SkyScene.PARTLY_CLOUDY, mapper.sky(day))
        assertEquals(evening.toLocalDate(), mapper.today(night))
        assertEquals(night.days.first().date, mapper.today(night.copy(current = null)))
    }

    @Test
    fun `state time is the time of the observation given by the service`() {
        // obserwacja z 21:20; dane pobrano dwie minuty później, ale to nie ta godzina jest na ekranie
        assertEquals("21:20", mapper.asOf(night))
        assertEquals("13:31", mapper.asOf(day))
    }

    @Test
    fun `state time is in the time of the forecast place`() {
        val ojmiakon = SampleForecasts.forecast(observedAt = OffsetDateTime.parse("2026-11-17T08:49:16+10:00"))

        assertEquals("08:49", mapper.asOf(ojmiakon))
    }

    @Test
    fun `without an observation there is no state time`() {
        assertNull(mapper.asOf(night.copy(current = null)))
        assertNull(mapper.asOf(night.copy(current = night.current?.copy(observedAt = null))))
    }

    @Test
    fun `scales of the uv index and air quality`() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3, 4), listOf(0, 2, 3, 5, 6, 7, 8, 10, 11).map(WeatherUiMapper::uvLevel))
        // EAQI: środek odcinka każdego z sześciu poziomów, poza skalą — skrajne poziomy
        assertEquals(
            listOf(1f, 3f, 5f, 7f, 9f, 11f).map { it / 12f },
            (1..6).map(WeatherUiMapper::airQualityPosition),
        )
        assertEquals(1f / 12f, WeatherUiMapper.airQualityPosition(0))
        assertEquals(11f / 12f, WeatherUiMapper.airQualityPosition(9))
    }

    @Test
    fun `factory picks units from the settings and otherwise from the region`() {
        fun units(tag: String, chosen: UnitSystem?) = WeatherUiMapperFactory(
            labels = { TestFormat.polishLabels },
            device = { DeviceFormat(java.util.Locale.forLanguageTag(tag), is24Hour = true) },
        ).create(UserSettings(unitSystem = chosen)).format.units

        assertEquals(UnitSystem.METRIC, units("pl-PL", null))
        assertEquals(UnitSystem.IMPERIAL, units("en-US", null))
        assertEquals(UnitSystem.IMPERIAL, units("pl-PL", UnitSystem.IMPERIAL))
        assertEquals(UnitSystem.METRIC, units("en-US", UnitSystem.METRIC))
    }

    @Test
    fun `factory reuses cached mapper until device format or units change`() {
        var labelLoads = 0
        var device = DeviceFormat(java.util.Locale.forLanguageTag("pl-PL"), is24Hour = true)
        val factory = WeatherUiMapperFactory(
            labels = {
                labelLoads++
                TestFormat.polishLabels
            },
            device = { device },
        )

        val first = factory.create(UserSettings(unitSystem = null))
        val second = factory.create(UserSettings(unitSystem = UnitSystem.METRIC))
        assertEquals(1, labelLoads)
        assertTrue(first === second)

        val imperial = factory.create(UserSettings(unitSystem = UnitSystem.IMPERIAL))
        assertEquals(2, labelLoads)
        assertTrue(imperial !== first)

        device = DeviceFormat(java.util.Locale.forLanguageTag("pl-PL"), is24Hour = false)
        val twelveHour = factory.create(UserSettings(unitSystem = UnitSystem.IMPERIAL))
        assertEquals(3, labelLoads)
        assertTrue(twelveHour !== imperial)
    }

    @Test
    fun `duplicate timestamps and dates produce unique keys for lazy lists`() {
        val duplicated = night.copy(
            hours = listOf(night.hours.first(), night.hours.first()) + night.hours.drop(1),
            days = listOf(night.days.first(), night.days.first()) + night.days.drop(1),
        )

        val hours = mapper.nowAndHours(duplicated)
        val timeline = mapper.nowAndTimeline(duplicated, duplicated.hours)
        val dayHours = mapper.hoursOfDay(duplicated, duplicated.hours.first().time.toLocalDate())
        val days = mapper.days(duplicated)
        val metric = assertNotNull(mapper.metricDetails(duplicated, MetricKind.WIND, date = null))

        assertEquals(hours.size, hours.map { it.id }.distinct().size)
        assertEquals(timeline.size, timeline.map { it.id }.distinct().size)
        assertEquals(dayHours.size, dayHours.map { it.id }.distinct().size)
        assertEquals(days.size, days.map { it.id }.distinct().size)
        assertEquals(metric.hours.size, metric.hours.map { it.id }.distinct().size)
    }

    @Test
    fun `sub-second sunrise to sunset span does not produce NaN progress`() {
        val sunrise = OffsetDateTime.parse("2026-11-16T07:00:00.000+01:00")
        val degenerate = day.copy(
            current = day.current?.copy(
                observedAt = sunrise,
                sun = SunTimes(sunrise = sunrise, sunset = sunrise.plusNanos(500_000_000)),
            ),
        )

        assertNull(mapper.currentTiles(degenerate).sun?.progress)
    }
}
