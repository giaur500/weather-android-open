package emsoft.weather.core.ui.mapper

import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.designsystem.theme.AlertLevel
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.DeviceFormatProvider
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.format.WeatherLabelsProvider
import emsoft.weather.core.ui.model.AirQualityDetailsUi
import emsoft.weather.core.ui.model.AlertBadgeUi
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.DayUi
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.core.ui.model.SynopticCommentaryUi
import emsoft.weather.core.ui.model.TilesUi
import emsoft.weather.core.ui.model.TrendsUi
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mapowanie prognozy z domeny na modele prezentacji współdzielone przez ekrany. Punktem
 * odniesienia „teraz" jest czas obserwacji — warstwa UI nie czyta zegara, więc ten sam stan
 * domeny daje zawsze ten sam obraz.
 */
class WeatherUiMapper(val format: WeatherFormatter) {

    private val alertMapper = AlertUiMapper(format)
    private val airQualityMapper = AirQualityUiMapper(format)
    private val sunMapper = SunUiMapper(format)
    private val tilesMapper = TilesUiMapper(format, sunMapper, airQualityMapper)
    private val metricMapper = MetricUiMapper(format, tilesMapper)

    /** Dzień bieżący w miejscu prognozy. */
    fun today(forecast: Forecast): LocalDate? =
        forecast.current?.observedAt?.toLocalDate() ?: forecast.today?.date

    /**
     * Dni prognozy od dnia bieżącego w miejscu prognozy. Przez kilka godzin po północy serwis
     * podaje na początku jeszcze dobę poprzednią (trwa jej noc) — na ekranie byłaby dniem „wczoraj".
     */
    fun upcomingDays(forecast: Forecast): List<DailyForecast> {
        val today = forecast.current?.observedAt?.toLocalDate() ?: return forecast.days
        return forecast.days.dropWhile { it.date < today }.ifEmpty { forecast.days }
    }

    /** Prognoza na dzień bieżący w miejscu prognozy — stąd maksimum, minimum i suma opadu doby. */
    fun todayForecast(forecast: Forecast): DailyForecast? = upcomingDays(forecast).firstOrNull()

    /**
     * „Maks." i „Min." dnia do nagłówka i kart lokalizacji: obie wartości albo żadna. Gdy dostawca
     * po zmierzchu nie zwraca już maksimum dnia bieżącego, wyświetlane jest „—" przy znanym minimum.
     */
    fun highLow(day: DailyForecast?): Pair<String, String>? =
        day?.takeIf { it.highTemp != null || it.lowTemp != null }
            ?.let { format.temperature(it.highTemp) to format.temperature(it.lowTemp) }

    /** Czy w miejscu prognozy jest noc — od tego zależy motyw ekranów lokalizacji. */
    fun isNight(forecast: Forecast): Boolean {
        val current = forecast.current ?: return forecast.nextHour?.dayOrNight == DayOrNight.NIGHT
        current.dayOrNight?.let { return it == DayOrNight.NIGHT }
        val at = current.observedAt ?: return false
        val sunrise = current.sun.sunrise ?: return false
        val sunset = current.sun.sunset ?: return false
        return at.isBefore(sunrise) || !at.isBefore(sunset)
    }

    fun sky(forecast: Forecast): SkyScene =
        WeatherIcons.sky(
            forecast.current?.conditionKind
                ?: forecast.nextHour?.conditionKind
                ?: todayForecast(forecast)?.effectiveConditionKind,
        )

    /**
     * Godzina, na którą serwis podaje stan pogody („stan na…"): czas bieżącej obserwacji, w czasie
     * miejsca prognozy jak wszystkie godziny na ekranie. `null`, gdy obserwacji nie ma.
     */
    fun asOf(forecast: Forecast): String? = forecast.current?.observedAt?.let(format::time)

    /** `Teraz` z obserwacji i najbliższe pełne godziny prognozy (prognoza wielodniowa, dzień bieżący). */
    fun nowAndHours(forecast: Forecast, count: Int = HOURS_AHEAD): List<HourUi> =
        (listOfNotNull(now(forecast)) + forecast.hours.take(count).map(::hour)).distinctBy { it.id }

    /**
     * Karta godzinowa ekranu szczegółów: `Teraz` z obserwacji, a dalej oś z domeny — wpisy co 15 minut,
     * dopóki serwis je podaje, potem pełne godziny — w horyzoncie [HOURS_AHEAD] godzin od pierwszego wpisu.
     * Bez osi (nic jeszcze nie pobrano) — same godziny.
     */
    fun nowAndTimeline(forecast: Forecast, timeline: List<HourlyEntry>): List<HourUi> {
        val start = timeline.firstOrNull()?.time ?: return nowAndHours(forecast)
        val end = start.plusHours(HOURS_AHEAD.toLong())
        return (listOfNotNull(now(forecast)) + timeline.filter { it.time.isBefore(end) }.map(::hour)).distinctBy { it.id }
    }

    private fun now(forecast: Forecast): HourUi? = forecast.current?.let { current ->
        HourUi(
            id = NOW_ID,
            time = format.nowLabel,
            temperature = format.temperature(current.temperature),
            glyph = WeatherIcons.glyph(current.conditionKind),
            condition = current.condition,
            precipChance = chance(forecast.nextHour?.precipChance),
            groundTemperature = current.groundTemperature?.let(format::temperature),
            groundTemperatureMin = current.groundTemperatureMin?.let(format::temperature),
            groundTemperatureMax = current.groundTemperatureMax?.let(format::temperature),
        )
    }

    /** Godziny wskazanej doby (w czasie miejsca prognozy). */
    fun hoursOfDay(forecast: Forecast, date: LocalDate): List<HourUi> =
        hoursOf(forecast.hours.filter { it.time.toLocalDate() == date })

    /** Mapowanie wcześniej wybranych godzin jednej doby. */
    fun hoursOf(dayHours: List<HourlyEntry>): List<HourUi> =
        dayHours.map(::hour).distinctBy { it.id }

    /** Kapsuły prognozy wielodniowej — wszystkie dni, które podaje serwis, od dnia bieżącego. */
    fun days(forecast: Forecast): List<DayUi> = days(upcomingDays(forecast), today(forecast))

    /** Mapowanie wcześniej wyznaczonych dni prognozy wielodniowej. */
    fun days(shown: List<DailyForecast>, today: LocalDate?): List<DayUi> =
        shown.map { day -> day(day, today) }.distinctBy { it.id }

    fun day(day: DailyForecast, today: LocalDate?): DayUi = DayUi(
        id = day.date.toString(),
        high = format.temperature(day.highTemp),
        low = format.temperature(day.lowTemp),
        glyph = WeatherIcons.glyph(day.effectiveConditionKind),
        condition = day.effectiveConditionText,
        precipChance = chance(day.precipChance),
        dayName = format.shortDay(day.date, today),
        date = format.shortDate(day.date),
    )

    /** Obowiązujące w chwili [now] ostrzeżenia do karty szczegółów — od najwyższego stopnia. */
    fun alerts(forecast: Forecast, now: Instant): List<AlertUi> = alertMapper.alerts(forecast, now)

    /** Najwyższe obowiązujące ostrzeżenie do karty miejscowości; `null`, gdy żadne nie obowiązuje. */
    fun alertBadge(forecast: Forecast, now: Instant): AlertBadgeUi? = alertMapper.alertBadge(forecast, now)

    /** Kafelek „Nadchodzące zmiany” — tylko, gdy w najbliższych dniach pogoda znacząco się zmienia. */
    fun trends(forecast: Forecast): TrendsUi? = alertMapper.trends(forecast, today(forecast))

    /** Komentarz synoptyka udostępniany przez serwis; `null`, gdy brak. */
    fun synopticCommentary(forecast: Forecast): SynopticCommentaryUi? = alertMapper.synopticCommentary(forecast)

    /** Kafelki ekranu szczegółów: stan bieżący, a dla opadu suma doby. */
    fun currentTiles(forecast: Forecast): TilesUi = tilesMapper.currentTiles(forecast, todayForecast(forecast))

    /**
     * Kafelki wybranego dnia: suma opadu, najsilniejszy wiatr, słońce, najwyższy indeks UV
     * i wilgotność. Wiatr i UV pochodzą z godzin tej doby, a gdy prognoza godzinowa do niej nie
     * sięga — z prognozy dziennej.
     */
    fun dayTiles(forecast: Forecast, day: DailyForecast): TilesUi =
        dayTiles(forecast, day, forecast.hours.filter { it.time.toLocalDate() == day.date })

    /** Wariant [dayTiles] przyjmujący już odfiltrowane godziny doby. */
    fun dayTiles(forecast: Forecast, day: DailyForecast, dayHours: List<HourlyEntry>): TilesUi =
        tilesMapper.dayTiles(forecast, day, dayHours)

    /**
     * Pory słońca dla dnia [date] (bez daty — dla dnia bieżącego). Wschód i zachód pochodzą z tego
     * samego źródła co kafelek słońca, świt, zmierzch i południe słoneczne z danych
     * astronomicznych; czego serwis nie podał, tego na ekranie nie ma. Południe bez danych
     * astronomicznych to środek między wschodem a zachodem. Długość dnia: od wschodu do zachodu;
     * nocy: od zachodu do wschodu następnego dnia (bez niego — reszta doby). `null`, gdy o słońcu
     * tego dnia nic nie wiadomo.
     *
     * Dla dnia bieżącego znacznik słońca stoi tam, gdzie słońce jest w chwili obserwacji — także
     * nocą, pod horyzontem — a obok niego kąt nad horyzontem liczony z [geocode] (bez współrzędnych
     * znacznik jest, ale bez kąta).
     */
    fun sunDetails(forecast: Forecast, date: LocalDate?, geocode: Geocode? = null): SunDetailsUi? =
        sunMapper.details(forecast, date, today(forecast), geocode)

    /**
     * Ekran szczegółów miary dla dnia [date] (bez daty albo dla dnia bieżącego — doba od teraz):
     * karta z wartością ogólną i kolumny godzin. Dzień bieżący zaczyna się kolumną `Teraz` z
     * obserwacji i obejmuje [HOURS_AHEAD] godzin naprzód, inny dzień — swoje godziny. `null`, gdy
     * prognoza godzinowa nie sięga tego dnia albo nie zawiera tej miary.
     */
    fun metricDetails(forecast: Forecast, kind: MetricKind, date: LocalDate?): MetricDetailsUi? =
        metricMapper.details(forecast, kind, date, today(forecast), todayForecast(forecast))

    /** Szczegóły jakości powietrza na ekran po stuknięciu w kafel; `null`, gdy serwis jej nie podał. */
    fun airQualityDetails(forecast: Forecast): AirQualityDetailsUi? = airQualityMapper.details(forecast)

    private fun hour(entry: HourlyEntry) = HourUi(
        id = entry.time.toString(),
        time = format.hour(entry.time),
        temperature = format.temperature(entry.temperature),
        glyph = WeatherIcons.glyph(entry.conditionKind),
        condition = entry.condition,
        precipChance = chance(entry.precipChance),
        groundTemperature = entry.groundTemperature?.let(format::temperature),
        groundTemperatureMin = entry.groundTemperatureMin?.let(format::temperature),
        groundTemperatureMax = entry.groundTemperatureMax?.let(format::temperature),
    )

    /** Szansa opadu do pokazania; zero zostawia pole puste, jak na makiecie. */
    private fun chance(percent: Int?): String? = percent?.takeIf { it > 0 }?.let(format::percent)

    companion object {
        /** Identyfikator kolumny `Teraz` na karcie godzinowej. */
        const val NOW_ID = "now"

        /** Ile godzin naprzód pokazuje karta godzinowa i seria miary dla dnia bieżącego. */
        const val HOURS_AHEAD = 24

        /** Zakres skali wskaźnika ciśnienia w hPa. */
        const val PRESSURE_SCALE_MIN = 950.0
        const val PRESSURE_SCALE_MAX = 1050.0

        /** Wschód i zachód na schematycznej fali doby (ułamki szerokości grafiki). */
        const val SUNRISE_POSITION = 0.25f
        const val SUNSET_POSITION = 0.75f

        /** Próg pełnego wypełnienia grafiki widoczności w km (powyżej tej wartości widoczność jest bardzo dobra). */
        const val VISIBILITY_SCALE_MAX = 16.0

        /** Kategoria indeksu UV 0–4: niski (0–2), średni (3–5), wysoki (6–7), bardzo wysoki (8–10), ekstremalny. */
        fun uvLevel(index: Int): Int = when {
            index <= 2 -> 0
            index <= 5 -> 1
            index <= 7 -> 2
            index <= 10 -> 3
            else -> 4
        }

        /** Położenie znacznika na pasku jakości powietrza (0–1): środek odcinka poziomu `1..levels`. */
        fun airQualityPosition(level: Int, levels: Int = AirQuality.DEFAULT_CATEGORY_COUNT): Float {
            val count = levels.coerceAtLeast(1)
            return (level.coerceIn(1, count) - 0.5f) / count
        }
    }
}

/** Tworzy mapowanie dla bieżących ustawień: języka interfejsu, zegara urządzenia i wybranych jednostek. */
@Singleton
class WeatherUiMapperFactory @Inject constructor(
    private val labels: WeatherLabelsProvider,
    private val device: DeviceFormatProvider,
) {
    private data class CacheKey(val device: DeviceFormat, val units: UnitSystem)

    @Volatile
    private var cached: Pair<CacheKey, WeatherUiMapper>? = null

    fun create(settings: UserSettings): WeatherUiMapper = create(settings.unitSystem)

    fun create(unitSystem: UnitSystem?): WeatherUiMapper {
        val deviceFormat = device.current()
        val units = unitSystem ?: deviceFormat.regionUnits
        val key = CacheKey(deviceFormat, units)
        cached?.let { (cachedKey, mapper) ->
            if (cachedKey == key) return mapper
        }
        return WeatherUiMapper(WeatherFormatter(labels.labels(), deviceFormat, units)).also {
            cached = key to it
        }
    }
}

/** Barwa karty ostrzeżenia według stopnia — czerwony to najwyższy, jak w MeteoAlarm. */
val AlertSeverity.level: AlertLevel
    get() = when (this) {
        AlertSeverity.EXTREME -> AlertLevel.RED
        AlertSeverity.SEVERE -> AlertLevel.ORANGE
        AlertSeverity.MODERATE, AlertSeverity.MINOR, AlertSeverity.UNKNOWN -> AlertLevel.YELLOW
    }
