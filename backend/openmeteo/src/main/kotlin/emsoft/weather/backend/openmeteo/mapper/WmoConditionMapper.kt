package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.core.domain.model.WeatherCondition
import kotlin.math.roundToInt

/**
 * Tłumaczy standardowe kody pogodowe WMO (0–99) z Open-Meteo na niezależny enum
 * [WeatherCondition] oraz dwujęzyczne (PL/EN) opisy warunków i kierunków wiatru.
 */
internal object WmoConditionMapper {

    data class MappedCondition(
        val kind: WeatherCondition,
        val text: String,
    )

    fun isPolish(languageTag: String): Boolean =
        languageTag.trim().lowercase().startsWith("pl")

    fun map(code: Int?, isDay: Boolean, polish: Boolean): MappedCondition = when (code) {
        0 -> MappedCondition(
            kind = if (isDay) WeatherCondition.CLEAR_DAY else WeatherCondition.CLEAR_NIGHT,
            text = if (polish) {
                if (isDay) "Bezchmurnie" else "Bezchmurna noc"
            } else {
                "Clear sky"
            },
        )
        1 -> MappedCondition(
            kind = if (isDay) WeatherCondition.PARTLY_CLOUDY_DAY else WeatherCondition.PARTLY_CLOUDY_NIGHT,
            text = if (polish) "Przeważnie bezchmurnie" else "Mainly clear",
        )
        2 -> MappedCondition(
            kind = if (isDay) WeatherCondition.PARTLY_CLOUDY_DAY else WeatherCondition.PARTLY_CLOUDY_NIGHT,
            text = if (polish) "Częściowe zachmurzenie" else "Partly cloudy",
        )
        3 -> MappedCondition(
            kind = WeatherCondition.CLOUDY,
            text = if (polish) "Pochmurno" else "Overcast",
        )
        45 -> MappedCondition(
            kind = WeatherCondition.FOG,
            text = if (polish) "Mgła" else "Fog",
        )
        48 -> MappedCondition(
            kind = WeatherCondition.FOG,
            text = if (polish) "Mgła osadzająca szadź" else "Depositing rime fog",
        )
        51, 53, 55 -> MappedCondition(
            kind = WeatherCondition.DRIZZLE,
            text = if (polish) "Mżawka" else "Drizzle",
        )
        56, 57 -> MappedCondition(
            kind = WeatherCondition.FREEZING_DRIZZLE,
            text = if (polish) "Marznąca mżawka" else "Freezing drizzle",
        )
        61 -> MappedCondition(
            kind = WeatherCondition.RAIN,
            text = if (polish) "Słaby deszcz" else "Light rain",
        )
        63 -> MappedCondition(
            kind = WeatherCondition.RAIN,
            text = if (polish) "Umiarkowany deszcz" else "Moderate rain",
        )
        65 -> MappedCondition(
            kind = WeatherCondition.HEAVY_RAIN,
            text = if (polish) "Silny deszcz" else "Heavy rain",
        )
        66, 67 -> MappedCondition(
            kind = WeatherCondition.FREEZING_RAIN,
            text = if (polish) "Marznący deszcz" else "Freezing rain",
        )
        71, 73, 77 -> MappedCondition(
            kind = WeatherCondition.SNOW,
            text = if (polish) "Opady śniegu" else "Snowfall",
        )
        75 -> MappedCondition(
            kind = WeatherCondition.HEAVY_SNOW,
            text = if (polish) "Silne opady śniegu" else "Heavy snowfall",
        )
        80, 81 -> MappedCondition(
            kind = if (isDay) WeatherCondition.SHOWERS_DAY else WeatherCondition.SHOWERS_NIGHT,
            text = if (polish) "Przelotny deszcz" else "Rain showers",
        )
        82 -> MappedCondition(
            kind = WeatherCondition.HEAVY_RAIN,
            text = if (polish) "Ulewny deszcz" else "Violent rain showers",
        )
        85, 86 -> MappedCondition(
            kind = if (isDay) WeatherCondition.SNOW_SHOWERS_DAY else WeatherCondition.SNOW_SHOWERS_NIGHT,
            text = if (polish) "Przelotny śnieg" else "Snow showers",
        )
        95 -> MappedCondition(
            kind = WeatherCondition.THUNDERSTORM,
            text = if (polish) "Burza" else "Thunderstorm",
        )
        96, 99 -> MappedCondition(
            kind = WeatherCondition.SEVERE_STORM,
            text = if (polish) "Burza z gradem" else "Thunderstorm with hail",
        )
        else -> MappedCondition(
            kind = WeatherCondition.UNKNOWN,
            text = if (polish) "Zmienna pogoda" else "Weather conditions",
        )
    }

    fun windDirectionCardinal(degrees: Int?, polish: Boolean): String? {
        if (degrees == null) return null
        val normalized = ((degrees % 360) + 360) % 360
        val idx = (normalized / 45.0).roundToInt() % 8
        return if (polish) DIRS_PL[idx] else DIRS_EN[idx]
    }

    private val DIRS_PL = listOf("Pn", "Pn-Wsch", "Wsch", "Pd-Wsch", "Pd", "Pd-Zach", "Zach", "Pn-Zach")
    private val DIRS_EN = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
}
