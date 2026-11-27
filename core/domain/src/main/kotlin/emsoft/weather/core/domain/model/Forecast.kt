package emsoft.weather.core.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

/*
 * Modele prognozy. Wartości liczbowe są w jednostkach metrycznych (°C, km/h, mm, hPa, km) —
 * tak są pobierane z API niezależnie od jednostek wyświetlania. Czasy to czas lokalny miejsca
 * prognozy (z przesunięciem strefy), nie czas telefonu. Teksty (warunki, opisy, kierunki wiatru)
 * przychodzą z API już w wybranym języku.
 */

enum class DayOrNight { DAY, NIGHT }

/** Rozdzielczość wpisu osi czasu: pełna godzina albo kwadrans. */
enum class Granularity { HOUR, QUARTER }

/**
 * Skąd pochodzą szczegóły wpisu (ciśnienie, punkt rosy, widzialność, UV, zachmurzenie, porywy):
 * z niego samego, z godziny obejmującej kwadrans albo z najbliższej dostępnej godziny.
 */
enum class DetailSource { SELF, HOUR, NEAREST_HOUR }

data class Wind(
    val speed: Double?,
    /** `null` oznacza brak istotnych porywów (API podaje je dopiero od ok. 26 km/h), nie brak danych. */
    val gust: Double? = null,
    val directionCardinal: String?,
    val directionDegrees: Int?,
    val phrase: String? = null,
)

data class SunTimes(val sunrise: OffsetDateTime?, val sunset: OffsetDateTime?)

data class Moon(
    val moonrise: OffsetDateTime?,
    val moonset: OffsetDateTime?,
    val phase: String?,
    val phaseCode: String?,
    val phaseDay: Int?,
)

/** Suma opadu z ostatnich 1, 6 i 24 godzin. */
data class Accumulation(val last1h: Double?, val last6h: Double?, val last24h: Double?)

data class TemperatureRange24h(
    val max: Double?,
    val min: Double?,
    val change: Double?,
    val maxSince7am: Double?,
)

/** Obserwacja bieżąca („stan na …"). */
data class CurrentConditions(
    val observedAt: OffsetDateTime?,
    val temperature: Double?,
    val feelsLike: Double?,
    val condition: String?,
    val conditionKind: WeatherCondition?,
    val dayOrNight: DayOrNight?,
    val cloudCover: Int?,
    val cloudCoverPhrase: String?,
    val cloudCeiling: Double?,
    val humidity: Int?,
    val dewPoint: Double?,
    val pressure: Double?,
    val pressureAltimeter: Double?,
    val pressureTrend: String?,
    val pressureChange: Double?,
    val visibility: Double?,
    val uvIndex: Int?,
    val uvDescription: String?,
    val wind: Wind,
    val precip: Accumulation,
    val snow: Accumulation,
    val temperature24h: TemperatureRange24h,
    val heatIndex: Double?,
    val windChill: Double?,
    val qualifier: String?,
    val sun: SunTimes,
    /** Ciśnienie na poziomie gruntu / stacji w hPa; `null`, gdy serwis podaje tylko zredukowane. */
    val surfacePressure: Double? = null,
    /** Temperatura powierzchni / gruntu (punktowa lub średnia) w °C; `null`, gdy brak danych. */
    val groundTemperature: Double? = null,
    /** Minimalna temperatura powierzchni / gruntu w °C. */
    val groundTemperatureMin: Double? = null,
    /** Maksymalna temperatura powierzchni / gruntu w °C. */
    val groundTemperatureMax: Double? = null,
)

/** Pora dnia lub nocy w prognozie dziennej. */
data class DayPart(
    val name: String?,
    val dayOrNight: DayOrNight?,
    val temperature: Double?,
    val condition: String?,
    val conditionKind: WeatherCondition?,
    val narrative: String?,
    val precipChance: Int?,
    val precipType: String?,
    val precipAmount: Double?,
    val snowAmount: Double?,
    val snowRange: String?,
    val humidity: Int?,
    val uvIndex: Int?,
    val uvDescription: String?,
    val cloudCover: Int?,
    val thunderCategory: String?,
    val qualifier: String?,
    val wind: Wind,
    val heatIndex: Double?,
    val windChill: Double?,
    /** Skala ryzyka burz serwisu (0 = brak, 1 = możliwe, 2+ = spodziewane albo silne). */
    val thunderIndex: Int? = null,
)

/**
 * Prognoza na dobę. [day] jest `null`, gdy pora dzienna już minęła (API przestaje ją podawać);
 * wtedy także [tempMax] dnia bieżącego bywa `null`.
 */
data class DailyForecast(
    val date: LocalDate,
    /** Prognozowane maksimum pory dziennej (7–19); `null`, gdy pora dzienna już minęła. */
    val tempMax: Double?,
    /** Prognozowane minimum nocy następującej po tym dniu (19–7). */
    val tempMin: Double?,
    /**
     * Maksimum i minimum doby kalendarzowej 00–24 — podawane zawsze, także po zmierzchu, ale
     * dla dnia bieżącego obejmują godziny, które już minęły (minimum to zwykle chłód minionej
     * nocy), a dla kolejnych dni mieszają dwie noce. Dlatego nie są pokazywane jako maks./min.
     */
    val calendarDayTempMax: Double? = null,
    val calendarDayTempMin: Double? = null,
    /** Prawdopodobieństwo opadu pory widocznej: dnia, a gdy minął — nocy. */
    val precipChance: Int?,
    val precipAmount: Double?,
    val snowAmount: Double?,
    /** Wiatr pory widocznej (bez porywów — endpoint dzienny ich nie zwraca). */
    val wind: Wind,
    val narrative: String?,
    val sun: SunTimes,
    val moon: Moon,
    val day: DayPart?,
    val night: DayPart?,
    /**
     * Opcjonalny rodzaj i opis warunków na poziomie całej doby — dla backendów, które nie dzielą
     * prognozy dziennej na 12-godzinne [day]/[night].
     */
    val conditionKind: WeatherCondition? = null,
    val conditionText: String? = null,
    val uvIndex: Int? = null,
    val humidity: Int? = null,
) {
    /** Pora, którą widać w skrócie dnia: dzienna, a gdy już minęła — nocna. */
    val visiblePart: DayPart? get() = day ?: night

    /** Rodzaj warunków dnia: z poziomu doby albo z widocznej pory dnia/nocy. */
    val effectiveConditionKind: WeatherCondition? get() = conditionKind ?: visiblePart?.conditionKind

    /** Opis słowny warunków dnia: z poziomu doby albo z widocznej pory dnia/nocy. */
    val effectiveConditionText: String? get() = conditionText ?: visiblePart?.condition

    /** Indeks UV doby: z poziomu doby albo z widocznej pory dnia/nocy. */
    val effectiveUvIndex: Int? get() = uvIndex ?: visiblePart?.uvIndex

    /** Wilgotność doby: z poziomu doby albo z widocznej pory dnia/nocy. */
    val effectiveHumidity: Int? get() = humidity ?: visiblePart?.humidity

    /**
     * Temperatura „Maks." do pokazania użytkownikowi: maksimum pory dziennej (po zmierzchu dnia
     * bieżącego w części serwisów `null`).
     */
    val highTemp: Double? get() = tempMax

    /** Temperatura „Min." do pokazania użytkownikowi: minimum doby/nocy. */
    val lowTemp: Double? get() = tempMin
}

/** Skala indeksu jakości powietrza zwracana przez backend. */
enum class AirQualityScale(val levels: Int) {
    /** Europejska skala EAQI (6 poziomów: 1–6). */
    EAQI(6),

    /** Amerykańska skala EPA AQI (6 pasm: 1–6, indeks 0–500). */
    US_EPA(6),

    /** Inna / ogólna skala kategoryczna. */
    GENERIC(6),
}

/**
 * Jakość powietrza. Domyślnie europejska skala [AirQualityScale.EAQI] (6 poziomów), ale model
 * obsługuje dowolną skalę kategoryczną z [maxCategoryIndex] poziomami.
 */
data class AirQuality(
    val index: Int?,
    /** Opis kategorii w języku danych, np. „Przeciętna". */
    val category: String?,
    /** Numer kategorii w skali `1..maxCategoryIndex` (1 = najlepsza jakość). */
    val categoryIndex: Int?,
    /** Główne zanieczyszczenie, np. `PM2.5`, `O3`. */
    val primaryPollutant: String?,
    /** Co jakość powietrza znaczy dla ogólnej populacji. */
    val generalMessage: String? = null,
    /** Co jakość powietrza znaczy dla osób wrażliwych. */
    val sensitiveMessage: String? = null,
    val scale: AirQualityScale = AirQualityScale.EAQI,
    val maxCategoryIndex: Int = scale.levels,
) {
    companion object {
        const val DEFAULT_CATEGORY_COUNT = 6
    }
}

/**
 * Świt i zmierzch cywilny jednej doby — chwile, gdy słońce jest 6° pod horyzontem.
 * Wartość `null` oznacza, że danego dnia zjawisko nie występuje (dzień albo noc polarna).
 */
data class Twilight(
    val date: LocalDate,
    val dawn: OffsetDateTime?,
    val dusk: OffsetDateTime?,
    /** Południe słoneczne: chwila, w której słońce stoi najwyżej (górowanie). */
    val solarNoon: OffsetDateTime? = null,
)

/** Wpis osi czasu: pełna godzina albo kwadrans. */
data class HourlyEntry(
    val time: OffsetDateTime,
    val granularity: Granularity,
    val detailSource: DetailSource?,
    val dayOrNight: DayOrNight?,
    val temperature: Double?,
    val feelsLike: Double?,
    val condition: String?,
    val conditionKind: WeatherCondition?,
    val precipChance: Int?,
    val precipType: String?,
    /** Ilość opadu w godzinie (dla kwadransa: z godziny, która go obejmuje). */
    val precipAmount: Double?,
    /** Intensywność opadu — tylko wpisy 15-minutowe. */
    val precipRate: Double?,
    val snowAmount: Double?,
    val snowRate: Double?,
    val humidity: Int?,
    val dewPoint: Double?,
    val cloudCover: Int?,
    val pressure: Double?,
    val uvIndex: Int?,
    val uvDescription: String?,
    val visibility: Double?,
    val wind: Wind,
    /** Ciśnienie na poziomie gruntu / stacji w hPa; `null`, gdy serwis podaje tylko zredukowane. */
    val surfacePressure: Double? = null,
    /** Temperatura powierzchni / gruntu (punktowa lub średnia) w °C; `null`, gdy brak danych. */
    val groundTemperature: Double? = null,
    /** Minimalna temperatura powierzchni / gruntu w °C. */
    val groundTemperatureMin: Double? = null,
    /** Maksymalna temperatura powierzchni / gruntu w °C. */
    val groundTemperatureMax: Double? = null,
)

/** Komentarz synoptyka / opis sytuacji barycznej udostępniany opcjonalnie przez dostawcę. */
data class SynopticCommentary(
    val id: String,
    val title: String,
    val body: String,
    val author: String? = null,
    val publishedAt: OffsetDateTime? = null,
    val source: String? = null,
    val sourceUrl: String? = null,
)

/** Kiedy dane ostatnio pobrano i do kiedy backend uznaje obserwację za aktualną. */
data class Freshness(val fetchedAt: Instant, val expiresAt: Instant?)

/** Komplet danych dla jednej lokalizacji. */
data class Forecast(
    val current: CurrentConditions?,
    val days: List<DailyForecast>,
    /** Pełne godziny, rosnąco. */
    val hours: List<HourlyEntry>,
    /** Wpisy 15-minutowe (ok. 7 godzin), rosnąco; puste, gdy ich nie pobrano. */
    val quarters: List<HourlyEntry>,
    val freshness: Freshness,
    /** `null`, gdy nie pobrano (zakres skrócony) albo serwis nie ma danych dla miejsca. */
    val airQuality: AirQuality? = null,
    /** Świt i zmierzch kolejnych dni od dnia bieżącego; puste, gdy nie pobrano. */
    val twilights: List<Twilight> = emptyList(),
    /**
     * Ostrzeżenia ogłoszone dla miejsca — także te, które już minęły albo jeszcze się nie zaczęły;
     * obowiązujące w danej chwili wybiera [activeAt].
     */
    val alerts: List<WeatherAlert> = emptyList(),
    /** Opcjonalny komentarz synoptyka; `null`, gdy dostawca go nie udostępnia. */
    val synopticCommentary: SynopticCommentary? = null,
) {
    val today: DailyForecast? get() = days.firstOrNull()

    /** Najbliższa godzina prognozy — stąd pochodzi „prawdopodobieństwo opadu teraz". */
    val nextHour: HourlyEntry? get() = hours.firstOrNull()
}
