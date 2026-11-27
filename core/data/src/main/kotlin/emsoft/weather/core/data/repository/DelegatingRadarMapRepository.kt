package emsoft.weather.core.data.repository

import emsoft.weather.core.data.backend.WeatherBackendRegistry
import emsoft.weather.core.domain.model.BackendConfigStatus
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.RadarTimelineOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.model.WeatherMapLayer
import emsoft.weather.core.domain.repository.RadarMapRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Repozytorium mapy pogodowej delegujące warstwy, legendy i oś czasu do aktywnej wtyczki. */
@Singleton
internal class DelegatingRadarMapRepository @Inject constructor(
    private val registry: WeatherBackendRegistry,
) : RadarMapRepository {

    override fun observeSupportedLayers(): Flow<List<WeatherMapLayer>> =
        registry.observeActivePlugin()
            .map { it.radar?.supportedLayers.orEmpty() }
            .distinctUntilChanged()

    override fun legend(layer: WeatherMapLayer): MapLegendSpec? =
        registry.currentActivePluginSync().radar?.legend(layer)

    override suspend fun loadPrecipitationTimeline(
        layer: WeatherMapLayer,
        forceRefresh: Boolean,
    ): RadarTimelineOutcome {
        val active = registry.currentActiveState()
        val radar = active.plugin.radar ?: return RadarTimelineOutcome.Unavailable
        if (layer !in radar.supportedLayers) return RadarTimelineOutcome.Unavailable
        if (active.status == BackendConfigStatus.REQUIRED_MISSING) {
            return RadarTimelineOutcome.Failed(WeatherError.ConfigurationRequired)
        }
        return radar.loadTimeline(layer, forceRefresh)
    }
}
