package emsoft.weather.feature.forecast.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.core.designsystem.theme.LocalAppDarkTheme
import emsoft.weather.feature.forecast.presentation.ForecastUiState

/* Podglądy ekranu w stanach z makiet — do porównania wzrokowego z projektem. */

@Composable
private fun Screen(state: ForecastUiState) {
    ForecastScreen(
        uiState = state,
        onBack = {},
        onRefresh = {},
        onDayClick = {},
        onMetricClick = {},
        onSunClick = {},
        onAirQualityClick = {},
        onMapClick = {},
        onMessageShown = {},
        onSave = {},
    )
}

@Preview(name = "Szczegóły — noc", widthDp = 450, heightDp = 1930, locale = "pl")
@Composable
private fun ForecastNightPreview() = Screen(ForecastSampleStates.night)

@Preview(name = "Szczegóły — dzień", widthDp = 450, heightDp = 1700, locale = "pl")
@Composable
private fun ForecastDayPreview() = Screen(ForecastSampleStates.day)

@Preview(name = "Szczegóły — deszcz w dzień", widthDp = 450, heightDp = 700, locale = "pl")
@Composable
private fun ForecastRainyDayPreview() = Screen(ForecastSampleStates.rainyDay)

@Preview(name = "Szczegóły — śnieg w nocy", widthDp = 450, heightDp = 700, locale = "pl")
@Composable
private fun ForecastSnowyNightPreview() = Screen(ForecastSampleStates.snowyNight)

/** Dzień w ciemnym motywie aplikacji: przyciemnione niebo i ciemne karty zamiast jaskrawego okna. */
@Preview(name = "Szczegóły — dzień w ciemnym motywie", widthDp = 450, heightDp = 1000, locale = "pl")
@Composable
private fun ForecastDayDarkThemePreview() {
    CompositionLocalProvider(LocalAppDarkTheme provides true) { Screen(ForecastSampleStates.day) }
}

@Preview(name = "Szczegóły — wynik wyszukiwania z „Zapisz”", widthDp = 450, heightDp = 400, locale = "pl")
@Composable
private fun ForecastSaveOfferedPreview() = Screen(ForecastSampleStates.saveOffered)

@Preview(name = "Szczegóły — po „Zapisz”", widthDp = 450, heightDp = 400, locale = "pl")
@Composable
private fun ForecastSavedPreview() = Screen(ForecastSampleStates.saved)

@Preview(name = "Szczegóły — trzy ostrzeżenia i zmiany", widthDp = 450, heightDp = 1100, locale = "pl")
@Composable
private fun ForecastAlertsPreview() = Screen(ForecastSampleStates.alerts)

@Preview(name = "Szczegóły — jedno ostrzeżenie", widthDp = 450, heightDp = 900, locale = "pl")
@Composable
private fun ForecastOneAlertPreview() = Screen(ForecastSampleStates.oneAlert)

@Preview(name = "Szczegóły — tablet", widthDp = 900, heightDp = 1100, locale = "pl")
@Composable
private fun ForecastTabletPreview() = Screen(ForecastSampleStates.night)

@Preview(name = "Szczegóły — wczytywanie", widthDp = 450, heightDp = 400, locale = "pl")
@Composable
private fun ForecastLoadingPreview() = Screen(ForecastSampleStates.loading)

@Preview(name = "Szczegóły — błąd", widthDp = 450, heightDp = 400, locale = "pl")
@Composable
private fun ForecastErrorPreview() = Screen(ForecastSampleStates.error)
