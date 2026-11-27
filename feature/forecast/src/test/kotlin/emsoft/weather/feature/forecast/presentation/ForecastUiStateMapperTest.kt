package emsoft.weather.feature.forecast.presentation

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.usecase.BuildHourlyTimelineUseCase
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.time.Clock
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ForecastUiStateMapperTest {
    private val mapper = ForecastUiStateMapper(Clock.systemUTC())
    private val uiMapper = WeatherUiMapperFactory(
        labels = { WeatherLabels() },
        device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
    ).create(UserSettings())

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val night = SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY)

    private fun map(
        forecast: Forecast?,
        refresh: RefreshUi = RefreshUi(),
        nightHint: Boolean? = null,
        timeline: List<HourlyEntry> = forecast?.hours.orEmpty(),
        sourceName: String = "Demo",
        sourceUrl: String? = "https://weather.example/53.843,22.982",
        supportsMap: Boolean = true,
    ) = mapper.map(
        snapshot = ForecastSnapshot(ForecastState.Available(SampleLocations.augustow, forecast, timeline), uiMapper, refresh),
        nightHint = nightHint,
        sourceName = sourceName,
        sourceUrl = sourceUrl,
        supportsMap = supportsMap,
    )

    @Test
    fun `hourly card starts with the quarters of an hour`() {
        val timeline = BuildHourlyTimelineUseCase()(night.quarters, night.hours)

        val state = assertIs<ForecastUiState.Content>(map(night, timeline = timeline))

        // Teraz, 28 kwadransów (21:30 … 04:15), potem pełne godziny do końca doby
        assertEquals(listOf("Now", "21:30", "21:45", "22:00"), state.hours.take(4).map { it.time })
        assertEquals("04:15", state.hours[night.quarters.size].time)
        assertEquals("05:00", state.hours[night.quarters.size + 1].time)
        assertEquals("21:00", state.hours.last().time)
        assertEquals(1 + night.quarters.size + 17, state.hours.size)
    }

    @Test
    fun `removed location`() {
        val state = mapper.map(ForecastSnapshot(ForecastState.NoLocation, uiMapper, RefreshUi()), nightHint = true)

        assertEquals(ForecastUiState.Missing(isNight = true), state)
    }

    @Test
    fun `first download keeps the theme of the previous screen`() {
        assertEquals(ForecastUiState.Loading(isNight = true, locationName = "Augustów"), map(null, nightHint = true))
        assertEquals(
            ForecastUiState.Loading(isNight = null, locationName = "Augustów"),
            map(null, RefreshUi(isRefreshing = true)),
        )
    }

    @Test
    fun `failed download without any data`() {
        val state = map(null, RefreshUi(isRefreshing = true, failure = ErrorKind.NO_CONNECTION), nightHint = false)

        assertEquals(
            ForecastUiState.Error("Augustów", ErrorKind.NO_CONNECTION, isRefreshing = true, isNight = false),
            state,
        )
    }

    @Test
    fun `content of a cloudy night`() {
        val state = assertIs<ForecastUiState.Content>(map(night, nightHint = false))

        assertEquals("Augustów", state.locationName)
        assertEquals("21:20", state.asOf)
        // dane rozstrzygają o motywie — wskazówka z poprzedniego ekranu przestaje obowiązywać
        assertTrue(state.isNight)
        assertEquals(SkyScene.CLOUDY, state.sky)
        assertEquals(
            NowUi(condition = "Pochmurno", glyph = WeatherGlyph.CLOUDY, temperature = "5°", feelsLike = "2°", high = "—", low = "3°"),
            state.now,
        )
        assertEquals(25, state.hours.size)
        assertEquals("Now", state.hours.first().time)
        assertEquals(15, state.days.size)
        assertEquals("Today", state.days.first().dayName)
        assertEquals("14", state.tiles.wind?.speed?.value)
        assertEquals("Demo", state.sourceName)
        assertEquals("https://weather.example/53.843,22.982", state.sourceUrl)
        assertFalse(state.isRefreshing)
        assertNull(state.refreshError)
    }

    @Test
    fun `summary from the list is shown while the hours are still downloading`() {
        val state = assertIs<ForecastUiState.Content>(map(night.copy(hours = emptyList()), RefreshUi(isRefreshing = true)))

        assertTrue(state.hours.isEmpty())
        assertEquals(15, state.days.size)
        assertTrue(state.isRefreshing)
    }

    @Test
    fun `refresh failure with data is a one-time message`() {
        val refresh = RefreshUi(failure = ErrorKind.SERVER, pendingMessage = ErrorKind.SERVER)

        assertEquals(ErrorKind.SERVER, assertIs<ForecastUiState.Content>(map(night, refresh)).refreshError)
        assertNull(assertIs<ForecastUiState.Content>(map(night, refresh.copy(pendingMessage = null))).refreshError)
    }

    @Test
    fun `missing observation leaves placeholders instead of failing`() {
        val state = assertIs<ForecastUiState.Content>(map(night.copy(current = null)))

        assertNull(state.asOf)
        assertEquals("—", state.now.temperature)
        assertEquals(WeatherGlyph.UNKNOWN, state.now.glyph)
        assertNull(state.now.feelsLike)
        // Wieczorem maksimum dnia bieżącego może być już niedostępne — zostaje minimum nocy.
        assertEquals("—", state.now.high)
    }
}
