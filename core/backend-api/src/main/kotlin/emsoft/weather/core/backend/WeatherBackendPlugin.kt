package emsoft.weather.core.backend

import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.ConfigValidationResult
import emsoft.weather.core.domain.model.ConnectionTestResult
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.ForecastQuery
import kotlinx.coroutines.flow.Flow

/**
 * Składnik prognozowy wtyczki backendu. Aplikacja decyduje KIEDY wywołać [refresh] ([RefreshMode.AUTO]
 * vs [RefreshMode.FORCE]), natomiast wtyczka decyduje JAK odświeżyć dane i jak wykorzystać cache.
 */
interface ForecastBackend {
    /** Obserwuje znormalizowaną prognozę z lokalnego cache; `null`, gdy jeszcze nic nie pobrano. */
    fun observeForecast(query: ForecastQuery): Flow<Forecast?>

    /** Odświeża dane dla [query] według trybu [mode]; błąd nie usuwa wcześniej zapisanego cache. */
    suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome
}

/** Wynik odwrotnego geokodowania (współrzędne → nazwa i metadane miejsca). */
sealed interface ReverseGeocodeOutcome {
    data class Found(val location: Location) : ReverseGeocodeOutcome

    /** Serwis nie zna opisu dla podanych współrzędnych — aplikacja użyje samych współrzędnych. */
    data object NotFound : ReverseGeocodeOutcome

    data class Failed(val error: WeatherError) : ReverseGeocodeOutcome
}

/** Opcjonalny składnik wyszukiwania miejscowości i odwrotnego geokodowania. */
interface GeocodingBackend {
    suspend fun search(query: String, languageTag: String): SearchOutcome

    suspend fun reverseGeocode(geocode: Geocode, languageTag: String): ReverseGeocodeOutcome
}

/** Opcjonalny składnik mapy pogodowej / radaru: lista warstw, legendy, oś czasu i reguły HTTP kafelków. */
interface RadarMapBackend {
    /** Warstwy mapy wspierane przez wtyczkę, w kolejności prezentacji (pierwsza = domyślna). */
    val supportedLayers: List<WeatherMapLayer>

    /** Opcjonalna reguła HTTP dla kafelków (nagłówki, zwijanie pustych PNG, short-circuit dla demo). */
    val tileHttpRule: TileHttpRule? get() = null

    /** Paleta i przedziały legendy warstwy; `null`, gdy brak legendy. */
    fun legend(layer: WeatherMapLayer): MapLegendSpec?

    suspend fun loadTimeline(layer: WeatherMapLayer, forceRefresh: Boolean = false): RadarTimelineOutcome
}

/**
 * Jednolity kontrakt każdej wtyczki backendu pogodowego. Wtyczka jest czystym modułem Kotlin/JVM
 * tworzonym przez fabrykę `create(env: BackendEnvironment)` — bez zależności od Androida czy Hilta.
 */
interface WeatherBackendPlugin {
    val descriptor: BackendDescriptor

    /** Wymagany składnik dostarczający prognozy. */
    val forecast: ForecastBackend

    /** Opcjonalny składnik wyszukiwania miast i nazw dla GPS (`null`, gdy brak geocodera). */
    val geocoding: GeocodingBackend? get() = null

    /** Opcjonalny składnik mapy i warstw radarowych (`null`, gdy backend nie oferuje map). */
    val radar: RadarMapBackend? get() = null

    /** Czy wtyczka obsługuje ręczny test połączenia z ekranu konfiguracji. */
    val supportsConnectionTest: Boolean get() = false

    /** Waliduje wartości pól formularza (efektywne, po uzupełnieniu domyślnych ze schematu). */
    fun validateConfig(values: Map<String, String>): ConfigValidationResult = ConfigValidationResult.Valid

    /** Czy wtyczka ma komplet wymaganej konfiguracji gotowy do pobierania danych. */
    fun isConfigured(values: Map<String, String>): Boolean = validateConfig(values) is ConfigValidationResult.Valid

    /** Wylicza status konfiguracji prezentowany na liście dostawców w Ustawieniach. */
    fun configStatus(overrides: Map<String, String>): BackendConfigStatus {
        if (descriptor.configSchema.isEmpty) return BackendConfigStatus.NOT_REQUIRED
        val effective = descriptor.configSchema.resolveValues(overrides)
        return if (isConfigured(effective)) BackendConfigStatus.CONFIGURED else BackendConfigStatus.REQUIRED_MISSING
    }

    /** Opcjonalny test połączenia wywoływany na niezapisanych jeszcze wartościach formularza. */
    suspend fun testConnection(values: Map<String, String>): ConnectionTestResult? = null

    /** Adres strony WWW źródła dla wskazanej lokalizacji; domyślnie [BackendAttribution.homepageUrl]. */
    fun forecastUrl(location: Location, languageTag: String): String? = descriptor.attribution.homepageUrl
}
