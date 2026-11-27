package emsoft.weather.core.domain.model

import java.time.Instant
import java.time.OffsetDateTime

/**
 * Stopień ostrzeżenia od najwyższego. Odpowiada poziomom MeteoAlarm: [EXTREME] — czerwony,
 * [SEVERE] — pomarańczowy, [MODERATE] — żółty; [MINOR] i [UNKNOWN] traktujemy jak najniższy.
 */
enum class AlertSeverity {
    EXTREME,
    SEVERE,
    MODERATE,
    MINOR,
    UNKNOWN,
}

/**
 * Treść ostrzeżenia w jednym języku — tak, jak ją wystawił urząd (np. włoski i angielski).
 *
 * @param languageTag znacznik języka, np. `en-GB`, `pl-PL`
 */
data class AlertText(
    val languageTag: String,
    val description: String?,
    val instruction: String?,
    val overview: String? = null,
)

/**
 * Ostrzeżenie pogodowe dla miejsca prognozy. [title] przychodzi przetłumaczony na język danych
 * (np. „Ostrzeżenie przed silnym wiatrem”), a [texts] — w językach wystawcy.
 *
 * @param start początek zjawiska (a gdy go brak — początek ważności komunikatu)
 * @param end koniec zjawiska (a gdy go brak — koniec ważności komunikatu); `null` — do odwołania
 * @param issuer urząd, który wystawił ostrzeżenie, np. „Institute of Meteorology and Water Management - Poland”
 * @param source system, który je rozesłał, np. „EUMETNET - MeteoAlarm”
 * @param texts puste, dopóki nie pobrano szczegółów
 */
data class WeatherAlert(
    val id: String,
    val title: String,
    val severity: AlertSeverity,
    val start: OffsetDateTime?,
    val end: OffsetDateTime?,
    val issuer: String?,
    val source: String?,
    val area: String?,
    val texts: List<AlertText> = emptyList(),
    val disclaimer: String? = null,
) {
    /** Czy ostrzeżenie obowiązuje w chwili [now]: już się zaczęło i jeszcze nie skończyło. */
    fun isActiveAt(now: Instant): Boolean =
        (start == null || !start.toInstant().isAfter(now)) && (end == null || now.isBefore(end.toInstant()))

    /** Treść do pokazania w języku [language] — zasady w [AlertTexts.pick]. */
    fun textFor(language: String): AlertText? = AlertTexts.pick(texts, language)
}

/** Ostrzeżenia obowiązujące w chwili [now], od najwyższego stopnia, a w stopniu — od najwcześniejszego. */
fun List<WeatherAlert>.activeAt(now: Instant): List<WeatherAlert> =
    filter { it.isActiveAt(now) }
        .sortedWith(compareBy<WeatherAlert> { it.severity.ordinal }.thenBy { it.start?.toInstant() ?: Instant.MIN })

/** Wybór języka treści ostrzeżenia. */
object AlertTexts {
    private const val ENGLISH = "en"

    /**
     * Treść w języku [language] (systemu), a gdy jej nie ma — po angielsku. Gdy wystawca nie podał
     * ani jednej, ani drugiej, zostaje pierwsza dostępna: lepiej oryginał niż nic.
     *
     * @param language znacznik albo sam kod języka, np. `pl-PL` czy `pl`
     */
    fun pick(texts: List<AlertText>, language: String): AlertText? {
        val wanted = primary(language)
        return texts.firstOrNull { it.languageTag.equals(language, ignoreCase = true) }
            ?: texts.firstOrNull { primary(it.languageTag) == wanted }
            ?: texts.firstOrNull { primary(it.languageTag) == ENGLISH }
            ?: texts.firstOrNull()
    }

    private fun primary(tag: String): String = tag.substringBefore('-').substringBefore('_').lowercase()
}
