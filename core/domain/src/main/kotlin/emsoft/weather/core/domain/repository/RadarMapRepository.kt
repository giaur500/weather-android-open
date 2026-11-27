package emsoft.weather.core.domain.repository

import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.WeatherMapLayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Źródło serii czasowych klatek warstw pogodowych (obserwacje + prognoza) oraz ich legend. */
interface RadarMapRepository {
    /** Dostępne warstwy mapy aktywnego backendu (pusta lista = brak obsługi mapy/radaru). */
    fun observeSupportedLayers(): Flow<List<WeatherMapLayer>> = flowOf(WeatherMapLayer.entries)

    /** Definicja legendy dla wybranej warstwy z aktywnego backendu; `null`, gdy warstwa jej nie ma. */
    fun legend(layer: WeatherMapLayer): MapLegendSpec? = null

    /**
     * Zwraca aktualną oś czasu dla wybranej warstwy [layer]. Przy [forceRefresh] = `false`
     * korzysta z pamięciowego cache'u serii, dzięki czemu przełączanie warstw i kafelek podglądu
     * nie powtarzają zapytań sieciowych o metadane.
     */
    suspend fun loadPrecipitationTimeline(
        layer: WeatherMapLayer = WeatherMapLayer.PRECIPITATION,
        forceRefresh: Boolean = false,
    ): RadarTimelineOutcome
}
