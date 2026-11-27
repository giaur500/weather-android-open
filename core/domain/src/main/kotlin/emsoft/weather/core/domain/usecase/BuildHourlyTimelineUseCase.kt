package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.HourlyEntry
import javax.inject.Inject

/**
 * Składa oś godzinową: wpisy 15-minutowe przez [leadHours] godzin od pierwszego kwadransa
 * (włącznie z ostatnim), a dalej pełne godziny późniejsze niż ostatni zachowany kwadrans.
 * Bez kwadransów albo przy `leadHours = 0` zwraca same godziny. Domyślnie bierze wszystkie
 * kwadranse — tak oś pokazuje karta godzinowa szczegółów.
 */
class BuildHourlyTimelineUseCase @Inject constructor() {

    operator fun invoke(
        quarters: List<HourlyEntry>,
        hours: List<HourlyEntry>,
        leadHours: Int = ALL_QUARTERS,
    ): List<HourlyEntry> {
        if (leadHours <= 0 || quarters.isEmpty()) return hours
        val kept = if (leadHours == ALL_QUARTERS) {
            quarters
        } else {
            val limit = quarters.first().time.toInstant().plusSeconds(leadHours * SECONDS_PER_HOUR)
            quarters.filter { !it.time.toInstant().isAfter(limit) }
        }
        val last = kept.last().time.toInstant()
        return kept + hours.filter { it.time.toInstant().isAfter(last) }
    }

    companion object {
        /** Wszystkie kwadranse, jakie podał serwis (dziś ok. 7 godzin). */
        const val ALL_QUARTERS = Int.MAX_VALUE

        private const val SECONDS_PER_HOUR = 3600L
    }
}
