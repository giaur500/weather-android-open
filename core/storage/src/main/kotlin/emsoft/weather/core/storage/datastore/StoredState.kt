package emsoft.weather.core.storage.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UiScale
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/*
 * Trwały stan użytkownika: ustawienia, zapisane lokalizacje, wybór bieżącej oraz konfiguracja
 * i stan roboczy wtyczek backendu. Jeden mały plik JSON w DataStore; własne klasy zapisu oddzielają
 * format pliku od modeli domeny.
 */

@Serializable
internal data class StoredState(
    val settings: StoredSettings = StoredSettings(),
    val locations: List<StoredLocation> = emptyList(),
    /** Ostatnio ustalona lokalizacja z pozycji urządzenia. */
    val currentLocation: StoredLocation? = null,
    /** Język danych, w którym zapisano nazwę [currentLocation]. */
    val currentLocationLanguage: String? = null,
    /** Ostatnia lokalizacja oglądana bez zapisywania na liście. */
    val viewedLocation: StoredLocation? = null,
    /** Nadpisania wartości formularza konfiguracji per `backendId`. */
    val backendConfigs: Map<String, Map<String, String>> = emptyMap(),
    /** Wewnętrzny stan roboczy wtyczek per `backendId` (np. odzyskany klucz, mapowania tokenów). */
    val backendRuntimeState: Map<String, Map<String, String>> = emptyMap(),
    /** Metadane zaimportowanych z pliku niestandardowych dostawców (pliki leżą w `noBackupFilesDir`). */
    val customBackends: List<StoredCustomBackend> = emptyList(),
)

@Serializable
internal data class StoredCustomBackend(
    val backendId: String,
    val manifestId: String,
    val version: String,
    val displayName: String,
    val sha256: String,
    val storageKey: String,
    val importedAtEpochMilli: Long,
)

@Serializable
internal data class StoredSettings(
    val hourlyRange: String = HourlyRange.DAYS_15.name,
    val unitSystem: String? = null,
    val themeMode: String? = null,
    val uiScale: Float = UiScale.DEFAULT,
    val activeBackendId: String? = null,
)

@Serializable
internal data class StoredLocation(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String? = null,
    val adminDistrict: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val timeZone: String? = null,
    val providerKeys: Map<String, String> = emptyMap(),
)

internal object StoredStateSerializer : Serializer<StoredState> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: StoredState = StoredState()

    override suspend fun readFrom(input: InputStream): StoredState =
        try {
            json.decodeFromString(StoredState.serializer(), input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Nieczytelny plik stanu aplikacji", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Nieczytelny plik stanu aplikacji", e)
        }

    override suspend fun writeTo(t: StoredState, output: OutputStream) {
        output.write(json.encodeToString(StoredState.serializer(), t).encodeToByteArray())
    }
}

// Nieznane wartości z pliku (np. po cofnięciu wersji aplikacji) wracają do domyślnych.

internal fun StoredSettings.toDomain(): UserSettings {
    val defaults = UserSettings()
    return UserSettings(
        hourlyRange = parseStoredHourlyRange(hourlyRange) ?: defaults.hourlyRange,
        unitSystem = UnitSystem.entries.firstOrNull { it.name == unitSystem },
        themeMode = ThemeMode.entries.firstOrNull { it.name == themeMode } ?: defaults.themeMode,
        uiScale = UiScale.sanitize(uiScale),
        activeBackendId = activeBackendId?.takeIf { it.isNotBlank() },
    )
}

internal fun UserSettings.toStored() = StoredSettings(
    hourlyRange = hourlyRange.name,
    unitSystem = unitSystem?.name,
    themeMode = themeMode.name,
    uiScale = uiScale,
    activeBackendId = activeBackendId,
)

/** Obsługuje zarówno bieżące nazwy enuma (`DAYS_15`), jak i dawne wartości z pliku (`15day`). */
private fun parseStoredHourlyRange(raw: String): HourlyRange? =
    HourlyRange.entries.firstOrNull { it.name == raw } ?: when (raw) {
        "6hour" -> HourlyRange.HOURS_6
        "12hour" -> HourlyRange.HOURS_12
        "1day" -> HourlyRange.DAY_1
        "2day" -> HourlyRange.DAYS_2
        "3day" -> HourlyRange.DAYS_3
        "7day" -> HourlyRange.DAYS_7
        "10day" -> HourlyRange.DAYS_10
        "15day" -> HourlyRange.DAYS_15
        else -> null
    }

internal fun StoredLocation.toDomain() = Location(
    id = LocationId(id),
    name = name,
    geocode = Geocode(latitude, longitude),
    address = address,
    adminDistrict = adminDistrict,
    country = country,
    countryCode = countryCode,
    timeZone = timeZone,
    providerKeys = providerKeys,
)

internal fun Location.toStored() = StoredLocation(
    id = id.value,
    name = name,
    latitude = geocode.latitude,
    longitude = geocode.longitude,
    address = address,
    adminDistrict = adminDistrict,
    country = country,
    countryCode = countryCode,
    timeZone = timeZone,
    providerKeys = providerKeys,
)
