package emsoft.weather.feature.daily.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.feature.daily.presentation.DailyUiState

/* Podglądy ekranu w stanach z makiety — do porównania wzrokowego z projektem. */

@Composable
private fun Screen(state: DailyUiState) {
    DailyScreen(
        uiState = state,
        onBack = {},
        onRefresh = {},
        onDaySelected = {},
        onMetricClick = {},
        onSunClick = {},
        onMessageShown = {},
    )
}

@Preview(name = "Dni — noc", widthDp = 450, heightDp = 1240, locale = "pl")
@Composable
private fun DailyNightPreview() = Screen(DailySampleStates.friday)

@Preview(name = "Dni — dzień", widthDp = 450, heightDp = 1240, locale = "pl")
@Composable
private fun DailyDayPreview() = Screen(DailySampleStates.today)

@Preview(name = "Dni — bez danych godzinowych", widthDp = 450, heightDp = 1040, locale = "pl")
@Composable
private fun DailyWithoutHoursPreview() = Screen(DailySampleStates.withoutHours)
