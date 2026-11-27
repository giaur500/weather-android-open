package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.repository.LanguageProvider
import emsoft.weather.core.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<UserSettings> = state

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        state.update(transform)
    }
}

class FakeLanguageProvider(private val tag: String = "pl-PL") : LanguageProvider {
    override fun systemLanguageTag(): String = tag
}
