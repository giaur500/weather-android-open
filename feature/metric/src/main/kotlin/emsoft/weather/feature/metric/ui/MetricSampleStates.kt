package emsoft.weather.feature.metric.ui

import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.preview.SampleUi
import emsoft.weather.feature.metric.presentation.MetricUiState

/** Przykładowe stany ekranu z makiety — wspólne dla podglądów i testów ekranu. */
internal object MetricSampleStates {
    /** Wiatr dziś, jak na makiecie. */
    val wind = MetricUiState.Content(
        kind = MetricKind.WIND,
        asOf = "08:40",
        isNight = false,
        details = SampleUi.windDetails,
        isRefreshing = false,
    )

    val precipitation = wind.copy(kind = MetricKind.PRECIPITATION, details = SampleUi.precipitationDetails)

    /** Widoczność: karta warunków bieżących, pod nią godziny w osobnej karcie. */
    val visibility = wind.copy(kind = MetricKind.VISIBILITY, details = SampleUi.visibilityDetails)

    val noData = wind.copy(kind = MetricKind.VISIBILITY, details = null)

    val staleData = wind.copy(refreshError = ErrorKind.NO_CONNECTION)

    val loading = MetricUiState.Loading(MetricKind.PRESSURE, isNight = false)

    val error = MetricUiState.Error(MetricKind.UV, ErrorKind.SERVER, isRefreshing = false)

    val missing = MetricUiState.Missing(MetricKind.HUMIDITY)
}
