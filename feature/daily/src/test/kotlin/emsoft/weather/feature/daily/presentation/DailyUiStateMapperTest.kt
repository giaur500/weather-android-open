package emsoft.weather.feature.daily.presentation

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DailyUiStateMapperTest {
    private val mapper = DailyUiStateMapper()
    private val uiMapper = WeatherUiMapperFactory(
        labels = { WeatherLabels() },
        device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
    ).create(UserSettings())

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val night = SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY)

    private fun map(
        forecast: Forecast?,
        date: String?,
        refresh: RefreshUi = RefreshUi(),
        nightHint: Boolean? = null,
    ) = mapper.map(
        ForecastSnapshot(ForecastState.Available(SampleLocations.augustow, forecast, forecast?.hours.orEmpty()), uiMapper, refresh),
        date,
        nightHint,
    )

    @Test
    fun `states without data`() {
        assertEquals(
            DailyUiState.Missing(isNight = true),
            mapper.map(ForecastSnapshot(ForecastState.NoLocation, uiMapper, RefreshUi()), null, nightHint = true),
        )
        assertEquals(DailyUiState.Loading(isNight = false), map(null, null, nightHint = false))
        assertEquals(
            DailyUiState.Error(ErrorKind.SERVER, isRefreshing = false, isNight = null),
            map(null, null, RefreshUi(failure = ErrorKind.SERVER)),
        )
        // prognoza bez dni nie ma czego pokazać na tym ekranie
        assertEquals(DailyUiState.Loading(), map(night.copy(days = emptyList()), null))
    }

    @Test
    fun `chosen day shows its date temperatures and conditions`() {
        val state = assertIs<DailyUiState.Content>(map(night, "2026-11-20"))

        assertEquals("Augustów", state.locationName)
        assertEquals("21:20", state.asOf)
        assertTrue(state.isNight)
        assertEquals(15, state.days.size)
        with(state.selected) {
            assertEquals("2026-11-20", id)
            assertEquals("20 listopada", date)
            // piąty dzień przykładowej prognozy: maksimum 10°, minimum 4,5°
            assertEquals("10°", high)
            assertEquals("5°", low)
            assertEquals(WeatherGlyph.CLOUDY, glyph)
            assertEquals("Pochmurno", condition)
        }
    }

    @Test
    fun `hours of a later day start at midnight and open in the morning`() {
        val selected = assertIs<DailyUiState.Content>(map(night, "2026-11-20")).selected

        assertEquals(24, selected.hours.size)
        assertEquals("00:00", selected.hours.first().time)
        assertEquals(6, selected.hoursStartIndex)
        assertEquals("06:00", selected.hours[selected.hoursStartIndex].time)
    }

    @Test
    fun `today shows the coming day starting from now`() {
        val selected = assertIs<DailyUiState.Content>(map(night, "2026-11-16")).selected

        assertEquals("16 listopada", selected.date)
        assertEquals("Now", selected.hours.first().time)
        assertEquals(25, selected.hours.size)
        assertEquals(0, selected.hoursStartIndex)
    }

    @Test
    fun `unknown or missing date falls back to today`() {
        assertEquals("2026-11-16", assertIs<DailyUiState.Content>(map(night, null)).selected.id)
        assertEquals("2026-11-16", assertIs<DailyUiState.Content>(map(night, "2027-01-01")).selected.id)
    }

    @Test
    fun `every day given by the service can be chosen`() {
        val last = assertIs<DailyUiState.Content>(map(night, "2026-11-30"))

        assertEquals("2026-11-30", last.selected.id)
        assertEquals("30 listopada", last.selected.date)
        assertEquals("2026-11-30", last.days.last().id)
        // prognoza godzinowa na 15 dni obejmuje także ostatni z nich
        assertEquals(24, last.selected.hours.size)
    }

    @Test
    fun `day beyond the hourly forecast has no hours and keeps the daily data`() {
        val state = assertIs<DailyUiState.Content>(map(night.copy(hours = night.hours.take(48)), "2026-11-25"))

        assertEquals("25 listopada", state.selected.date)
        assertTrue(state.selected.hours.isEmpty())
        assertEquals(0, state.selected.hoursStartIndex)
        assertEquals("15", state.selected.tiles.wind?.speed?.value)
        assertEquals("1", state.selected.tiles.uv?.index)
        assertEquals("88%", state.selected.tiles.humidity?.percent)
        assertEquals(15, state.days.size)
    }

    @Test
    fun `tiles describe the chosen day`() {
        val tiles = assertIs<DailyUiState.Content>(map(night, "2026-11-18")).selected.tiles

        assertEquals("17", tiles.wind?.speed?.value)
        assertEquals("06:57", tiles.sun?.sunrise)
        assertNull(tiles.sun?.progress)
        assertNull(tiles.pressure)
        assertNull(tiles.humidity?.dewPoint)
    }

    @Test
    fun `without hourly data the day still has its summary`() {
        val state = assertIs<DailyUiState.Content>(map(night.copy(hours = emptyList()), "2026-11-20", RefreshUi(isRefreshing = true)))

        assertTrue(state.selected.hours.isEmpty())
        // wiatr z prognozy dziennej (piąty dzień przykładowych danych), bo godzin jeszcze nie ma
        assertEquals("14", state.selected.tiles.wind?.speed?.value)
        assertTrue(state.isRefreshing)
    }

    @Test
    fun `refresh failure with data is a one-time message`() {
        val state = map(night, null, RefreshUi(failure = ErrorKind.NO_CONNECTION, pendingMessage = ErrorKind.NO_CONNECTION))

        assertEquals(ErrorKind.NO_CONNECTION, assertIs<DailyUiState.Content>(state).refreshError)
    }
}
