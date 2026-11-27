package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.core.domain.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WmoConditionMapperTest {

    @Test
    fun `maps key WMO codes for day and night in Polish and English`() {
        assertEquals(WeatherCondition.CLEAR_DAY, WmoConditionMapper.map(0, isDay = true, polish = true).kind)
        assertEquals("Bezchmurna noc", WmoConditionMapper.map(0, isDay = false, polish = true).text)
        assertEquals(WeatherCondition.CLEAR_NIGHT, WmoConditionMapper.map(0, isDay = false, polish = false).kind)
        assertEquals(WeatherCondition.FOG, WmoConditionMapper.map(48, isDay = true, polish = true).kind)
        assertEquals(WeatherCondition.FREEZING_RAIN, WmoConditionMapper.map(66, isDay = true, polish = false).kind)
        assertEquals(WeatherCondition.HEAVY_SNOW, WmoConditionMapper.map(75, isDay = false, polish = true).kind)
        assertEquals(WeatherCondition.SHOWERS_NIGHT, WmoConditionMapper.map(80, isDay = false, polish = false).kind)
        assertEquals(WeatherCondition.SEVERE_STORM, WmoConditionMapper.map(99, isDay = true, polish = true).kind)
        assertEquals(WeatherCondition.UNKNOWN, WmoConditionMapper.map(null, isDay = true, polish = true).kind)
    }

    @Test
    fun `maps cardinal wind directions in Polish and English`() {
        assertEquals("Pn", WmoConditionMapper.windDirectionCardinal(0, polish = true))
        assertEquals("Pd-Zach", WmoConditionMapper.windDirectionCardinal(225, polish = true))
        assertEquals("SW", WmoConditionMapper.windDirectionCardinal(225, polish = false))
        assertEquals("N", WmoConditionMapper.windDirectionCardinal(355, polish = false))
        assertNull(WmoConditionMapper.windDirectionCardinal(null, polish = true))
    }
}
