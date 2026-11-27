package emsoft.weather.navigation

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.repository.SettingsRepository
import emsoft.weather.core.domain.usecase.GetSavedLocationUseCase
import emsoft.weather.core.domain.usecase.GetStartLocationUseCase
import emsoft.weather.core.domain.usecase.LocationOverview
import emsoft.weather.core.domain.usecase.RefreshCurrentLocationUseCase
import emsoft.weather.core.ui.mapper.WeatherUiMapperFactory
import emsoft.weather.feature.forecast.ForecastKey
import emsoft.weather.feature.locations.LocationsKey
import emsoft.weather.shortcuts.LocationShortcuts
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Stos ekranów do podmiany w działającej aplikacji; [id] odróżnia kolejne prośby o ten sam stos. */
@Immutable
data class StackRequest(val id: Long, val keys: List<NavKey>)

/**
 * Ekran, od którego zaczyna się aplikacja. Lista lokalizacji leży zawsze na dnie stosu:
 * - skrót ikony aplikacji — nad listą od razu szczegóły wybranej lokalizacji;
 * - zwykły zimny start, gdy znana jest aktualna lokalizacja (ta, którą lista oznacza jako
 *   aktualną) — nad listą od razu jej szczegóły;
 * - w pozostałych przypadkach sama lista.
 * „Wstecz" ze szczegółów prowadzi na listę. Skrót stuknięty, gdy aplikacja już działa, zastępuje
 * cały stos ([stackRequest]).
 *
 * ViewModel aktywności: przeżywa obrót ekranu, więc decyzja zapada raz na uruchomienie.
 */
@HiltViewModel
class StartViewModel @Inject constructor(
    private val getStartLocation: GetStartLocationUseCase,
    private val getSavedLocation: GetSavedLocationUseCase,
    private val refreshCurrentLocation: RefreshCurrentLocationUseCase,
    private val settingsRepository: SettingsRepository,
    private val mapperFactory: WeatherUiMapperFactory,
    private val shortcuts: LocationShortcuts,
) : ViewModel() {

    private val keys = MutableStateFlow<List<NavKey>?>(null)
    private val requests = MutableStateFlow<StackRequest?>(null)
    private var started = false
    private var lastRequestId = 0L
    private var openJob: Job? = null

    /** Stos nawigacji na start; `null`, dopóki nie wiadomo, od czego zacząć. */
    val startKeys: StateFlow<List<NavKey>?> = keys.asStateFlow()

    /** Stos, który ma zastąpić bieżący (skrót ikony przy działającej aplikacji); `null` — nic nie czeka. */
    val stackRequest: StateFlow<StackRequest?> = requests.asStateFlow()

    /**
     * Ustala ekran startowy; kolejne wywołania (aktywność odtworzona po obrocie) nic nie robią.
     *
     * @param restoring aktywność wraca z zapisanego stanu (np. po zamknięciu procesu przez system) —
     *   stos odtworzy się z zapisu, więc ani decyzja, ani ustalanie pozycji nie są potrzebne
     * @param shortcut lokalizacja ze skrótu ikony aplikacji, którym uruchomiono aplikację
     */
    fun begin(restoring: Boolean, shortcut: LocationId? = null) {
        if (started) return
        started = true
        if (restoring) {
            keys.value = LIST
            return
        }
        viewModelScope.launch {
            if (shortcut != null) {
                // Ze skrótu: bez aktualnej lokalizacji i bez ustalania pozycji — lista zrobi to sama,
                // gdy się pokaże.
                keys.value = withTimeoutOrNull(DECISION_TIMEOUT) { shortcutStack(shortcut) } ?: LIST
                return@launch
            }
            // Zapamiętany stan czyta się w kilkadziesiąt milisekund; gdyby trwało to dłużej,
            // aplikacja nie czeka i zaczyna od listy.
            val start = withTimeoutOrNull(DECISION_TIMEOUT) { currentLocationOnTop() }
            keys.value = start ?: LIST
            if (start != null) {
                // Pozycję zwykle ustala lista, która tym razem się nie pokazuje. Gdy urządzenie jest już
                // gdzie indziej, zapamiętana lokalizacja się zmieni, a ekran szczegółów przejdzie za nią.
                refreshCurrentLocation()
            }
        }
    }

    /** Skrót ikony stuknięty, gdy aplikacja już działa: cały stos ustąpi liście i szczegółom [shortcut]. */
    fun open(shortcut: LocationId) {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            val stack = withTimeoutOrNull(DECISION_TIMEOUT) { shortcutStack(shortcut) } ?: LIST
            requests.value = StackRequest(++lastRequestId, stack)
        }
    }

    /** Stos z prośby [request] już jest na ekranie — po obrocie nie trzeba go podmieniać drugi raz. */
    fun onStackRequestDone(request: StackRequest) {
        requests.compareAndSet(request, null)
    }

    private suspend fun shortcutStack(id: LocationId): List<NavKey> {
        val saved = getSavedLocation(id)
        if (saved == null) {
            // Ostatnia zapora: skrót do lokalizacji, której nie ma już na liście, prowadzi na listę
            // i od razu znika (wywołanie usługi skrótów poza wątkiem głównym).
            withContext(Dispatchers.IO) { shortcuts.withdraw(id) }
            return LIST
        }
        return listOf(LocationsKey, ForecastKey(id.value, nightHint(saved)))
    }

    private suspend fun currentLocationOnTop(): List<NavKey>? {
        val start = getStartLocation() ?: return null
        return listOf(LocationsKey, ForecastKey(start.location.id.value, nightHint(start)))
    }

    /** Wskazówka dla motywu szczegółów, zanim wczytają się dane — tak jak przy stuknięciu karty na liście. */
    private suspend fun nightHint(overview: LocationOverview): Boolean? =
        overview.forecast?.let { mapperFactory.create(settingsRepository.settings.first()).isNight(it) }

    private companion object {
        val LIST: List<NavKey> = listOf(LocationsKey)
        val DECISION_TIMEOUT = 1.seconds
    }
}
