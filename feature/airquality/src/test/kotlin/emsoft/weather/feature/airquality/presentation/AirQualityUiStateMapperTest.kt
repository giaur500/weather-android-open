package emsoft.weather.feature.airquality.presentation

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.AirQualityGroup
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.presentation.ForecastSnapshot
import emsoft.weather.core.ui.presentation.RefreshUi
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AirQualityUiStateMapperTest {
    private val mapper = AirQualityUiStateMapper()
    private val uiMapper = WeatherUiMapperFactory(
        labels = { WeatherLabels(airQualityHeadline = "%1\$s jakość powietrza") },
        device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
    ).create(UserSettings())

    private fun map(forecast: Forecast?, refresh: RefreshUi = RefreshUi(), nightHint: Boolean? = null) = mapper.map(
        ForecastSnapshot(ForecastState.Available(SampleLocations.augustow, forecast, forecast?.hours.orEmpty()), uiMapper, refresh),
        nightHint,
    )

    @Test
    fun `states without data`() {
        assertEquals(
            AirQualityUiState.Missing(isNight = true),
            mapper.map(ForecastSnapshot(ForecastState.NoLocation, uiMapper, RefreshUi()), nightHint = true),
        )
        assertEquals(AirQualityUiState.Loading(isNight = false), map(null, nightHint = false))
        assertEquals(
            AirQualityUiState.Error(ErrorKind.NO_CONNECTION, isRefreshing = true),
            map(null, refresh = RefreshUi(isRefreshing = true, failure = ErrorKind.NO_CONNECTION)),
        )
    }

    @Test
    fun `current conditions from the service`() {
        val state = assertIs<AirQualityUiState.Content>(map(SampleForecasts.forecast(profile = SampleProfile.DESERT)))

        val details = assertNotNull(state.details)
        assertEquals("Zła jakość powietrza", details.headline)
        assertEquals("PM2,5", details.primaryPollutant)
        assertEquals(listOf(AirQualityGroup.GENERAL, AirQualityGroup.SENSITIVE), details.messages.map { it.group })
    }

    @Test
    fun `place without air quality has no details`() {
        val state = assertIs<AirQualityUiState.Content>(map(SampleForecasts.forecast().copy(airQuality = null)))

        assertNull(state.details)
    }
}
