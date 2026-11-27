package emsoft.weather.feature.airquality.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.feature.airquality.presentation.AirQualityUiState

/* Podglądy ekranu jakości powietrza — do porównania z makietą. */

@Composable
private fun Screen(state: AirQualityUiState) {
    AirQualityScreen(uiState = state, onBack = {}, onRefresh = {}, onMessageShown = {})
}

@Preview(name = "Jakość powietrza — zła, dwa opisy", widthDp = 412, heightDp = 915, locale = "pl")
@Composable
private fun AirQualityPoorPreview() = Screen(AirQualitySampleStates.poor)

@Preview(name = "Jakość powietrza — dobra, nocą", widthDp = 412, heightDp = 915, locale = "pl")
@Composable
private fun AirQualityGoodPreview() = Screen(AirQualitySampleStates.good)

@Preview(name = "Jakość powietrza — brak danych", widthDp = 412, heightDp = 400, locale = "pl")
@Composable
private fun AirQualityNoDataPreview() = Screen(AirQualitySampleStates.noData)
