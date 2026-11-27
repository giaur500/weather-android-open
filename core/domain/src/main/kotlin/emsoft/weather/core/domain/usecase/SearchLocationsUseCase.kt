package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.repository.LocationRepository
import javax.inject.Inject

/** Wyszukuje miejscowości w języku systemu. Puste zapytanie nie wychodzi w sieć. */
class SearchLocationsUseCase @Inject constructor(
    private val locationRepository: LocationRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(query: String): SearchOutcome {
        val text = query.trim()
        if (text.isEmpty()) return SearchOutcome.Found(emptyList())
        return locationRepository.search(text, queryFactory.languageTag())
    }
}
