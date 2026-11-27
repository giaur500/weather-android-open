package emsoft.weather.core.domain.model

/** Stabilny identyfikator wtyczki backendu (unikalny w obrębie rejestru wtyczek). */
@JvmInline
value class BackendId(val value: String) {
    init {
        require(value.isNotBlank()) { "BackendId nie może być pusty" }
    }
}

/**
 * Przestrzeń nazw identyfikatorów niestandardowych dostawców wczytywanych z pliku.
 * Format `custom:<manifestId>@<version>` gwarantuje brak kolizji z dostawcami wbudowanymi
 * oraz pozwala współistnieć wielu wersjom tego samego dostawcy obok siebie.
 */
object CustomBackendIds {
    const val PREFIX: String = "custom:"
    private val SEGMENT_PATTERN = Regex("^[a-z0-9][a-z0-9._-]{0,47}$")

    fun isCustom(id: BackendId): Boolean = id.value.startsWith(PREFIX)

    fun isValidSegment(segment: String): Boolean = SEGMENT_PATTERN.matches(segment)

    fun create(manifestId: String, version: String): BackendId {
        val normId = manifestId.trim().lowercase()
        val normVer = version.trim().lowercase()
        require(isValidSegment(normId)) { "Nieprawidłowy identyfikator wtyczki: $manifestId" }
        require(isValidSegment(normVer)) { "Nieprawidłowa wersja wtyczki: $version" }
        return BackendId("$PREFIX$normId@$normVer")
    }
}

/** Pochodzenie wtyczki dostawcy danych pogodowych. */
sealed interface BackendOrigin {
    /** Wtyczka wkompilowana w aplikację (nie można jej usunąć). */
    data object BuiltIn : BackendOrigin

    /** Wtyczka niestandardowa zaimportowana z pliku (można ją usunąć, gdy nie jest aktywna). */
    data class Custom(
        val manifestId: String,
        val version: String,
        /** Niepuste, gdy zapisana wtyczka nie uruchomiła się przy starcie aplikacji (crash-guard). */
        val loadError: LocalizedText? = null,
    ) : BackendOrigin
}

/** Błąd podczas importu niestandardowego dostawcy z pliku. */
enum class CustomBackendImportError {
    UNSUPPORTED,
    FILE_TOO_LARGE,
    INVALID_ARCHIVE,
    MISSING_MANIFEST,
    INVALID_MANIFEST,
    UNSUPPORTED_API_VERSION,
    MISSING_ENTRY_SCRIPT,
    SCRIPT_LOAD_FAILED,
    STORAGE_FAILED,
}

/** Opis kolizji tej samej wersji (`manifestId@version`) przy imporcie pliku dostawcy. */
data class CustomBackendImportConflict(
    val backendId: BackendId,
    val manifestId: String,
    val version: String,
    val existingDisplayName: String,
    val incomingDisplayName: String,
)

/** Wynik próby zaimportowania niestandardowego dostawcy z pliku. */
sealed interface CustomBackendImportOutcome {
    data class Imported(
        val summary: BackendSummary,
        val overwritten: Boolean,
    ) : CustomBackendImportOutcome

    /** Istnieje już niestandardowy dostawca o tym samym `manifestId` i tej samej `version`. */
    data class ConflictSameVersion(
        val conflict: CustomBackendImportConflict,
    ) : CustomBackendImportOutcome

    data class Failed(
        val error: CustomBackendImportError,
        val detail: String? = null,
    ) : CustomBackendImportOutcome
}

/** Wynik próby usunięcia dostawcy z ustawień. */
enum class RemoveCustomBackendOutcome {
    /** Niestandardowy dostawca został usunięty razem ze swoimi plikami, cache i konfiguracją. */
    REMOVED,

    /** Dostawca jest aktualnie aktywny — najpierw trzeba przełączyć źródło na innego dostawcę. */
    IN_USE,

    /** Dostawca jest wbudowany albo nie istnieje — nie można go usunąć. */
    NOT_REMOVABLE,
}

/**
 * Tekst lokalizowalny w czystym Kotlinie (bez zależności od Android Resources): domyślnie po
 * angielsku, z opcjonalną mapą tłumaczeń po kodzie języka (`"pl"`, `"pl-pl"`, `"de"`, …).
 */
data class LocalizedText(
    val default: String,
    val translations: Map<String, String> = emptyMap(),
) {
    fun resolve(languageTag: String): String {
        val normalized = languageTag.trim().replace('_', '-').lowercase()
        if (normalized.isEmpty()) return default
        val primary = normalized.substringBefore('-')
        return translations[normalized]
            ?: translations[primary]
            ?: translations.entries.firstOrNull { it.key.lowercase() == normalized }?.value
            ?: translations.entries.firstOrNull { it.key.lowercase() == primary }?.value
            ?: default
    }

    companion object {
        fun of(en: String, pl: String): LocalizedText = LocalizedText(
            default = en,
            translations = mapOf("pl" to pl),
        )
    }
}

/** Atrybucja źródła danych pokazywana na dole ekranu prognozy. */
data class BackendAttribution(
    val displayName: String,
    val homepageUrl: String? = null,
)

/**
 * Deklaracja możliwości wtyczki backendu. Aplikacja dopasowuje interfejs do tego zbioru —
 * ukrywa niedostępne elementy (np. kartę GPS albo kafelek mapy) bez błędów i bez znajomości dostawcy.
 */
data class BackendCapabilities(
    val supportedHourlyRanges: Set<HourlyRange> = setOf(HourlyRange.DAY_1),
    /** Czy backend potrafi pobrać prognozę dla dowolnych współrzędnych (GPS). */
    val supportsCoordinatesForecast: Boolean = true,
    val supportsQuarters: Boolean = false,
    val supportsAirQuality: Boolean = false,
    val airQualityScale: AirQualityScale? = null,
    val supportsAlerts: Boolean = false,
    val supportsTwilight: Boolean = false,
    val supportsLocationSearch: Boolean = false,
    val supportsReverseGeocoding: Boolean = false,
    val mapLayers: List<WeatherMapLayer> = emptyList(),
)

/** Deklaratywny schemat formularza konfiguracji wystawiany przez wtyczkę. */
data class BackendConfigSchema(
    val fields: List<ConfigField> = emptyList(),
    /**
     * Czy użytkownik może edytować konfigurację wtyczki z poziomu Ustawień. Gdy `false`, aplikacja
     * ukrywa status konfiguracji i przycisk „Konfiguruj”, ignoruje nadpisania z magazynu i korzysta
     * wyłącznie z wkompilowanych wartości domyślnych ([defaultValues]).
     */
    val allowUserEdit: Boolean = fields.isNotEmpty(),
) {
    val isEmpty: Boolean get() = fields.isEmpty()

    /** Domyślne wartości wszystkich edytowalnych pól schematu. */
    fun defaultValues(): Map<String, String> = buildMap {
        fields.forEach { field ->
            when (field) {
                is ConfigField.Text -> put(field.key, field.defaultValue)
                is ConfigField.Toggle -> put(field.key, field.defaultValue.toString())
                is ConfigField.Select -> put(field.key, field.defaultValue)
                is ConfigField.Notice -> Unit
            }
        }
    }

    /** Scala domyślne wartości z nadpisaniami zapisanymi przez użytkownika. */
    fun resolveValues(overrides: Map<String, String>): Map<String, String> =
        defaultValues() + overrides

    companion object {
        val Empty = BackendConfigSchema()
    }
}

/** Pojedyncze pole deklaratywnego formularza konfiguracji wtyczki backendu. */
sealed interface ConfigField {
    val key: String
    val label: LocalizedText
    val description: LocalizedText?

    data class Text(
        override val key: String,
        override val label: LocalizedText,
        override val description: LocalizedText? = null,
        val placeholder: LocalizedText? = null,
        val defaultValue: String = "",
        val required: Boolean = false,
        /** Maskowanie wartości z możliwością podglądu (np. klucz API). */
        val secret: Boolean = false,
        val helpUrl: String? = null,
        val helpLinkLabel: LocalizedText? = null,
    ) : ConfigField

    data class Toggle(
        override val key: String,
        override val label: LocalizedText,
        override val description: LocalizedText? = null,
        val defaultValue: Boolean = false,
    ) : ConfigField

    data class Select(
        override val key: String,
        override val label: LocalizedText,
        override val description: LocalizedText? = null,
        val options: List<Option>,
        val defaultValue: String,
    ) : ConfigField {
        data class Option(val value: String, val label: LocalizedText)
    }

    /** Karta wyłącznie informacyjna (np. limity zapytań, licencja, odnośnik rejestracji). */
    data class Notice(
        override val key: String,
        override val label: LocalizedText,
        override val description: LocalizedText? = null,
        val linkUrl: String? = null,
        val linkLabel: LocalizedText? = null,
    ) : ConfigField
}

/** Status konfiguracji dostawcy prezentowany w Ustawieniach. */
enum class BackendConfigStatus {
    /** Wtyczka ma pusty formularz — przycisk „Konfiguruj” jest nieaktywny. */
    NOT_REQUIRED,

    /** Wtyczka ma formularz i wszystkie wymagane ustawienia są poprawne. */
    CONFIGURED,

    /** Wtyczka wymaga uzupełnienia konfiguracji (np. brak klucza API). */
    REQUIRED_MISSING,
}

sealed interface ConfigValidationResult {
    data object Valid : ConfigValidationResult

    data class Invalid(val fieldErrors: Map<String, LocalizedText>) : ConfigValidationResult
}

sealed interface ConnectionTestResult {
    data object Success : ConnectionTestResult

    data class Failed(val error: WeatherError) : ConnectionTestResult
}

/** Kompletna wizytówka wtyczki backendu. */
data class BackendDescriptor(
    val id: BackendId,
    val displayName: String,
    val description: LocalizedText? = null,
    val attribution: BackendAttribution,
    val capabilities: BackendCapabilities,
    val configSchema: BackendConfigSchema = BackendConfigSchema.Empty,
)

/** Pozycja na liście dostępnych wtyczek w Ustawieniach. */
data class BackendSummary(
    val descriptor: BackendDescriptor,
    val status: BackendConfigStatus,
    val isActive: Boolean,
    /** Czy użytkownik może otworzyć formularz konfiguracji tej wtyczki (z uwzględnieniem polityki aplikacji). */
    val isUserEditable: Boolean = !descriptor.configSchema.isEmpty && descriptor.configSchema.allowUserEdit,
    /** Pochodzenie wtyczki: wbudowana (nieusuwalna) albo niestandardowa z pliku. */
    val origin: BackendOrigin = BackendOrigin.BuiltIn,
)

/**
 * Migawka aktywnego backendu. [revision] zmienia się przy każdym przełączeniu backendu albo zapisie
 * konfiguracji aktywnego backendu — sygnalizuje ekranom konieczność odświeżenia danych.
 */
data class ActiveBackendSnapshot(
    val descriptor: BackendDescriptor,
    val status: BackendConfigStatus,
    val revision: Long,
)
