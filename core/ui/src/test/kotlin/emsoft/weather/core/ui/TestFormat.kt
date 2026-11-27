package emsoft.weather.core.ui

import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.TrendPhrases
import emsoft.weather.core.ui.format.UnitLabel
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.format.WeatherLabels
import java.util.Locale

/** Ustawienia formatowania dla testów: polskie etykiety i polskie ustawienia regionalne. */
internal object TestFormat {
    val polish: Locale = Locale.forLanguageTag("pl-PL")
    val american: Locale = Locale.forLanguageTag("en-US")
    /** Jak w zasobach `values-pl` — zgodność pilnuje `ResourceLabelsTest`. */
    val polishTrends = TrendPhrases(
        next3Days = "w kolejnych 3 dniach",
        next7Days = "w kolejnych 7 dniach",
        occurTemperature = "nastąpi",
        occurSingular = "wystąpi",
        occurPlural = "wystąpią",
        cooling = "ochłodzenie",
        warming = "ocieplenie",
        freezingRain = "marznący deszcz",
        storm = "burze",
        rain = "znaczne opady deszczu",
        snow = "znaczne opady śniegu",
        fog = "mgły",
        wind = "silny wiatr",
        and = "i",
        andAlso = "oraz",
        nextHorizon = "a",
    )
    val polishLabels = WeatherLabels(
        now = "Teraz",
        today = "Dziś",
        units = WeatherLabels.defaultUnits + (UnitLabel.KILOMETERS_PER_HOUR to "km/godz."),
        uvLevels = listOf("Niski", "Średni", "Wysoki", "Bardzo wysoki", "Ekstremalny"),
        airQualityCategories = listOf(
            "Dobra", "Przeciętna", "Umiarkowana", "Zła", "Bardzo zła", "Skrajnie zła",
        ),
        airQualityHeadline = "%1\$s jakość powietrza",
        hoursAndMinutes = "%1\$d godz. %2\$d min",
        trends = polishTrends,
    )

    fun formatter(
        locale: Locale = polish,
        units: UnitSystem = UnitSystem.METRIC,
        is24Hour: Boolean = true,
        labels: WeatherLabels = if (locale == polish) polishLabels else WeatherLabels(),
    ) = WeatherFormatter(labels, DeviceFormat(locale, is24Hour), units)
}
