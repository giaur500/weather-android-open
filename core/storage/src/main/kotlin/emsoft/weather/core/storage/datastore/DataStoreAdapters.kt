package emsoft.weather.core.storage.datastore

import androidx.datastore.core.DataStore
import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.data.store.SavedLocations
import emsoft.weather.core.data.store.SavedLocationsStore
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Ustawienia użytkownika w DataStore. */
internal class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<StoredState>,
) : SettingsRepository {

    override val settings: Flow<UserSettings> =
        store.data.map { it.settings.toDomain() }.distinctUntilChanged()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        store.updateData { state -> state.copy(settings = transform(state.settings.toDomain()).toStored()) }
    }
}

/** Zapisane lokalizacje i ostatnia znana lokalizacja urządzenia w DataStore. */
internal class DataStoreSavedLocationsStore @Inject constructor(
    private val store: DataStore<StoredState>,
) : SavedLocationsStore {

    override val state: Flow<SavedLocations> =
        store.data.map { it.toSavedLocations() }.distinctUntilChanged()

    override suspend fun update(transform: (SavedLocations) -> SavedLocations) {
        store.updateData { state ->
            val updated = transform(state.toSavedLocations())
            state.copy(
                locations = updated.locations.map { it.toStored() },
                currentLocation = updated.current?.toStored(),
                currentLocationLanguage = updated.currentLanguageTag,
                viewedLocation = updated.viewed?.toStored(),
            )
        }
    }

    private fun StoredState.toSavedLocations() = SavedLocations(
        locations = locations.map { it.toDomain() },
        current = currentLocation?.toDomain(),
        currentLanguageTag = currentLocationLanguage,
        viewed = viewedLocation?.toDomain(),
    )
}

/** Konfiguracja formularzy wtyczek backendu w DataStore, osobna per [BackendId]. */
internal class DataStoreBackendConfigStore @Inject constructor(
    private val store: DataStore<StoredState>,
) : BackendConfigStore {

    override val allConfigs: Flow<Map<String, Map<String, String>>> =
        store.data.map { it.backendConfigs }.distinctUntilChanged()

    override suspend fun read(backendId: BackendId): Map<String, String> =
        store.data.first().backendConfigs[backendId.value].orEmpty()

    override suspend fun write(backendId: BackendId, values: Map<String, String>) {
        store.updateData { state ->
            val updated = state.backendConfigs.toMutableMap()
            if (values.isEmpty()) {
                updated.remove(backendId.value)
            } else {
                updated[backendId.value] = values
            }
            state.copy(backendConfigs = updated)
        }
    }

    override suspend fun clear(backendId: BackendId) {
        store.updateData { state ->
            if (backendId.value !in state.backendConfigs) state else state.copy(backendConfigs = state.backendConfigs - backendId.value)
        }
    }
}

/** Wewnętrzny stan roboczy wtyczek backendu w DataStore. */
internal class DataStoreBackendStateStore @Inject constructor(
    private val store: DataStore<StoredState>,
) : BackendStateStore {

    override suspend fun read(backendId: BackendId, key: String): String? =
        store.data.first().backendRuntimeState[backendId.value]?.get(key)

    override suspend fun write(backendId: BackendId, key: String, value: String) {
        store.updateData { state ->
            val all = state.backendRuntimeState.toMutableMap()
            val bucket = all[backendId.value].orEmpty().toMutableMap()
            bucket[key] = value
            all[backendId.value] = bucket
            state.copy(backendRuntimeState = all)
        }
    }

    override suspend fun remove(backendId: BackendId, key: String) {
        store.updateData { state ->
            val all = state.backendRuntimeState.toMutableMap()
            val bucket = all[backendId.value]?.toMutableMap()
            if (bucket != null) {
                bucket.remove(key)
                if (bucket.isEmpty()) all.remove(backendId.value) else all[backendId.value] = bucket
            }
            state.copy(backendRuntimeState = all)
        }
    }

    override suspend fun clearAll(backendId: BackendId) {
        store.updateData { state ->
            if (backendId.value !in state.backendRuntimeState) {
                state
            } else {
                state.copy(backendRuntimeState = state.backendRuntimeState - backendId.value)
            }
        }
    }
}
