package emsoft.weather.core.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.component.DayPillsRow
import emsoft.weather.core.ui.component.HourlyCard
import emsoft.weather.core.ui.component.MetricHoursCard
import emsoft.weather.core.ui.component.MetricSummaryCard
import emsoft.weather.core.ui.component.SectionCard
import emsoft.weather.core.ui.component.SourceChip
import emsoft.weather.core.ui.component.TilesGrid
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.TilesUi

/* Podglądy wspólnych kompozycji na danych z makiet — do porównania wzrokowego z projektem. */

@Composable
private fun Cards(dark: Boolean, hours: List<HourUi>) {
    PreviewSurface(dark) {
        HourlyCard(hours)
        SectionCard(UiGlyph.CALENDAR, stringResource(R.string.ui_daily_forecast, SampleUi.days.size)) {
            DayPillsRow(SampleUi.days, onDayClick = {})
        }
        DayPillsRow(SampleUi.days, onDayClick = {}, selectedId = SampleUi.days[4].id)
        MetricSummaryCard(SampleUi.windDetails)
        MetricSummaryCard(SampleUi.precipitationDetails)
        MetricSummaryCard(SampleUi.visibilityDetails)
        MetricHoursCard(SampleUi.visibilityDetails)
    }
}

/** Tło i kolor treści takie jak na ekranie bez ilustracji nieba. */
@Composable
private fun PreviewSurface(dark: Boolean, content: @Composable () -> Unit) {
    WeatherTheme(darkTheme = dark) {
        val colors = WeatherThemeTokens.colors
        Surface(color = colors.background, contentColor = colors.onBackground) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

@Composable
private fun Tiles(dark: Boolean, tiles: TilesUi) {
    PreviewSurface(dark) {
        TilesGrid(tiles, onMetricClick = {})
        SourceChip(name = "Demo", onClick = {})
    }
}

@Preview(name = "Karty — noc", widthDp = 450, locale = "pl")
@Composable
private fun CardsNightPreview() = Cards(dark = true, hours = SampleUi.nightHours)

@Preview(name = "Karty — dzień", widthDp = 450, locale = "pl")
@Composable
private fun CardsDayPreview() = Cards(dark = false, hours = SampleUi.dayHours)

@Preview(name = "Kafelki — noc", widthDp = 450, locale = "pl")
@Composable
private fun TilesNightPreview() = Tiles(dark = true, tiles = SampleUi.nightTiles)

@Preview(name = "Kafelki — dzień", widthDp = 450, locale = "pl")
@Composable
private fun TilesDayPreview() = Tiles(dark = false, tiles = SampleUi.dayTiles)

@Preview(name = "Kafelki — tablet", widthDp = 840, locale = "pl")
@Composable
private fun TilesTabletPreview() = Tiles(dark = true, tiles = SampleUi.nightTiles)
