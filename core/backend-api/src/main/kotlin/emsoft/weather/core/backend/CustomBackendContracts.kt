package emsoft.weather.core.backend

import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.CustomBackendImportError
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * Opcjonalny interfejs dla dynamicznie ładowanych wtyczek (np. QuickJS) wymagających zwolnienia
 * zasobów natywnych po nadpisaniu lub usunięciu.
 */
interface CloseableBackendPlugin : WeatherBackendPlugin {
    fun close()
}

/**
 * Metadane trwale zapisanej niestandardowej wtyczki dostawcy (sam plik paczki leży w prywatnym
 * magazynie aplikacji pod [storageKey] i po imporcie nie zależy od pliku źródłowego).
 */
data class CustomBackendRecord(
    val backendId: BackendId,
    val manifestId: String,
    val version: String,
    val displayName: String,
    val sha256: String,
    val storageKey: String,
    val importedAt: Instant,
)

/**
 * Trwały magazyn zaimportowanych paczek niestandardowych dostawców (pliki w prywatnym katalogu
 * aplikacji + metadane w DataStore; implementuje `:core:storage`).
 */
interface CustomBackendPackageStore {
    val records: Flow<List<CustomBackendRecord>>

    suspend fun list(): List<CustomBackendRecord>

    suspend fun readPackageBytes(record: CustomBackendRecord): ByteArray?

    /** Atomowo zapisuje paczkę (nową lub nadpisującą istniejącą wersję) i jej metadane. */
    suspend fun savePackage(record: CustomBackendRecord, bytes: ByteArray)

    /** Usuwa plik paczki oraz jej wpis metadanych. */
    suspend fun deletePackage(backendId: BackendId)

    companion object {
        val Empty: CustomBackendPackageStore = object : CustomBackendPackageStore {
            override val records: Flow<List<CustomBackendRecord>> = kotlinx.coroutines.flow.flowOf(emptyList())
            override suspend fun list(): List<CustomBackendRecord> = emptyList()
            override suspend fun readPackageBytes(record: CustomBackendRecord): ByteArray? = null
            override suspend fun savePackage(record: CustomBackendRecord, bytes: ByteArray) = Unit
            override suspend fun deletePackage(backendId: BackendId) = Unit
        }
    }
}

/** Wynik walidacji i parsowania zewnętrznej paczki dostawcy (`.wplug` / `.zip`). */
sealed interface ParsedCustomBackend {
    data class Valid(
        val backendId: BackendId,
        val manifestId: String,
        val version: String,
        val descriptor: BackendDescriptor,
        val sha256: String,
        val allowedHosts: Set<String>,
        val createPlugin: (BackendEnvironment) -> WeatherBackendPlugin,
    ) : ParsedCustomBackend

    data class Invalid(
        val error: CustomBackendImportError,
        val detail: String? = null,
    ) : ParsedCustomBackend
}

/**
 * Silnik parsujący i uruchamiający zewnętrzne paczki dostawców (implementowany przez `:core:plugin-quickjs`).
 */
interface CustomBackendLoader {
    val isSupported: Boolean

    suspend fun parseAndValidate(bytes: ByteArray): ParsedCustomBackend

    companion object {
        /** Atrapa używana, gdy obsługa niestandardowych wtyczek jest wyłączona w buildzie. */
        val Unsupported: CustomBackendLoader = object : CustomBackendLoader {
            override val isSupported: Boolean = false
            override suspend fun parseAndValidate(bytes: ByteArray): ParsedCustomBackend =
                ParsedCustomBackend.Invalid(CustomBackendImportError.UNSUPPORTED)
        }
    }
}
