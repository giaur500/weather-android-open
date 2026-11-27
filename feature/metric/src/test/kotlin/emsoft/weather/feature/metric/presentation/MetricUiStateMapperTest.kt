package emsoft.weather.feature.metric.presentation

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.Measure
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricKind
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

class MetricUiStateMapperTest {
    private val mapper = MetricUiStateMapper()
    private val uiMapper = WeatherUiMapperFactory(
        labels = { WeatherLabels() },
        device = { DeviceFormat(Locale.forLanguageTag("pl-PL"), is24Hour = true) },
    ).create(UserSettings())

    private val evening = OffsetDateTime.parse("2026-11-16T21:20:00+01:00")
    private val night = SampleForecasts.forecast(observedAt = evening, profile = SampleProfile.CLOUDY)

    private fun map(
        forecast: Forecast?,
        kind: MetricKind = MetricKind.WIND,
        date: String? = null,
        refresh: RefreshUi = RefreshUi(),
        nightHint: Boolean? = null,
    ) = mapper.map(
        ForecastSnapshot(ForecastState.Available(SampleLocations.augustow, forecast, forecast?.hours.orEmpty()), uiMapper, refresh),
        kind,
        date,
        nightHint,
    )

    @Test
    fun `states without data keep the measure for the title`() {
        assertEquals(
            MetricUiState.Missing(MetricKind.UV, isNight = true),
            mapper.map(ForecastSnapshot(ForecastState.NoLocation, uiMapper, RefreshUi()), MetricKind.UV, null, nightHint = true),
        )
        assertEquals(MetricUiState.Loading(MetricKind.PRESSURE, isNight = false), map(null, MetricKind.PRESSURE, nightHint = false))
        assertEquals(
            MetricUiState.Error(MetricKind.WIND, ErrorKind.NO_CONNECTION, isRefreshing = true),
            map(null, refresh = RefreshUi(isRefreshing = true, failure = ErrorKind.NO_CONNECTION)),
        )
    }

    @Test
    fun `without a date the details cover the coming day from now`() {
        val state = assertIs<MetricUiState.Content>(map(night))

        val details = assertNotNull(state.details)
        assertEquals(MetricKind.WIND, state.kind)
        assertEquals("21:20", state.asOf)
        assertTrue(state.isNight)
        assertEquals(25, details.hours.size)
        assertEquals(listOf("Now", "22:00"), details.hours.take(2).map { it.time })
        assertEquals(MetricCaption.TODAY_HIGHEST, details.summary?.caption)
        assertEquals(Measure("17", "km/h"), details.summary?.value)
    }

    @Test
    fun `date from the key chooses the day`() {
        val details = assertNotNull(assertIs<MetricUiState.Content>(map(night, date = "2026-11-20")).details)

        assertEquals("00:00", details.hours.first().time)
        assertEquals(MetricCaption.DAY_HIGHEST, details.summary?.caption)
        assertEquals("pt., 20 lis", details.summary?.date)
    }

    @Test
    fun `unreadable date means the coming day`() {
        assertEquals(map(night, date = null), map(night, date = "piątek"))
    }

    @Test
    fun `forecast without hours has no details`() {
        val state = assertIs<MetricUiState.Content>(map(night.copy(hours = emptyList()), refresh = RefreshUi(isRefreshing = true)))

        assertNull(state.details)
        assertTrue(state.isRefreshing)
    }

    @Test
    fun `refresh failure with data is a one-time message`() {
        val state = map(night, refresh = RefreshUi(failure = ErrorKind.SERVER, pendingMessage = ErrorKind.SERVER))

        assertEquals(ErrorKind.SERVER, assertIs<MetricUiState.Content>(state).refreshError)
    }
}
