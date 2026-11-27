package emsoft.weather.core.ui.presentation

import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.repository.BackendRepository
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.domain.usecase.ForecastState
import emsoft.weather.core.domain.usecase.ObserveForecastUseCase
import emsoft.weather.core.domain.usecase.RefreshForecastUseCase
import emsoft.weather.core.ui.mapper.WeatherUiMapper
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.toErrorKind
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Czas podtrzymania `StateFlow` w `SharingStarted.WhileSubscribed` po zniknięciu obserwatorów:
 * przeżywa obrót ekranu, a po zasłonięciu albo przejściu aplikacji w tle zatrzymuje strumień.
 */
const val STATE_STOP_TIMEOUT_MILLIS = 5_000L

/** Odczytuje datę w zapisie ISO (`2026-11-20`) z klucza nawigacji; `null` dla pustej albo błędnej. */
fun parseIsoDate(date: String?): LocalDate? = try {
    date?.let(LocalDate::parse)
} catch (_: DateTimeParseException) {
    null
}

/** Stan odświeżania do pokazania na ekranie. */
data class RefreshUi(
    val isRefreshing: Boolean = false,
    /** Błąd ostatniego odświeżenia; `null`, gdy się powiodło albo jeszcze go nie było. */
    val failure: ErrorKind? = null,
    /** Błąd do jednorazowego zgłoszenia, gdy ekran pokazuje dane z poprzedniego pobrania. */
    val pendingMessage: ErrorKind? = null,
)

/** Wszystko, z czego ekran lokalizacji składa swój stan. */
data class ForecastSnapshot(
    val state: ForecastState,
    /** Mapowanie na modele UI dla bieżących ustawień (jednostki, język, zegar). */
    val mapper: WeatherUiMapper,
    val refresh: RefreshUi,
)

/**
 * Wspólne źródło stanu ekranów jednej lokalizacji (szczegóły, prognoza dzienna, godzina po
 * godzinie). Dane płyną z domeny (cache), a źródło dokłada odświeżanie: oszczędne za każdym
 * razem, gdy ekran zaczyna obserwować stan, i pełne na życzenie użytkownika.
 */
class ForecastFeed @Inject constructor(
    private val observeForecast: ObserveForecastUseCase,
    private val refreshForecast: RefreshForecastUseCase,
    private val settingsRepository: SettingsRepository,
    private val backendRepository: BackendRepository,
    private val mapperFactory: WeatherUiMapperFactory,
) {
    /** Otwiera źródło dla lokalizacji; odświeżenia działają w [scope] (zwykle `viewModelScope`). */
    fun open(locationId: LocationId, scope: CoroutineScope): Session = Session(locationId, scope)

    inner class Session internal constructor(
        private val locationId: LocationId,
        private val scope: CoroutineScope,
    ) {
        private val refreshState = MutableStateFlow(RefreshUi())
        private var refreshJob: Job? = null
        private var refreshGeneration = 0L

        /** Para `(miejsce, rewizja backendu)`, dla której poszło już automatyczne odświeżenie. */
        private var refreshedFor: Pair<Location, Long>? = null

        /**
         * Zimny strumień: każde rozpoczęcie obserwowania (wejście na ekran, powrót po przerwie)
         * oraz przełączenie backendu lub zapis jego konfiguracji uruchamia oszczędne odświeżenie —
         * przy aktualnych danych bez żadnego żądania.
         */
        val snapshots: Flow<ForecastSnapshot> = combine(
            combine(
                observeForecast(locationId),
                backendRepository.observeActiveBackend().map { it.revision }.distinctUntilChanged(),
                ::Pair,
            )
                .onStart { refreshedFor = null }
                .onEach { (state, revision) -> refreshOncePerKey(state, revision) }
                .map { (state, _) -> state },
            settingsRepository.settings
                .map { it.unitSystem }
                .distinctUntilChanged()
                .map(mapperFactory::create),
            refreshState,
            ::ForecastSnapshot,
        )

        /** Pełne odświeżenie na życzenie; pomijane, gdy inne właśnie trwa. */
        fun refresh() {
            launchRefresh(RefreshMode.FORCE, restart = false)
        }

        /** Ekran pokazał komunikat o błędzie odświeżania. */
        fun messageShown() {
            refreshState.update { it.copy(pendingMessage = null) }
        }

        private fun refreshOncePerKey(state: ForecastState, revision: Long) {
            val location = (state as? ForecastState.Available)?.location ?: return
            val key = location to revision
            if (key == refreshedFor) return
            refreshedFor = key
            // Trwające odświeżenie dotyczy poprzedniego miejsca albo poprzedniego backendu.
            launchRefresh(RefreshMode.AUTO, restart = true)
        }

        private fun launchRefresh(mode: RefreshMode, restart: Boolean) {
            if (refreshJob?.isActive == true) {
                if (!restart) return
                refreshGeneration++
                refreshJob?.cancel()
            }
            val generation = ++refreshGeneration
            refreshJob = scope.launch {
                refreshState.update { it.copy(isRefreshing = true) }
                var completed = false
                try {
                    val failed = refreshForecast(locationId, mode) as? RefreshOutcome.Failed
                    val failure = failed?.error?.toErrorKind()
                    refreshState.value = RefreshUi(
                        isRefreshing = false,
                        failure = failure,
                        pendingMessage = failure.takeIf { failed?.hasCachedData == true },
                    )
                    completed = true
                } finally {
                    if (!completed && refreshGeneration == generation) {
                        refreshState.update { it.copy(isRefreshing = false) }
                    }
                }
            }
        }
    }
}
