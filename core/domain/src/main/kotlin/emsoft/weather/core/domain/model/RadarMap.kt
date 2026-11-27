package emsoft.weather.core.domain.model

import java.time.Instant

/** Warstwa pogodowa dostępna na pełnoekranowej mapie (domyślnie [PRECIPITATION]). */
enum class WeatherMapLayer {
    PRECIPITATION,
    CLOUDS_AND_PRECIPITATION,
    TEMPERATURE,
    WIND,
    UV,
    WIND_GUST,
    TEMP_CHANGE,
    PRECIP_24H,
    SNOW_24H,
    SNOW_FORECAST,
    ROAD_WEATHER,
}

/**
 * Jedna klatka warstwy pogodowej (przeszła obserwacja albo prognoza) gotowa do nałożenia na mapę.
 *
 * @param timestamp chwila UTC, której dotyczy warstwa
 * @param tileUrlTemplate szablon URL kafelka XYZ z tokenami `{x}`, `{y}`, `{z}`
 * @param isForecast `true` dla klatki prognozy, `false` dla pomiaru / obserwacji
 * @param maxZoom maksymalny poziom przybliżenia natywnie dostępny z serwera kafelków
 */
data class RadarFrame(
    val timestamp: Instant,
    val tileUrlTemplate: String,
    val isForecast: Boolean,
    val maxZoom: Int,
)

/**
 * Uporządkowana rosnąco w czasie seria klatek opadów w kroku 15-minutowym.
 *
 * @param frames niepusta lista klatek od przeszłości do prognozy
 * @param initialFrameIndex indeks klatki „teraz” (najnowszej klatki `<=` chwili pobrania)
 * @param fetchedAt chwila pobrania metadanych serii
 */
data class RadarTimeline(
    val frames: List<RadarFrame>,
    val initialFrameIndex: Int,
    val fetchedAt: Instant,
) {
    init {
        require(frames.isNotEmpty()) { "RadarTimeline wymaga co najmniej jednej klatki" }
        require(initialFrameIndex in frames.indices) { "initialFrameIndex poza zakresem klatek" }
    }

    /** Klatka odpowiadająca chwili bieżącej (używana także w kafelku podglądu mapy). */
    val currentFrame: RadarFrame get() = frames[initialFrameIndex]
}

/** Wynik pobrania serii klatek opadów. */
sealed interface RadarTimelineOutcome {
    data class Ready(val timeline: RadarTimeline) : RadarTimelineOutcome

    /** Aktywny backend nie obsługuje mapy radarowej albo wskazanej warstwy. */
    data object Unavailable : RadarTimelineOutcome

    data class Failed(val error: WeatherError) : RadarTimelineOutcome
}
