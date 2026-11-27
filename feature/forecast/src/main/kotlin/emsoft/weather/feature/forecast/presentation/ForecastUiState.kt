package emsoft.weather.feature.forecast.presentation

import androidx.compose.runtime.Immutable
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.RadarFrame
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.DayUi
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.SynopticCommentaryUi
import emsoft.weather.core.ui.model.TilesUi
import emsoft.weather.core.ui.model.TrendsUi

/*
 * Stan ekranu szczegółów jako model prezentacji: gotowe napisy i liczby, bez typów domeny.
 */

@Immutable
sealed interface ForecastUiState {
    /** Czy ekran ma motyw nocny; `null` = jeszcze nie wiadomo (wtedy według systemu). */
    val isNight: Boolean?

    /** Czekamy na pierwsze dane. */
    @Immutable
    data class Loading(override val isNight: Boolean? = null, val locationName: String? = null) : ForecastUiState

    /** Lokalizacji nie ma (została usunięta z listy). */
    @Immutable
    data class Missing(override val isNight: Boolean? = null) : ForecastUiState

    /** Nie ma żadnych danych, a pobranie się nie powiodło. */
    @Immutable
    data class Error(
        val locationName: String,
        val error: ErrorKind,
        val isRefreshing: Boolean,
        override val isNight: Boolean? = null,
    ) : ForecastUiState

    /** Są dane do pokazania — świeże albo z poprzedniego pobrania. */
    @Immutable
    data class Content(
        val locationName: String,
        /** Godzina stanu prognozy podana przez serwis („stan na…"); `null`, gdy obserwacji nie ma. */
        val asOf: String?,
        override val isNight: Boolean,
        val sky: SkyScene,
        val now: NowUi,
        /** Pusta, dopóki prognoza godzinowa nie została pobrana. */
        val hours: List<HourUi>,
        val days: List<DayUi>,
        val tiles: TilesUi,
        /** Nazwa aktywnego źródła danych wyświetlana na dole ekranu. */
        val sourceName: String,
        /** Strona serwisu z prognozą dla tego miejsca albo `null`, gdy źródło nie podaje linku. */
        val sourceUrl: String? = null,
        val isRefreshing: Boolean,
        /** Błąd ostatniego odświeżenia do jednorazowego zgłoszenia. */
        val refreshError: ErrorKind? = null,
        /** Przycisk „Zapisz" w pasku tytułu (miejscowość oglądana bez zapisania). */
        val save: SaveUi = SaveUi.NONE,
        /** Obowiązujące ostrzeżenia, od najwyższego stopnia; puste — karty nie ma. */
        val alerts: List<AlertUi> = emptyList(),
        /** Opcjonalny komentarz synoptyka; `null` — karty nie ma. */
        val synopticCommentary: SynopticCommentaryUi? = null,
        /** Nadchodzące zmiany pogody; `null` — w najbliższych dniach nic znaczącego. */
        val trends: TrendsUi? = null,
        /** Podgląd mapy pogody z lokalizacją i opcjonalną bieżącą klatką radaru. */
        val mapPreview: MapPreviewUi? = null,
    ) : ForecastUiState
}

/** Dane potrzebne do wyrenderowania statycznego podglądu mapy pogody na ekranie szczegółów. */
@Immutable
data class MapPreviewUi(
    val geocode: Geocode,
    val radarFrame: RadarFrame? = null,
)

/** Zapisywanie oglądanej miejscowości na liście z poziomu ekranu szczegółów. */
enum class SaveUi {
    /** Nic do pokazania: miejscowość była na liście od początku albo to aktualna lokalizacja. */
    NONE,

    /** Otwarta z wyników wyszukiwania bez zapisania — przycisk „Zapisz". */
    OFFERED,

    /** Zapisana przyciskiem z tego ekranu — znaczek „✓ Zapisano" w miejscu przycisku. */
    SAVED,
}

/** Warunki bieżące w nagłówku ekranu. */
@Immutable
data class NowUi(
    val condition: String?,
    val glyph: WeatherGlyph,
    val temperature: String,
    val feelsLike: String?,
    val high: String?,
    val low: String?,
)
