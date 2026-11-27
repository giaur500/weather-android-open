package emsoft.weather.core.ui.model

import androidx.compose.runtime.Immutable
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.ui.format.Measure

/*
 * Modele prezentacji współdzielone przez ekrany: gotowe napisy i liczby potrzebne do rysowania,
 * bez typów domeny. Kompozycje znają tylko te klasy.
 */

/** Miara, dla której istnieje ekran „godzina po godzinie". */
enum class MetricKind { PRECIPITATION, WIND, UV, HUMIDITY, PRESSURE, VISIBILITY }

/** Kolumna karty godzinowej. */
@Immutable
data class HourUi(
    /** Stały identyfikator pozycji (chwila prognozy), nie tekst do pokazania. */
    val id: String,
    /** `Teraz` albo godzina. */
    val time: String,
    val temperature: String,
    val glyph: WeatherGlyph,
    /** Opis warunków dla czytników ekranu. */
    val condition: String?,
    /** `null`, gdy opad nie jest przewidywany — pole zostaje puste. */
    val precipChance: String?,
    /** Temperatura gruntu (punktowa lub średnia); `null`, gdy brak danych. */
    val groundTemperature: String? = null,
    /** Minimalna temperatura gruntu (np. `grdtmp_min`); `null`, gdy brak danych. */
    val groundTemperatureMin: String? = null,
    /** Maksymalna temperatura gruntu (np. `grdtmp_max`); `null`, gdy brak danych. */
    val groundTemperatureMax: String? = null,
)

/** Kapsuła dnia w prognozie wielodniowej. */
@Immutable
data class DayUi(
    /** Data w zapisie ISO (`2026-11-20`) — identyfikator dnia także w nawigacji. */
    val id: String,
    val high: String,
    val low: String,
    val glyph: WeatherGlyph,
    val condition: String?,
    val precipChance: String?,
    /** `Dziś` albo skrót dnia tygodnia. */
    val dayName: String,
    /** `16.11` */
    val date: String,
)

enum class PrecipKind { RAIN, SNOW }

@Immutable
data class PrecipTileUi(val amount: Measure, val kind: PrecipKind)

@Immutable
data class WindTileUi(
    val speed: Measure,
    /** Skąd wieje, słownie (`płd.`). */
    val from: String?,
    /**
     * Obrót grotu strzałki w stopniach: dokąd wieje wiatr (0 = na północ, zgodnie z ruchem wskazówek
     * zegara) — wiatr południowy wieje z południa na północ, więc grot wskazuje północ. `null`, gdy
     * kierunek nieznany.
     */
    val arrowRotation: Float?,
)

@Immutable
data class SunTileUi(
    val sunrise: String?,
    val sunset: String?,
    /** Położenie słońca między wschodem (0) a zachodem (1); `null` poza dniem. */
    val progress: Float?,
)

/** Ekran „Wschód i zachód słońca": pory jednej doby; `null` = tej pory nie znamy albo nie występuje. */
@Immutable
data class SunDetailsUi(
    /** Świt cywilny: niebo zaczyna jaśnieć. */
    val dawn: String?,
    val sunrise: String?,
    val sunset: String?,
    /** Zmierzch cywilny: gaśnie resztka światła dziennego. */
    val dusk: String?,
    /**
     * Miejsce znacznika słońca na fali całej doby (0–1, jak oś pozioma grafiki): wschód w ¼,
     * zachód w ¾, noc na zboczach pod horyzontem. Tylko dla dnia bieżącego; `null` dla innych
     * dni i gdy słońce danego dnia nie wschodzi albo nie zachodzi.
     */
    val position: Float?,
    /** Kąt słońca nad horyzontem w chwili obserwacji, np. `13°`, nocą ujemny (`-23°`); `null` bez znacznika. */
    val elevation: String? = null,
    /** Czy słońce jest pod horyzontem (między zachodem a wschodem). */
    val belowHorizon: Boolean = false,
    /** Południe słoneczne: słońce najwyżej na niebie. */
    val solarNoon: String? = null,
    /** Maksymalny kąt słońca w południe słoneczne dla tego dnia i miejsca, np. `16°`. */
    val solarNoonElevation: String? = null,
    /** Od wschodu do zachodu, np. `8 godz. 32 min`; `null`, gdy brakuje którejś z tych pór. */
    val dayLength: String? = null,
    /** Od zachodu do wschodu następnego dnia; `null`, gdy brakuje którejś z tych pór. */
    val nightLength: String? = null,
)

@Immutable
data class UvTileUi(
    val index: String,
    val description: String?,
    /** Kategoria 0–4 (niski … ekstremalny). */
    val level: Int,
)

@Immutable
data class AirQualityTileUi(
    val caption: String,
    /** Położenie znacznika na pasku skali EAQI, 0–1. */
    val position: Float,
)

/**
 * Szczegóły jakości powietrza („Obecne warunki”): nagłówek z kategorią, znacznik na pasku skali
 * EAQI, główne zanieczyszczenie i opisy z serwisu.
 *
 * @param messages jeden opis bez grupy (gdy dla wszystkich jest ten sam) albo opisy dla grup
 */
@Immutable
data class AirQualityDetailsUi(
    val headline: String,
    val position: Float,
    val primaryPollutant: String?,
    val messages: List<AirQualityMessageUi>,
    /** Czy wartości pochodzą z europejskiej skali EAQI (decyduje o dodatkowym akapicie objaśnień). */
    val isEaqiScale: Boolean = true,
)

/** Dla kogo jest opis jakości powietrza. */
enum class AirQualityGroup { GENERAL, SENSITIVE }

/**
 * Opis jakości powietrza z serwisu.
 *
 * @param group `null` — opis wspólny dla wszystkich (bez etykiety); inaczej tekst zaczyna się małą
 *   literą, bo stoi po etykiecie („Ogólna populacja: postaraj się…”)
 */
@Immutable
data class AirQualityMessageUi(val group: AirQualityGroup?, val text: String)

@Immutable
data class VisibilityTileUi(val distance: Measure)

@Immutable
data class HumidityTileUi(
    val percent: String,
    /** Wilgotność jako ułamek 0–1 — wysokość fali. */
    val fraction: Float,
    val dewPoint: String?,
)

@Immutable
data class PressureTileUi(
    val value: Measure,
    /** Wypełnienie łuku 0–1 dla zakresu skali wskaźnika. */
    val fraction: Float,
    /** Ciśnienie na poziomie gruntu (stacyjne); `null`, gdy serwis podaje tylko zredukowane. */
    val surfaceValue: Measure? = null,
)

/** Kafelki ekranu; `null` oznacza, że dla kafelka nie ma danych i nie jest rysowany. */
@Immutable
data class TilesUi(
    val precipitation: PrecipTileUi? = null,
    val wind: WindTileUi? = null,
    val sun: SunTileUi? = null,
    val uv: UvTileUi? = null,
    val airQuality: AirQualityTileUi? = null,
    val visibility: VisibilityTileUi? = null,
    val humidity: HumidityTileUi? = null,
    val pressure: PressureTileUi? = null,
) {
    val isEmpty: Boolean
        get() = precipitation == null &&
            wind == null &&
            sun == null &&
            uv == null &&
            airQuality == null &&
            visibility == null &&
            humidity == null &&
            pressure == null
}

/** Kolumna wykresu miary: `Teraz` (z obserwacji) albo godzina prognozy. */
@Immutable
data class MetricHourUi(
    val id: String,
    /** `Teraz` albo godzina. */
    val time: String,
    val value: String,
    /** Opis przy wartości: kierunek wiatru (nad nią), szansa opadu (pod nią); `null`, gdy miara go nie ma. */
    val label: String? = null,
    /**
     * Wielkość znacznika 0–1. Opad, wiatr, ciśnienie, widoczność: wartość względem pozostałych
     * kolumn; wilgotność: sama wilgotność (wypełnienie kapsuły).
     */
    val level: Float,
    /** Warunki w tej godzinie — ikona nad wykresem opadu i pod wartością UV. */
    val glyph: WeatherGlyph? = null,
    /** Opis warunków dla czytników ekranu. */
    val condition: String? = null,
    /**
     * Obrót grota strzałki wiatru (dokąd wieje, 0 = północ) — tylko w kolumnie najsilniejszego
     * wiatru, jak na makiecie; w pozostałych `null`.
     */
    val arrowRotation: Float? = null,
    /** Kategoria indeksu UV 0–4 — kolor kreski. */
    val uvLevel: Int? = null,
    /** Druga wartość pod główną: poryw (wiatr), punkt rosy (wilgotność); `null`, gdy nie ma. */
    val secondary: String? = null,
)

/** Co mówi podpis karty miary. Wartości `TODAY_*` i `CURRENT` dotyczą dnia bieżącego. */
enum class MetricCaption {
    /** „Dzisiejsze opady" — suma doby. */
    TODAY_TOTAL,

    /** „Opady · czw., 19 lis". */
    DAY_TOTAL,

    /** „Dzisiejsza najwyższa wartość". */
    TODAY_HIGHEST,
    DAY_HIGHEST,

    /** „Dzisiejsza średnia". */
    TODAY_AVERAGE,
    DAY_AVERAGE,

    /** „Najniższa wartość · czw., 19 lis" (widoczność innego dnia). */
    DAY_LOWEST,

    /** „Obecne warunki" — z obserwacji. */
    CURRENT,
}

/** Dodatkowa informacja pod wartością karty — tylko gdy serwis ją podał. */
@Immutable
data class MetricExtraUi(val kind: MetricExtraKind, val value: String)

enum class MetricExtraKind {
    /** „Porywy do 34 km/godz." */
    GUSTS_UP_TO,

    /** „Punkt rosy teraz: 3°" */
    DEW_POINT_NOW,

    /** „Na poziomie gruntu: 1015 hPa" — ciśnienie stacyjne, gdy serwis je podaje. */
    SURFACE_PRESSURE_NOW,

    /** „Ostatnie 24 godz.: 0,3 mm" — opad zmierzony, z obserwacji. */
    PRECIP_LAST_24H,
}

/** Karta miary: podpis, wartość i dodatki. */
@Immutable
data class MetricSummaryUi(
    val caption: MetricCaption,
    /** Dzień w podpisie innego dnia (`czw., 19 lis`); `null` dla dnia bieżącego. */
    val date: String?,
    val value: Measure,
    /** Opis obok wartości (UV: `Niski`); `null`, gdy miara go nie ma. */
    val description: String? = null,
    val extras: List<MetricExtraUi> = emptyList(),
    /** Wypełnienie grafiki karty 0–1 (widoczność: fala, ciśnienie: wskaźnik); `null` = bez grafiki. */
    val fraction: Float? = null,
)

/**
 * Ekran szczegółów miary: karta z wartością ogólną i kolumny godzin. Dla widoczności
 * i ciśnienia karta pokazuje warunki bieżące, a godziny są w osobnej karcie.
 */
@Immutable
data class MetricDetailsUi(
    val kind: MetricKind,
    /** `null`, gdy o tej mierze w danym dniu nic nie wiadomo. */
    val summary: MetricSummaryUi?,
    /** Pusta, gdy prognoza godzinowa nie sięga tego dnia. */
    val hours: List<MetricHourUi>,
) {
    /** Godziny w osobnej karcie pod kartą warunków (makieta ma tylko warunki bieżące). */
    val hoursSeparate: Boolean get() = kind == MetricKind.VISIBILITY || kind == MetricKind.PRESSURE
}
