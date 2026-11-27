package emsoft.weather

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UiScale
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Wygląd całej aplikacji z ustawień. */
@Immutable
data class Appearance(
    val themeMode: ThemeMode,
    /** Mnożnik gęstości ekranu (1,0 = gęstość urządzenia). */
    val uiScale: Float,
)

/** Wygląd aplikacji dla aktywności; `null`, dopóki ustawienia się nie wczytały (pierwsza klatka czeka). */
@HiltViewModel
class AppearanceViewModel @Inject constructor(settingsRepository: SettingsRepository) : ViewModel() {
    private val state = MutableStateFlow<Appearance?>(null)
    val appearance: StateFlow<Appearance?> = state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings
                .map { Appearance(it.themeMode, it.uiScale) }
                .distinctUntilChanged()
                .catch { emit(DEFAULT) }
                .collect { state.value = it }
        }
        // Zabezpieczenie przed zawieszeniem pierwszej klatki, gdyby DataStore nie odpowiedział na czas.
        viewModelScope.launch {
            delay(LOAD_TIMEOUT)
            state.compareAndSet(null, DEFAULT)
        }
    }

    private companion object {
        val DEFAULT = Appearance(ThemeMode.SYSTEM, UiScale.DEFAULT)
        val LOAD_TIMEOUT = 1.seconds
    }
}
