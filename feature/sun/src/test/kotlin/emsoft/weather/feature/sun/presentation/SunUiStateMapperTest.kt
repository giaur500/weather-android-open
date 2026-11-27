package emsoft.weather.feature.sun.presentation

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SunUiStateMapperTest {
    private val mapper = SunUiStateMapper()
    private val uiMapper = WeatherUiMapperFactory(
        labels = { WeatherLabels() },
        device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
    ).create(UserSettings())

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val night = SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY)

    private fun map(
        forecast: Forecast?,
        date: String? = null,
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
            SunUiState.Missing(isNight = true),
            mapper.map(ForecastSnapshot(ForecastState.NoLocation, uiMapper, RefreshUi()), null, nightHint = true),
        )
        assertEquals(SunUiState.Loading(isNight = false), map(null, nightHint = false))
        assertEquals(
            SunUiState.Error(ErrorKind.NO_CONNECTION, isRefreshing = true),
            map(null, refresh = RefreshUi(isRefreshing = true, failure = ErrorKind.NO_CONNECTION)),
        )
    }

    @Test
    fun `today has all times, the day and night length and no date in the header`() {
        val state = assertIs<SunUiState.Content>(map(night))

        assertTrue(state.isNight)
        assertNull(state.date)
        assertEquals(
            SunDetailsUi(
                dawn = "06:26",
                sunrise = "06:57",
                sunset = "17:28",
                dusk = "17:59",
                position = null,
                solarNoon = "12:12",
                solarNoonElevation = "16°",
                dayLength = "10 h 31 min",
                nightLength = "13 h 29 min",
            ),
            state.sun?.copy(position = null, elevation = null, belowHorizon = false),
        )
        // wieczorem słońce pod horyzontem, z kątem liczonym ze współrzędnych Augustowa
        val sun = assertNotNull(state.sun)
        assertTrue(sun.belowHorizon)
        assertEquals("-49°", sun.elevation)
        assertEquals("16°", sun.solarNoonElevation)
        // dzień bieżący podany wprost zachowuje się tak samo
        assertEquals(state, map(night, date = "2026-11-16"))
    }

    @Test
    fun `another day is named in the header`() {
        val state = assertIs<SunUiState.Content>(map(night, date = "2026-11-20"))

        assertEquals("20 listopada", state.date)
        val sun = assertNotNull(state.sun)
        assertEquals("06:57", sun.sunrise)
        assertNull(sun.elevation)
        assertEquals("15°", sun.solarNoonElevation)
    }

    @Test
    fun `unreadable date means today and a day without data has nothing to show`() {
        assertEquals(map(night), map(night, date = "piątek"))
        val beyond = assertIs<SunUiState.Content>(map(night, date = "2027-01-01"))
        assertNull(beyond.sun)
        assertEquals("1 stycznia", beyond.date)
    }

    @Test
    fun `before the astronomy arrives only sunrise and sunset are known`() {
        val state = assertIs<SunUiState.Content>(map(night.copy(twilights = emptyList()), refresh = RefreshUi(isRefreshing = true)))

        assertEquals(
            SunDetailsUi(
                null,
                "06:57",
                "17:28",
                null,
                null,
                solarNoon = "12:12",
                solarNoonElevation = "16°",
                dayLength = "10 h 31 min",
                nightLength = "13 h 29 min",
            ),
            state.sun?.copy(position = null, elevation = null, belowHorizon = false),
        )
        assertTrue(state.isRefreshing)
    }

    @Test
    fun `refresh failure with data is a one-time message`() {
        val state = map(night, refresh = RefreshUi(failure = ErrorKind.SERVER, pendingMessage = ErrorKind.SERVER))

        assertEquals(ErrorKind.SERVER, assertIs<SunUiState.Content>(state).refreshError)
    }
}
