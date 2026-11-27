package emsoft.weather.core.ui.mapper

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.domain.model.WeatherCondition

/**
 * Mapowanie domenowego [WeatherCondition] na ikonę warunków i scenę nieba. Nie zna kodów żadnego
 * konkretnego backendu.
 */
object WeatherIcons {

    fun glyph(condition: WeatherCondition?): WeatherGlyph = when (condition) {
        WeatherCondition.SEVERE_STORM -> WeatherGlyph.WIND
        WeatherCondition.THUNDERSTORM -> WeatherGlyph.THUNDERSTORM
        WeatherCondition.THUNDERSTORM_DAY -> WeatherGlyph.THUNDERSTORM_DAY
        WeatherCondition.THUNDERSTORM_NIGHT -> WeatherGlyph.THUNDERSTORM_NIGHT
        WeatherCondition.RAIN_SLEET, WeatherCondition.SNOW_SLEET -> WeatherGlyph.SLEET
        WeatherCondition.HAIL -> WeatherGlyph.HAIL
        WeatherCondition.DRIZZLE, WeatherCondition.FREEZING_DRIZZLE -> WeatherGlyph.DRIZZLE
        WeatherCondition.RAIN, WeatherCondition.FREEZING_RAIN -> WeatherGlyph.RAIN
        WeatherCondition.SHOWERS_DAY -> WeatherGlyph.SHOWERS_DAY
        WeatherCondition.SHOWERS_NIGHT -> WeatherGlyph.SHOWERS_NIGHT
        WeatherCondition.HEAVY_RAIN -> WeatherGlyph.HEAVY_RAIN
        WeatherCondition.SNOW -> WeatherGlyph.SNOW
        WeatherCondition.HEAVY_SNOW -> WeatherGlyph.HEAVY_SNOW
        WeatherCondition.SNOW_SHOWERS_DAY -> WeatherGlyph.SNOW_SHOWERS_DAY
        WeatherCondition.SNOW_SHOWERS_NIGHT -> WeatherGlyph.SNOW_SHOWERS_NIGHT
        WeatherCondition.FOG, WeatherCondition.HAZE -> WeatherGlyph.FOG
        WeatherCondition.WIND -> WeatherGlyph.WIND
        WeatherCondition.COLD -> WeatherGlyph.COLD
        WeatherCondition.CLOUDY -> WeatherGlyph.CLOUDY
        WeatherCondition.MOSTLY_CLOUDY_NIGHT -> WeatherGlyph.MOSTLY_CLOUDY_NIGHT
        WeatherCondition.MOSTLY_CLOUDY_DAY -> WeatherGlyph.MOSTLY_CLOUDY_DAY
        WeatherCondition.PARTLY_CLOUDY_NIGHT -> WeatherGlyph.PARTLY_CLOUDY_NIGHT
        WeatherCondition.PARTLY_CLOUDY_DAY -> WeatherGlyph.PARTLY_CLOUDY_DAY
        WeatherCondition.CLEAR_NIGHT -> WeatherGlyph.CLEAR_NIGHT
        WeatherCondition.CLEAR_DAY -> WeatherGlyph.CLEAR_DAY
        WeatherCondition.HOT -> WeatherGlyph.HOT
        WeatherCondition.UNKNOWN, null -> WeatherGlyph.UNKNOWN
    }

    fun sky(condition: WeatherCondition?): SkyScene = when (condition) {
        WeatherCondition.SEVERE_STORM,
        WeatherCondition.THUNDERSTORM,
        WeatherCondition.THUNDERSTORM_DAY,
        WeatherCondition.THUNDERSTORM_NIGHT,
        -> SkyScene.STORM
        WeatherCondition.RAIN_SLEET,
        WeatherCondition.DRIZZLE,
        WeatherCondition.FREEZING_DRIZZLE,
        WeatherCondition.RAIN,
        WeatherCondition.FREEZING_RAIN,
        WeatherCondition.HEAVY_RAIN,
        WeatherCondition.SHOWERS_DAY,
        WeatherCondition.SHOWERS_NIGHT,
        WeatherCondition.HAIL,
        -> SkyScene.RAIN
        WeatherCondition.SNOW_SLEET,
        WeatherCondition.SNOW,
        WeatherCondition.HEAVY_SNOW,
        WeatherCondition.SNOW_SHOWERS_DAY,
        WeatherCondition.SNOW_SHOWERS_NIGHT,
        -> SkyScene.SNOW
        WeatherCondition.FOG, WeatherCondition.HAZE -> SkyScene.FOG
        WeatherCondition.CLOUDY,
        WeatherCondition.MOSTLY_CLOUDY_DAY,
        WeatherCondition.MOSTLY_CLOUDY_NIGHT,
        -> SkyScene.CLOUDY
        WeatherCondition.CLEAR_DAY,
        WeatherCondition.CLEAR_NIGHT,
        WeatherCondition.COLD,
        WeatherCondition.HOT,
        -> SkyScene.CLEAR
        WeatherCondition.WIND,
        WeatherCondition.PARTLY_CLOUDY_DAY,
        WeatherCondition.PARTLY_CLOUDY_NIGHT,
        WeatherCondition.UNKNOWN,
        null,
        -> SkyScene.PARTLY_CLOUDY
    }
}
