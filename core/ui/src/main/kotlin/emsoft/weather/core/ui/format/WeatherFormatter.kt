package emsoft.weather.core.ui.format

import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.units.Units
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/**
 * Zamienia wartości domeny (zawsze metryczne) na napisy w jednostkach i układzie wybranych
 * przez użytkownika. Czysta klasa — bez zasobów Androida, więc testowalna na JVM.
 *
 * Godziny formatowane są w czasie miejsca prognozy — tak przychodzą z domeny.
 */
class WeatherFormatter(
    private val labels: WeatherLabels,
    private val device: DeviceFormat,
    val units: UnitSystem,
) {
    internal val locale get() = device.locale
    private val imperial get() = units == UnitSystem.IMPERIAL

    private val timeFormat = DateTimeFormatter.ofPattern(if (device.is24Hour) "HH:mm" else "h:mm a", locale)
    private val hourFormat = DateTimeFormatter.ofPattern(if (device.is24Hour) "HH:mm" else "h a", locale)
    private val shortDateFormat =
        DateTimeFormatter.ofPattern(DatePatterns.withoutYear(FormatStyle.SHORT, locale), locale)
    private val longDateFormat =
        DateTimeFormatter.ofPattern(DatePatterns.withoutYear(FormatStyle.LONG, locale), locale)
    private val dayAndDateFormat =
        DateTimeFormatter.ofPattern("EEE, " + DatePatterns.withoutYear(FormatStyle.MEDIUM, locale), locale)
    private val weekdayFormat = DateTimeFormatter.ofPattern("EEE", locale)
    private val decimalSeparator: Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator
    private val numberFormat = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            roundingMode = RoundingMode.HALF_UP
        }
    }

    val nowLabel: String get() = labels.now

    /** Kod języka interfejsu, np. `pl` — do wyboru języka treści ostrzeżeń. */
    val language: String get() = locale.language

    internal val trendPhrases: TrendPhrases get() = labels.trends

    /** Pierwsza litera zdania wielka — według zasad języka interfejsu. */
    internal fun capitalize(text: String): String = text.replaceFirstChar { it.titlecase(locale) }

    /** Temperatura bez nazwy skali, jak na makiecie: `6°`, `-44°`. */
    fun temperature(celsius: Double?): String {
        celsius ?: return MISSING
        val value = if (imperial) Units.celsiusToFahrenheit(celsius) else celsius
        return "${value.roundToInt()}°"
    }

    fun speed(kmh: Double): Measure =
        if (imperial) {
            Measure(Units.kmhToMph(kmh).roundToInt().toString(), labels.unit(UnitLabel.MILES_PER_HOUR))
        } else {
            Measure(kmh.roundToInt().toString(), labels.unit(UnitLabel.KILOMETERS_PER_HOUR))
        }

    /** Suma opadu deszczu. Wartości poniżej progu wyświetlania dostają znak `<`. */
    fun rain(millimeters: Double): Measure =
        if (imperial) {
            Measure(amount(Units.millimetersToInches(millimeters), decimals = 2), labels.unit(UnitLabel.INCHES))
        } else {
            Measure(amount(millimeters, decimals = 1), labels.unit(UnitLabel.MILLIMETERS))
        }

    /** Suma opadu śniegu (domena podaje ją w centymetrach). */
    fun snow(centimeters: Double): Measure =
        if (imperial) {
            Measure(amount(centimeters / CENTIMETERS_PER_INCH, decimals = 1), labels.unit(UnitLabel.INCHES))
        } else {
            Measure(amount(centimeters, decimals = 1), labels.unit(UnitLabel.CENTIMETERS))
        }

    fun pressure(hectopascals: Double): Measure =
        if (imperial) {
            Measure(
                decimal(Units.hectopascalsToInchesOfMercury(hectopascals), decimals = 2, fixed = true),
                labels.unit(UnitLabel.INCHES_OF_MERCURY),
            )
        } else {
            Measure(hectopascals.roundToInt().toString(), labels.unit(UnitLabel.HECTOPASCALS))
        }

    fun distance(kilometers: Double): Measure {
        val value = if (imperial) Units.kilometersToMiles(kilometers) else kilometers
        val text = if (value >= WHOLE_FROM) value.roundToInt().toString() else decimal(value, decimals = 1)
        return Measure(text, labels.unit(if (imperial) UnitLabel.MILES else UnitLabel.KILOMETERS))
    }

    fun percent(value: Int): String = "$value%"

    /** Kąt w pełnych stopniach, np. wysokość słońca: `13°`, `-23°`. */
    fun angle(degrees: Int): String = "$degrees°"

    /** Godzina z minutami w czasie miejsca prognozy, np. wschód słońca `06:57`. */
    fun time(time: OffsetDateTime): String = timeFormat.format(time)

    /**
     * Pozycja osi godzinowej: `22:00`, `13:45`; przy zegarze 12-godzinnym pełna godzina `10 PM`,
     * a kwadrans z minutami `1:45 PM`.
     */
    fun hour(time: OffsetDateTime): String = (if (time.minute == 0) hourFormat else timeFormat).format(time)

    /** `16.11` */
    fun shortDate(date: LocalDate): String = shortDateFormat.format(date)

    /** `20 listopada` */
    fun longDate(date: LocalDate): String = longDateFormat.format(date)

    /** `pt., 20 lis` */
    fun dayAndDate(date: LocalDate): String = dayAndDateFormat.format(date)

    /** Dzień i godzina w czasie miejsca prognozy, np. początek ostrzeżenia: `czw., 19 lis, 02:00`. */
    fun dateTime(time: OffsetDateTime): String = "${dayAndDateFormat.format(time)}, ${timeFormat.format(time)}"

    /** Skrót dnia tygodnia wielką literą (`Wt.`), a dla dnia bieżącego `Dziś`. */
    fun shortDay(date: LocalDate, today: LocalDate?): String =
        if (date == today) labels.today else weekdayFormat.format(date).replaceFirstChar { it.titlecase(locale) }

    /**
     * Czas trwania zaokrąglony do pełnych minut: `8 godz. 32 min`, a krócej niż godzinę `45 min`.
     * Ujemny traktowany jak zero.
     */
    fun duration(duration: Duration): String {
        val minutes = ((duration.seconds.coerceAtLeast(0) + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE).toInt()
        val hours = minutes / MINUTES_PER_HOUR
        return if (hours == 0) {
            String.format(locale, labels.minutesOnly, minutes)
        } else {
            String.format(locale, labels.hoursAndMinutes, hours, minutes % MINUTES_PER_HOUR)
        }
    }

    /** Opis kategorii indeksu UV, gdy backend go nie podał. */
    fun uvLevelName(level: Int): String? = labels.uvLevels.getOrNull(level)

    /** Opis kategorii jakości powietrza (1–6), gdy backend go nie podał. */
    fun airQualityCategoryName(categoryIndex: Int): String? = labels.airQualityCategories.getOrNull(categoryIndex - 1)

    /** Nagłówek szczegółów jakości powietrza, np. „Przeciętna jakość powietrza”. */
    fun airQualityHeadline(category: String): String = String.format(locale, labels.airQualityHeadline, category)

    /** Nazwa zanieczyszczenia z separatorem dziesiętnym języka, np. `PM2.5` → `PM2,5`. */
    fun pollutant(code: String): String = code.replace('.', decimalSeparator)

    /** Suma opadu: zero bez ułamka, wartości śladowe jako `<próg`, większe z ułamkiem tylko gdy coś wnosi. */
    private fun amount(value: Double, decimals: Int): String {
        val threshold = if (decimals == 2) 0.01 else 0.1
        return when {
            value <= 0.0 -> "0"
            value < threshold -> "<" + decimal(threshold, decimals)
            value >= WHOLE_FROM -> value.roundToInt().toString()
            else -> decimal(value, decimals)
        }
    }

    private fun decimal(value: Double, decimals: Int, fixed: Boolean = false): String =
        requireNotNull(numberFormat.get()).apply {
            maximumFractionDigits = decimals
            minimumFractionDigits = if (fixed) decimals else 0
        }.format(value)

    companion object {
        /** Znak w miejscu wartości, której backend nie podał. */
        const val MISSING = "—"

        private const val CENTIMETERS_PER_INCH = 2.54
        private const val SECONDS_PER_MINUTE = 60L
        private const val MINUTES_PER_HOUR = 60

        /** Od tej wartości sumy i odległości pokazujemy bez części ułamkowej. */
        private const val WHOLE_FROM = 10.0
    }
}
