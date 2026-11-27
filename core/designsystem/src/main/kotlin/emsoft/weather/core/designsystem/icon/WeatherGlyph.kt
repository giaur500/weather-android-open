package emsoft.weather.core.designsystem.icon

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import emsoft.weather.core.designsystem.R
import emsoft.weather.core.designsystem.theme.LocalWeatherColors

/**
 * Ikona warunków pogodowych. Każda ma trzy rysunki: na jasne tło, na ciemne tło i wprost na dzienne
 * niebo ekranu szczegółów (generuje je `tools/graphics/gen_graphics.py`).
 */
enum class WeatherGlyph(
    @DrawableRes val onLight: Int,
    @DrawableRes val onDark: Int,
    /** Kontury w kolorze tekstu nagłówka — szary z wariantu jasnego ginie na niebie deszczowym czy mglistym. */
    @DrawableRes val onSky: Int,
) {
    CLEAR_DAY(R.drawable.ic_wx_clear_day_light, R.drawable.ic_wx_clear_day_dark, R.drawable.ic_wx_clear_day_sky),
    CLEAR_NIGHT(R.drawable.ic_wx_clear_night_light, R.drawable.ic_wx_clear_night_dark, R.drawable.ic_wx_clear_night_sky),
    PARTLY_CLOUDY_DAY(R.drawable.ic_wx_partly_cloudy_day_light, R.drawable.ic_wx_partly_cloudy_day_dark, R.drawable.ic_wx_partly_cloudy_day_sky),
    PARTLY_CLOUDY_NIGHT(R.drawable.ic_wx_partly_cloudy_night_light, R.drawable.ic_wx_partly_cloudy_night_dark, R.drawable.ic_wx_partly_cloudy_night_sky),
    MOSTLY_CLOUDY_DAY(R.drawable.ic_wx_mostly_cloudy_day_light, R.drawable.ic_wx_mostly_cloudy_day_dark, R.drawable.ic_wx_mostly_cloudy_day_sky),
    MOSTLY_CLOUDY_NIGHT(R.drawable.ic_wx_mostly_cloudy_night_light, R.drawable.ic_wx_mostly_cloudy_night_dark, R.drawable.ic_wx_mostly_cloudy_night_sky),
    CLOUDY(R.drawable.ic_wx_cloudy_light, R.drawable.ic_wx_cloudy_dark, R.drawable.ic_wx_cloudy_sky),
    FOG(R.drawable.ic_wx_fog_light, R.drawable.ic_wx_fog_dark, R.drawable.ic_wx_fog_sky),
    DRIZZLE(R.drawable.ic_wx_drizzle_light, R.drawable.ic_wx_drizzle_dark, R.drawable.ic_wx_drizzle_sky),
    RAIN(R.drawable.ic_wx_rain_light, R.drawable.ic_wx_rain_dark, R.drawable.ic_wx_rain_sky),
    HEAVY_RAIN(R.drawable.ic_wx_heavy_rain_light, R.drawable.ic_wx_heavy_rain_dark, R.drawable.ic_wx_heavy_rain_sky),
    SHOWERS_DAY(R.drawable.ic_wx_showers_day_light, R.drawable.ic_wx_showers_day_dark, R.drawable.ic_wx_showers_day_sky),
    SHOWERS_NIGHT(R.drawable.ic_wx_showers_night_light, R.drawable.ic_wx_showers_night_dark, R.drawable.ic_wx_showers_night_sky),
    THUNDERSTORM(R.drawable.ic_wx_thunderstorm_light, R.drawable.ic_wx_thunderstorm_dark, R.drawable.ic_wx_thunderstorm_sky),
    THUNDERSTORM_DAY(R.drawable.ic_wx_thunderstorm_day_light, R.drawable.ic_wx_thunderstorm_day_dark, R.drawable.ic_wx_thunderstorm_day_sky),
    THUNDERSTORM_NIGHT(R.drawable.ic_wx_thunderstorm_night_light, R.drawable.ic_wx_thunderstorm_night_dark, R.drawable.ic_wx_thunderstorm_night_sky),
    SNOW(R.drawable.ic_wx_snow_light, R.drawable.ic_wx_snow_dark, R.drawable.ic_wx_snow_sky),
    HEAVY_SNOW(R.drawable.ic_wx_heavy_snow_light, R.drawable.ic_wx_heavy_snow_dark, R.drawable.ic_wx_heavy_snow_sky),
    SNOW_SHOWERS_DAY(R.drawable.ic_wx_snow_showers_day_light, R.drawable.ic_wx_snow_showers_day_dark, R.drawable.ic_wx_snow_showers_day_sky),
    SNOW_SHOWERS_NIGHT(R.drawable.ic_wx_snow_showers_night_light, R.drawable.ic_wx_snow_showers_night_dark, R.drawable.ic_wx_snow_showers_night_sky),
    SLEET(R.drawable.ic_wx_sleet_light, R.drawable.ic_wx_sleet_dark, R.drawable.ic_wx_sleet_sky),
    HAIL(R.drawable.ic_wx_hail_light, R.drawable.ic_wx_hail_dark, R.drawable.ic_wx_hail_sky),
    WIND(R.drawable.ic_wx_wind_light, R.drawable.ic_wx_wind_dark, R.drawable.ic_wx_wind_sky),
    HOT(R.drawable.ic_wx_hot_light, R.drawable.ic_wx_hot_dark, R.drawable.ic_wx_hot_sky),
    COLD(R.drawable.ic_wx_cold_light, R.drawable.ic_wx_cold_dark, R.drawable.ic_wx_cold_sky),
    UNKNOWN(R.drawable.ic_wx_unknown_light, R.drawable.ic_wx_unknown_dark, R.drawable.ic_wx_unknown_sky),
}

/**
 * Rysuje ikonę warunków w wariancie pasującym do tła.
 *
 * @param onDark czy tło pod ikoną jest ciemne; domyślnie według bieżącego motywu
 */
@Composable
fun WeatherIcon(
    glyph: WeatherGlyph,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onDark: Boolean = LocalWeatherColors.current.isDark,
) {
    Image(
        painter = painterResource(if (onDark) glyph.onDark else glyph.onLight),
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

/**
 * Ikona warunków rysowana wprost na niebie ekranu szczegółów: na jasnym niebie z konturami w kolorze
 * tekstu nagłówka, na ciemnym (noc, burza) w wariancie na ciemne tło.
 *
 * @param lightOnSky czy nagłówek na niebie jest jasny (niebo ciemne)
 */
@Composable
fun SkyWeatherIcon(
    glyph: WeatherGlyph,
    lightOnSky: Boolean,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(if (lightOnSky) glyph.onDark else glyph.onSky),
        contentDescription = contentDescription,
        modifier = modifier,
    )
}

/** Jednobarwne ikony interfejsu; kolor nadaje [UiIcon]. */
enum class UiGlyph(@DrawableRes val drawable: Int) {
    ADD(R.drawable.ic_ui_add),
    ALERT(R.drawable.ic_ui_alert),
    AIR(R.drawable.ic_ui_air),
    BACK(R.drawable.ic_ui_back),
    CALENDAR(R.drawable.ic_ui_calendar),
    CHECK(R.drawable.ic_ui_check),
    CHEVRON_DOWN(R.drawable.ic_ui_chevron_down),
    CHEVRON_LEFT(R.drawable.ic_ui_chevron_left),
    CHEVRON_RIGHT(R.drawable.ic_ui_chevron_right),
    CHEVRON_UP(R.drawable.ic_ui_chevron_up),
    CLOCK(R.drawable.ic_ui_clock),
    CLOSE(R.drawable.ic_ui_close),
    CLOUD(R.drawable.ic_ui_cloud),
    DELETE(R.drawable.ic_ui_delete),
    HUMIDITY(R.drawable.ic_ui_humidity),
    MY_LOCATION(R.drawable.ic_ui_my_location),
    PAUSE(R.drawable.ic_ui_pause),
    PIN(R.drawable.ic_ui_pin),
    PLAY(R.drawable.ic_ui_play),
    PRECIPITATION(R.drawable.ic_ui_precipitation),
    PRESSURE(R.drawable.ic_ui_pressure),
    REFRESH(R.drawable.ic_ui_refresh),
    REMOVE(R.drawable.ic_ui_remove),
    ROAD(R.drawable.ic_ui_road),
    SEARCH(R.drawable.ic_ui_search),
    SETTINGS(R.drawable.ic_ui_settings),
    SNOW(R.drawable.ic_ui_snow),
    SUNRISE(R.drawable.ic_ui_sunrise),
    SUNSET(R.drawable.ic_ui_sunset),
    THERMOMETER(R.drawable.ic_ui_thermometer),
    TRENDS(R.drawable.ic_ui_trends),
    UV(R.drawable.ic_ui_uv),
    VISIBILITY(R.drawable.ic_ui_visibility),
    WIND(R.drawable.ic_ui_wind),
}

@Composable
fun UiIcon(
    glyph: UiGlyph,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        painter = painterResource(glyph.drawable),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}
