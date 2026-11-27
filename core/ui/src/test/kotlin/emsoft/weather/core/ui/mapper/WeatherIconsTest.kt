package emsoft.weather.core.ui.mapper

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.domain.model.WeatherCondition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class WeatherIconsTest {
    @Test
    fun `every known condition has its own icon`() {
        WeatherCondition.entries.filter { it != WeatherCondition.UNKNOWN }.forEach { condition ->
            assertNotEquals(WeatherGlyph.UNKNOWN, WeatherIcons.glyph(condition), "warunek $condition")
        }
    }

    @Test
    fun `missing and unknown conditions get the placeholder icon`() {
        assertEquals(WeatherGlyph.UNKNOWN, WeatherIcons.glyph(WeatherCondition.UNKNOWN))
        assertEquals(WeatherGlyph.UNKNOWN, WeatherIcons.glyph(null))
    }

    @Test
    fun `conditions carry the time of day`() {
        assertEquals(WeatherGlyph.CLEAR_DAY, WeatherIcons.glyph(WeatherCondition.CLEAR_DAY))
        assertEquals(WeatherGlyph.CLEAR_NIGHT, WeatherIcons.glyph(WeatherCondition.CLEAR_NIGHT))
        assertEquals(WeatherGlyph.PARTLY_CLOUDY_DAY, WeatherIcons.glyph(WeatherCondition.PARTLY_CLOUDY_DAY))
        assertEquals(WeatherGlyph.PARTLY_CLOUDY_NIGHT, WeatherIcons.glyph(WeatherCondition.PARTLY_CLOUDY_NIGHT))
        assertEquals(WeatherGlyph.MOSTLY_CLOUDY_DAY, WeatherIcons.glyph(WeatherCondition.MOSTLY_CLOUDY_DAY))
        assertEquals(WeatherGlyph.MOSTLY_CLOUDY_NIGHT, WeatherIcons.glyph(WeatherCondition.MOSTLY_CLOUDY_NIGHT))
        assertEquals(WeatherGlyph.SHOWERS_DAY, WeatherIcons.glyph(WeatherCondition.SHOWERS_DAY))
        assertEquals(WeatherGlyph.SHOWERS_NIGHT, WeatherIcons.glyph(WeatherCondition.SHOWERS_NIGHT))
    }

    @Test
    fun `conditions from the mockups`() {
        assertEquals(WeatherGlyph.CLOUDY, WeatherIcons.glyph(WeatherCondition.CLOUDY))
        assertEquals(WeatherGlyph.DRIZZLE, WeatherIcons.glyph(WeatherCondition.DRIZZLE))
        assertEquals(WeatherGlyph.RAIN, WeatherIcons.glyph(WeatherCondition.RAIN))
        assertEquals(WeatherGlyph.SNOW, WeatherIcons.glyph(WeatherCondition.SNOW))
        assertEquals(WeatherGlyph.FOG, WeatherIcons.glyph(WeatherCondition.FOG))
        assertEquals(WeatherGlyph.THUNDERSTORM, WeatherIcons.glyph(WeatherCondition.THUNDERSTORM))
    }

    @Test
    fun `sky scene follows the conditions`() {
        assertEquals(SkyScene.CLEAR, WeatherIcons.sky(WeatherCondition.CLEAR_DAY))
        assertEquals(SkyScene.CLEAR, WeatherIcons.sky(WeatherCondition.CLEAR_NIGHT))
        assertEquals(SkyScene.PARTLY_CLOUDY, WeatherIcons.sky(WeatherCondition.PARTLY_CLOUDY_DAY))
        assertEquals(SkyScene.CLOUDY, WeatherIcons.sky(WeatherCondition.CLOUDY))
        assertEquals(SkyScene.CLOUDY, WeatherIcons.sky(WeatherCondition.MOSTLY_CLOUDY_NIGHT))
        assertEquals(SkyScene.RAIN, WeatherIcons.sky(WeatherCondition.RAIN))
        assertEquals(SkyScene.SNOW, WeatherIcons.sky(WeatherCondition.SNOW))
        assertEquals(SkyScene.FOG, WeatherIcons.sky(WeatherCondition.FOG))
        assertEquals(SkyScene.STORM, WeatherIcons.sky(WeatherCondition.THUNDERSTORM))
        assertEquals(SkyScene.PARTLY_CLOUDY, WeatherIcons.sky(null))
    }
}
