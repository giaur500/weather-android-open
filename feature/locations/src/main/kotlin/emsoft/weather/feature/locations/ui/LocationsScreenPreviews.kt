package emsoft.weather.feature.locations.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.feature.locations.presentation.LocationsUiState
import emsoft.weather.feature.locations.presentation.SearchUiState

/* Podglądy ekranów w stanach z makiety — do porównania wzrokowego z projektem. */

@Composable
private fun List(state: LocationsUiState, dark: Boolean) {
    WeatherTheme(darkTheme = dark) {
        LocationsScreen(
            uiState = state,
            onOpenLocation = { _, _ -> },
            onOpenSearch = {},
            onOpenSettings = {},
            onRefresh = {},
            onRequestLocationPermission = {},
            onRemove = {},
            onUndoRemove = {},
            onReorder = {},
            onMessageShown = {},
        )
    }
}

@Composable
private fun Search(state: SearchUiState, dark: Boolean) {
    WeatherTheme(darkTheme = dark) {
        SearchScreen(state, onBack = {}, onQueryChange = {}, onSearch = {}, onResultClick = {}, onAddClick = {})
    }
}

@Preview(name = "Lista — jasna", widthDp = 450, heightDp = 946, locale = "pl")
@Composable
private fun LocationsLightPreview() = List(LocationsSampleStates.list, dark = false)

@Preview(name = "Lista — ciemna", widthDp = 450, heightDp = 946, locale = "pl")
@Composable
private fun LocationsDarkPreview() = List(LocationsSampleStates.permissionNeeded, dark = true)

@Preview(name = "Lista — z ostrzeżeniem", widthDp = 450, heightDp = 946, locale = "pl")
@Composable
private fun LocationsAlertPreview() = List(LocationsSampleStates.withAlert, dark = false)

@Preview(name = "Lista — tablet", widthDp = 900, heightDp = 700, locale = "pl")
@Composable
private fun LocationsTabletPreview() = List(LocationsSampleStates.list, dark = false)

/** Karta podniesiona do przestawienia: unosi się z cieniem nad sąsiednimi. */
@Preview(name = "Lista — karta podniesiona", widthDp = 450, heightDp = 240, locale = "pl")
@Composable
private fun LiftedCardPreview() {
    WeatherTheme(darkTheme = false) {
        Column(
            Modifier.background(WeatherThemeTokens.colors.background).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            LocationCard(LocationsSampleStates.saved[0], onClick = {})
            LocationCard(LocationsSampleStates.saved[3], onClick = {}, elevation = LIFTED_ELEVATION)
        }
    }
}

@Preview(name = "Szukanie — wyniki", widthDp = 450, heightDp = 420, locale = "pl")
@Composable
private fun SearchFoundPreview() = Search(LocationsSampleStates.searchFound, dark = false)

@Preview(name = "Szukanie — wyniki, ciemne", widthDp = 450, heightDp = 420, locale = "pl")
@Composable
private fun SearchFoundDarkPreview() = Search(LocationsSampleStates.searchFound, dark = true)

@Preview(name = "Szukanie — początek", widthDp = 450, heightDp = 300, locale = "pl")
@Composable
private fun SearchIdlePreview() = Search(LocationsSampleStates.searchIdle, dark = true)
