package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.repository.ForecastRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Odświeża pełną prognozę wskazanej lokalizacji według bieżących ustawień. */
class RefreshForecastUseCase @Inject constructor(
    private val observeLocation: ObserveLocationUseCase,
    private val settingsRepository: SettingsRepository,
    private val forecastRepository: ForecastRepository,
    private val queryFactory: ForecastQueryFactory,
) {
    suspend operator fun invoke(locationId: LocationId, mode: RefreshMode): RefreshOutcome {
        val location = observeLocation(locationId).first() ?: return RefreshOutcome.NoLocation
        val settings = settingsRepository.settings.first()
        return forecastRepository.refresh(queryFactory.create(location, settings), mode)
    }
}
