package emsoft.weather.core.ui.format

import androidx.compose.runtime.Immutable
import emsoft.weather.core.domain.model.UnitSystem
import java.util.Locale

/** Jednostka pokazywana obok wartości; tekst zależy od języka interfejsu ([WeatherLabels]). */
enum class UnitLabel {
    KILOMETERS_PER_HOUR,
    MILES_PER_HOUR,
    MILLIMETERS,
    CENTIMETERS,
    INCHES,
    HECTOPASCALS,
    INCHES_OF_MERCURY,
    KILOMETERS,
    MILES,
}

/** Wartość z jednostką gotowa do pokazania, np. `14` + `km/godz.`. */
@Immutable
data class Measure(val value: String, val unit: String) {
    val text: String get() = if (unit.isEmpty()) value else "$value $unit"
}

/**
 * Teksty zależne od języka interfejsu, których potrzebuje formatowanie. Wartości domyślne
 * (angielskie) służą testom i podglądom; aplikacja czyta je z zasobów.
 */
data class WeatherLabels(
    val now: String = "Now",
    val today: String = "Today",
    val units: Map<UnitLabel, String> = defaultUnits,
    /** Kategorie indeksu UV od niskiej do ekstremalnej — gdy backend nie poda opisu. */
    val uvLevels: List<String> = listOf("Low", "Moderate", "High", "Very high", "Extreme"),
    /** Poziomy jakości powietrza 1–6 w skali EAQI — gdy backend nie poda opisu. */
    val airQualityCategories: List<String> = listOf("Good", "Fair", "Moderate", "Poor", "Very poor", "Extremely poor"),
    /** Nagłówek szczegółów jakości powietrza z kategorią (`%1$s`), np. „Fair air quality”. */
    val airQualityHeadline: String = "%1\$s air quality",
    /** Czas trwania w godzinach i minutach (`%1$d` godziny, `%2$d` minuty), np. długość dnia. */
    val hoursAndMinutes: String = "%1\$d h %2\$d min",
    /** Czas trwania krótszy niż godzina (`%1$d` minuty). */
    val minutesOnly: String = "%1\$d min",
    /** Słowa zdania „Nadchodzące zmiany”. */
    val trends: TrendPhrases = TrendPhrases(),
) {
    fun unit(label: UnitLabel): String = units[label] ?: defaultUnits.getValue(label)

    companion object {
        val defaultUnits: Map<UnitLabel, String> = mapOf(
            UnitLabel.KILOMETERS_PER_HOUR to "km/h",
            UnitLabel.MILES_PER_HOUR to "mph",
            UnitLabel.MILLIMETERS to "mm",
            UnitLabel.CENTIMETERS to "cm",
            UnitLabel.INCHES to "in",
            UnitLabel.HECTOPASCALS to "hPa",
            UnitLabel.INCHES_OF_MERCURY to "inHg",
            UnitLabel.KILOMETERS to "km",
            UnitLabel.MILES to "mi",
        )
    }
}

/**
 * Słowa zdania o nadchodzących zmianach pogody, bez wartości liczbowych — np. „W kolejnych
 * 3 dniach nastąpi ochłodzenie i wystąpią znaczne opady deszczu.” albo „W kolejnych 3 dniach
 * wystąpią burze, a w kolejnych 7 dniach nastąpi ochłodzenie.”
 *
 * Gdy [occurTemperature], [occurSingular] i [occurPlural] są jednakowe (np. angielskie „expect”),
 * zdanie łączy zmianę temperatury ze zjawiskami bez powtarzania czasownika.
 */
data class TrendPhrases(
    val next3Days: String = "in the next 3 days,",
    val next7Days: String = "in the next 7 days,",
    val occurTemperature: String = "expect",
    val occurSingular: String = "expect",
    val occurPlural: String = "expect",
    val cooling: String = "cooling",
    val warming: String = "warming",
    val freezingRain: String = "freezing rain",
    val storm: String = "thunderstorms",
    val rain: String = "heavy rain",
    val snow: String = "heavy snow",
    val fog: String = "fog",
    val wind: String = "strong wind",
    /** Spójnik przed ostatnim zjawiskiem w wyliczeniu („a i b”). */
    val and: String = "and",
    /** Spójnik między zmianą temperatury a kilkoma zjawiskami („ochłodzenie oraz burze i deszcz”). */
    val andAlso: String = "and",
    /** Spójnik łączący dwa przedziały czasu („…, a w kolejnych 7 dniach…”). */
    val nextHorizon: String = "and",
)

/** Ustawienia urządzenia wpływające na zapis liczb, dat i godzin. */
data class DeviceFormat(
    val locale: Locale,
    val is24Hour: Boolean,
) {
    /** Jednostki przyjęte w regionie urządzenia, gdy użytkownik nie wybrał własnych. */
    val regionUnits: UnitSystem
        get() = if (locale.country.uppercase(Locale.ROOT) in imperialRegions) UnitSystem.IMPERIAL else UnitSystem.METRIC

    private companion object {
        val imperialRegions = setOf("US", "LR", "MM")
    }
}

/** Źródło etykiet w bieżącym języku interfejsu. */
fun interface WeatherLabelsProvider {
    fun labels(): WeatherLabels
}

/** Źródło bieżących ustawień urządzenia. */
fun interface DeviceFormatProvider {
    fun current(): DeviceFormat
}
