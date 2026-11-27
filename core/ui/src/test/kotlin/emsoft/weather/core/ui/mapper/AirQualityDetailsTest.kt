package emsoft.weather.core.ui.mapper

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.ui.TestFormat
import emsoft.weather.core.ui.model.AirQualityGroup
import emsoft.weather.core.ui.model.AirQualityMessageUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Szczegóły jakości powietrza (skala EAQI) z danych serwisu. */
class AirQualityDetailsTest {
    private val mapper = WeatherUiMapper(TestFormat.formatter())

    private fun details(airQuality: AirQuality?) =
        mapper.airQualityDetails(SampleForecasts.forecast().copy(airQuality = airQuality))

    @Test
    fun `headline, marker and the main pollutant`() {
        val details = assertNotNull(mapper.airQualityDetails(SampleForecasts.forecast(profile = SampleProfile.DESERT)))

        assertEquals("Zła jakość powietrza", details.headline)
        assertEquals(3.5f / 6f, details.position, 1e-4f)
        assertEquals("PM2,5", details.primaryPollutant)
    }

    @Test
    fun `different descriptions go after the labels of the groups from a small letter`() {
        val details = assertNotNull(mapper.airQualityDetails(SampleForecasts.forecast(profile = SampleProfile.DESERT)))

        assertEquals(listOf(AirQualityGroup.GENERAL, AirQualityGroup.SENSITIVE), details.messages.map { it.group })
        assertEquals("postaraj się ograniczyć intensywną aktywność", details.messages[0].text.take(44))
        assertEquals("postaraj się ograniczyć aktywność fizyczną", details.messages[1].text.take(42))
    }

    @Test
    fun `same description for everybody is shown once without a label`() {
        val details = assertNotNull(mapper.airQualityDetails(SampleForecasts.forecast(profile = SampleProfile.DEFAULT)))

        assertEquals(
            listOf(
                AirQualityMessageUi(
                    null,
                    "Jakość powietrza jest dobra. Możesz się cieszyć swoimi ulubionymi zajęciami na wolnym powietrzu.",
                ),
            ),
            details.messages,
        )
        assertEquals("Dobra jakość powietrza", details.headline)
    }

    @Test
    fun `descriptions differing only in spaces count as the same`() {
        val details = assertNotNull(
            details(
                AirQuality(
                    index = 1, category = "Dobra", categoryIndex = 1, primaryPollutant = "O3",
                    generalMessage = "Możesz się cieszyć zajęciami na wolnym powietrzu.",
                    sensitiveMessage = "Możesz się cieszyć zajęciami na wolnym powietrzu. ",
                ),
            ),
        )

        assertEquals(1, details.messages.size)
        assertNull(details.messages.single().group)
    }

    @Test
    fun `only one group described and an acronym keeps its capitals`() {
        val details = assertNotNull(
            details(
                AirQuality(
                    index = 3, category = null, categoryIndex = 3, primaryPollutant = null,
                    sensitiveMessage = "PM2.5 może podrażniać drogi oddechowe.",
                ),
            ),
        )

        assertEquals("Umiarkowana jakość powietrza", details.headline, "nazwa poziomu z aplikacji, gdy serwis jej nie podał")
        assertNull(details.primaryPollutant)
        assertEquals(listOf(AirQualityMessageUi(AirQualityGroup.SENSITIVE, "PM2.5 może podrażniać drogi oddechowe.")), details.messages)
    }

    @Test
    fun `no air quality no details`() {
        assertNull(details(null))
        assertNull(details(AirQuality(index = null, category = "Dobra", categoryIndex = null, primaryPollutant = null)))
    }
}
