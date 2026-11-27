package emsoft.weather.feature.sun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import emsoft.weather.feature.sun.presentation.SunUiState

/* Podglądy ekranu w stanach z makiety — do porównania wzrokowego z projektem. */

@Composable
private fun Screen(state: SunUiState) {
    SunScreen(state, onBack = {}, onRefresh = {}, onMessageShown = {})
}

@Preview(name = "Słońce — noc", widthDp = 450, heightDp = 640, locale = "pl")
@Composable
private fun SunNightPreview() = Screen(SunSampleStates.night)

@Preview(name = "Słońce — dzień", widthDp = 450, heightDp = 640, locale = "pl")
@Composable
private fun SunDayPreview() = Screen(SunSampleStates.day)

@Preview(name = "Słońce — blisko południa", widthDp = 450, heightDp = 640, locale = "pl")
@Composable
private fun SunNearNoonPreview() = Screen(SunSampleStates.nearNoon)

@Preview(name = "Słońce — bez świtu i zmierzchu", widthDp = 450, heightDp = 520, locale = "pl")
@Composable
private fun SunWithoutTwilightPreview() = Screen(SunSampleStates.withoutTwilight)

@Preview(name = "Słońce — wąski ekran", widthDp = 320, heightDp = 640, locale = "pl")
@Composable
private fun SunNarrowPreview() = Screen(SunSampleStates.otherDay)
