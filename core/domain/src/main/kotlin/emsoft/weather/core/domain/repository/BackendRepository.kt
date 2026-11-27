package emsoft.weather.core.domain.repository

import emsoft.weather.core.domain.model.ActiveBackendSnapshot
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.BackendSummary
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.CustomBackendImportOutcome
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.RemoveCustomBackendOutcome
import kotlinx.coroutines.flow.Flow

/**
 * Port zarządzania zarejestrowanymi wtyczkami backendu: lista dostępnych dostawców (wbudowanych
 * i niestandardowych z pliku), aktywny dostawca (atrybucja, możliwości i rewizja), edycja
 * konfiguracji oraz jednorazowy import i usuwanie niestandardowych wtyczek.
 */
interface BackendRepository {
    /** Czy ten wariant aplikacji obsługuje importowanie niestandardowych dostawców z pliku. */
    val supportsCustomBackends: Boolean get() = false

    /** Wszystkie wtyczki (wbudowane i niestandardowe) z ich statusem i zaznaczeniem aktywnej. */
    fun observeBackends(): Flow<List<BackendSummary>>

    /** Bieżąca aktywna wtyczka (przełącza się reaktywnie po wyborze w Ustawieniach albo zapisie konfiguracji). */
    fun observeActiveBackend(): Flow<ActiveBackendSnapshot>

    /** Przełącza aktywny backend na wskazany [id] (nieznany lub uszkodzony identyfikator jest pomijany). */
    suspend fun selectBackend(id: BackendId)

    /** Odczytuje efektywne wartości pól konfiguracji (domyślne ze schematu + nadpisania użytkownika). */
    suspend fun readConfig(id: BackendId): Map<String, String>

    /** Sprawdza poprawność wartości formularza bez ich zapisywania. */
    fun validateConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult

    /** Waliduje i — jeśli poprawne — zapisuje wartości konfiguracji wtyczki. */
    suspend fun saveConfig(id: BackendId, values: Map<String, String>): ConfigValidationResult

    /** Usuwa nadpisania użytkownika dla wtyczki (wraca do wartości domyślnych schematu). */
    suspend fun resetConfig(id: BackendId)

    /** Czy wtyczka udostępnia przycisk testu połączenia w ekranie konfiguracji. */
    fun supportsConnectionTest(id: BackendId): Boolean

    /** Testuje połączenie na podanych (jeszcze niezapisanych) wartościach formularza; `null`, gdy brak testu. */
    suspend fun testConnection(id: BackendId, values: Map<String, String>): ConnectionTestResult?

    /** Adres strony WWW aktywnego źródła danych dla lokalizacji albo `null`, gdy brak linku. */
    fun forecastUrl(location: Location, languageTag: String): String?

    /**
     * Jednorazowo importuje niestandardowego dostawcę z zawartości pliku (`.wplug` / `.zip`).
     * Przy istniejącej identycznej wersji (`manifestId@version`) i [overwriteSameVersion] = `false`
     * zwraca [CustomBackendImportOutcome.ConflictSameVersion] bez modyfikacji zapisanych danych.
     */
    suspend fun importCustomBackend(
        bytes: ByteArray,
        fileName: String? = null,
        overwriteSameVersion: Boolean = false,
    ): CustomBackendImportOutcome = CustomBackendImportOutcome.Failed(CustomBackendImportError.UNSUPPORTED)

    /** Usuwa nieaktywnego niestandardowego dostawcę razem z jego plikami, cache i konfiguracją. */
    suspend fun removeCustomBackend(id: BackendId): RemoveCustomBackendOutcome =
        RemoveCustomBackendOutcome.NOT_REMOVABLE
}
