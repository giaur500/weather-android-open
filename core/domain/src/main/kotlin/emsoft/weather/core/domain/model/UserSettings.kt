package emsoft.weather.core.domain.model

/** Horyzont prognozy godzinowej (w godzinach). */
enum class HourlyRange(val hours: Int) {
    HOURS_6(6),
    HOURS_12(12),
    DAY_1(24),
    DAYS_2(48),
    DAYS_3(72),
    DAYS_7(168),
    DAYS_10(240),
    DAYS_15(360),
}

/** Jednostki wyświetlania (dane zawsze przechowywane metrycznie). */
enum class UnitSystem { METRIC, IMPERIAL }

/** Motyw aplikacji wybrany w ustawieniach. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Ustawienia użytkownika. Język danych z API jest zawsze językiem systemu, więc nie ma go tutaj.
 */
data class UserSettings(
    /** Domyślnie pełne 15 dni: ekran prognozy dziennej pokazuje godziny dowolnego dnia. */
    val hourlyRange: HourlyRange = HourlyRange.DAYS_15,
    /** `null` = według ustawień regionalnych urządzenia. */
    val unitSystem: UnitSystem? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Mnożnik gęstości ekranu względem automatycznej (1,0 = 100%), w zakresie [UiScale]. */
    val uiScale: Float = UiScale.DEFAULT,
    /** Identyfikator wybranego backendu; `null` = pierwszy (domyślny) zarejestrowany backend. */
    val activeBackendId: String? = null,
)

/** Zakres skalowania interfejsu: jak zmiana DPI w systemie, ale tylko dla aplikacji. */
object UiScale {
    const val DEFAULT = 1.0f
    const val MIN = 0.8f
    const val MAX = 1.5f
    const val STEP = 0.05f

    /** Wartość z zakresu, zaokrąglona do kroku — także dla danych zapisanych przez inną wersję. */
    fun sanitize(value: Float): Float {
        if (value.isNaN()) return DEFAULT
        val percent = Math.round(value.coerceIn(MIN, MAX) * PERCENT)
        val stepPercent = Math.round(STEP * PERCENT)
        // W procentach, na liczbach całkowitych — bez błędów zaokrągleń typu 1,4999999.
        return Math.round(percent.toFloat() / stepPercent) * stepPercent / PERCENT
    }

    private const val PERCENT = 100f
}
