package emsoft.weather.core.ui.model

import androidx.compose.runtime.Immutable
import emsoft.weather.core.designsystem.theme.AlertLevel

/**
 * Obowiązujące ostrzeżenie do karty w szczegółach prognozy. Daty są gotowymi napisami w czasie
 * miejsca prognozy; treść — w języku systemu albo po angielsku.
 *
 * @param from początek obowiązywania, np. „czw., 19 lis, 02:00”; `null` — nieznany
 * @param to koniec obowiązywania; `null` — do odwołania
 * @param description opis zjawiska; `null`, dopóki nie pobrano szczegółów
 * @param sourceUrl strona źródła ostrzeżeń (np. MeteoAlarm), gdy znana
 */
@Immutable
data class AlertUi(
    val id: String,
    val level: AlertLevel,
    val title: String,
    val from: String?,
    val to: String?,
    val description: String? = null,
    val instruction: String? = null,
    val issuer: String? = null,
    val source: String? = null,
    val sourceUrl: String? = null,
    val disclaimer: String? = null,
)

/**
 * Ostrzeżenie na karcie miejscowości: najwyższe z obowiązujących.
 *
 * @param more ile jeszcze ostrzeżeń obowiązuje poza tym
 */
@Immutable
data class AlertBadgeUi(val title: String, val level: AlertLevel, val more: Int = 0)

/**
 * Kafelek „Nadchodzące zmiany”: jedno zwięzłe zdanie o wszystkich zmianach.
 *
 * @param date dzień pierwszej zmiany (ISO) — stuknięcie otwiera jego prognozę
 */
@Immutable
data class TrendsUi(val text: String, val date: String)

/**
 * Komentarz synoptyka do neutralnej karty rozwijanej („Więcej” / „Mniej”) w szczegółach prognozy.
 */
@Immutable
data class SynopticCommentaryUi(
    val id: String,
    val title: String,
    val body: String,
    val author: String? = null,
    val publishedAt: String? = null,
    val source: String? = null,
    val sourceUrl: String? = null,
)
