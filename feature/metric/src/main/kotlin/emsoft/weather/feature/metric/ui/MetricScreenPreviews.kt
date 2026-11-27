package emsoft.weather.feature.metric.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.feature.metric.presentation.MetricUiState

/* Podglądy ekranu w stanach z makiety — do porównania wzrokowego z projektem. */

@Composable
private fun Screen(state: MetricUiState) {
    MetricScreen(state, onBack = {}, onRefresh = {}, onMessageShown = {})
}

@Preview(name = "Wiatr — dzień", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun MetricDayPreview() = Screen(MetricSampleStates.wind)

@Preview(name = "Wiatr — noc", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun MetricNightPreview() = Screen(MetricSampleStates.wind.copy(isNight = true))

@Preview(name = "Opady", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun MetricPrecipitationPreview() = Screen(MetricSampleStates.precipitation)

@Preview(name = "Widoczność", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun MetricVisibilityPreview() = Screen(MetricSampleStates.visibility)
