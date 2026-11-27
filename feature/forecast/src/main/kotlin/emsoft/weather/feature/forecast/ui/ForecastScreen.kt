package emsoft.weather.feature.forecast.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.SkyWeatherIcon
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.sky.SkyBackground
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.map.MapPreviewThumbnail
import emsoft.weather.core.ui.component.ActionPillBadge
import emsoft.weather.core.ui.component.ActionPillButton
import emsoft.weather.core.ui.component.AlertCard
import emsoft.weather.core.ui.component.DayPillsRow
import emsoft.weather.core.ui.component.HourlyCard
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.RefreshableLazyColumn
import emsoft.weather.core.ui.component.SectionCard
import emsoft.weather.core.ui.component.SourceChip
import emsoft.weather.core.ui.component.SynopticCommentaryCard
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.core.ui.component.tilesGridItems
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.forecast.R
import emsoft.weather.feature.forecast.presentation.ForecastUiState
import emsoft.weather.feature.forecast.presentation.NowUi
import emsoft.weather.feature.forecast.presentation.SaveUi
import emsoft.weather.core.ui.R as UiR

/** Znaczniki testowe ekranu szczegółów. */
object ForecastTestTags {
    const val CONDITION = "forecast_condition"
    const val TEMPERATURE = "forecast_temperature"
    const val HOURS_CARD = "forecast_hours_card"
    const val DAYS_CARD = "forecast_days_card"
    const val MAP_CARD = "forecast_map_card"
    const val TRENDS_CARD = "forecast_trends_card"
    const val SAVE = "forecast_save"
    const val SAVED = "forecast_saved"
}

/**
 * Ekran szczegółów prognozy. Bezstanowy: dostaje gotowy [ForecastUiState] i zgłasza zdarzenia.
 * Motyw zależy od pory doby w miejscu prognozy — nocą ciemny, w dzień jasny.
 */
@Composable
internal fun ForecastScreen(
    uiState: ForecastUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDayClick: (String) -> Unit,
    onMetricClick: (MetricKind) -> Unit,
    onSunClick: () -> Unit,
    onAirQualityClick: () -> Unit,
    onMapClick: () -> Unit,
    onMessageShown: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? ForecastUiState.Content
    LocationScreenFrame(
        isNight = uiState.isNight,
        title = when (uiState) {
            is ForecastUiState.Content -> uiState.locationName
            is ForecastUiState.Error -> uiState.locationName
            is ForecastUiState.Loading -> uiState.locationName.orEmpty()
            is ForecastUiState.Missing -> ""
        },
        subtitle = content?.asOf?.let { stringResource(UiR.string.ui_as_of, it) },
        onBack = onBack,
        modifier = modifier,
        refreshError = content?.refreshError,
        onMessageShown = onMessageShown,
        // Burzowe niebo jest ciemne także w dzień, więc nagłówek na nim musi być jasny.
        forceLightOnSky = content?.sky == SkyScene.STORM,
        background = { titleBarBottom, dark ->
            if (content != null) {
                // W ciemnym motywie dzienne niebo jest przyciemnione — bez jaskrawego okna.
                // Chmury, mgła i błyskawice zaczynają się pod paskiem tytułu — nazwa miejscowości
                // zawsze leży na czystym niebie.
                SkyBackground(
                    content.sky,
                    content.isNight,
                    Modifier.fillMaxSize(),
                    dimmed = dark && !content.isNight,
                    clearTop = titleBarBottom,
                )
            }
        },
        actions = content?.takeIf { it.save != SaveUi.NONE }?.let { shown ->
            { SaveAction(shown.save, shown.locationName, onSave) }
        },
    ) { lightOnSky ->
        when (uiState) {
            is ForecastUiState.Loading -> LoadingPane()
            is ForecastUiState.Missing -> MessagePane(stringResource(R.string.forecast_missing))
            is ForecastUiState.Error -> MessagePane(
                errorMessage(uiState.error),
                onRetry = onRefresh.takeUnless { uiState.error == ErrorKind.LOCATION_NOT_SUPPORTED },
                isRetrying = uiState.isRefreshing,
            )
            is ForecastUiState.Content ->
                ForecastContent(uiState, lightOnSky, onRefresh, onDayClick, onMetricClick, onSunClick, onAirQualityClick, onMapClick)
        }
    }
}

/** Pastylka „Zapisz" (jak „+" w wynikach wyszukiwania), a po zapisaniu znaczek „✓ Zapisano". */
@Composable
private fun SaveAction(save: SaveUi, locationName: String, onSave: () -> Unit) {
    when (save) {
        SaveUi.NONE -> Unit
        SaveUi.OFFERED -> ActionPillButton(
            onClick = onSave,
            contentDescription = stringResource(R.string.forecast_save_description, locationName),
            modifier = Modifier.testTag(ForecastTestTags.SAVE),
        ) {
            Text(stringResource(R.string.forecast_save), style = MaterialTheme.typography.labelLarge)
        }
        SaveUi.SAVED -> ActionPillBadge(
            contentDescription = stringResource(R.string.forecast_saved_description, locationName),
            modifier = Modifier.testTag(ForecastTestTags.SAVED),
        ) {
            UiIcon(UiGlyph.CHECK, Modifier.size(16.dp))
            Text(stringResource(R.string.forecast_saved), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ForecastContent(
    state: ForecastUiState.Content,
    lightOnSky: Boolean,
    onRefresh: () -> Unit,
    onDayClick: (String) -> Unit,
    onMetricClick: (MetricKind) -> Unit,
    onSunClick: () -> Unit,
    onAirQualityClick: () -> Unit,
    onMapClick: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    RefreshableLazyColumn(isRefreshing = state.isRefreshing, onRefresh = onRefresh) { contentWidth ->
        item(key = "now", contentType = "now") {
            NowHeader(state.now, lightOnSky, Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 28.dp))
        }
        // Ostrzeżenia, komentarz synoptyka, prognoza godzinowa, nadchodzące zmiany, prognoza wielodniowa.
        if (state.alerts.isNotEmpty()) {
            item(key = "alerts", contentType = "alerts") {
                AlertCard(state.alerts)
            }
        }
        state.synopticCommentary?.let { commentary ->
            item(key = "synoptic_commentary", contentType = "synoptic_commentary") {
                SynopticCommentaryCard(commentary)
            }
        }
        if (state.hours.isNotEmpty()) {
            item(key = "hours", contentType = "hours") {
                HourlyCard(state.hours, Modifier.testTag(ForecastTestTags.HOURS_CARD))
            }
        }
        state.trends?.let { trends ->
            item(key = "trends", contentType = "trends") {
                SectionCard(
                    icon = UiGlyph.TRENDS,
                    title = stringResource(R.string.forecast_trends_title),
                    modifier = Modifier.testTag(ForecastTestTags.TRENDS_CARD),
                    onClick = { onDayClick(trends.date) },
                ) {
                    Text(trends.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
        if (state.days.isNotEmpty()) {
            item(key = "days", contentType = "days") {
                SectionCard(
                    icon = UiGlyph.CALENDAR,
                    title = stringResource(UiR.string.ui_daily_forecast, state.days.size),
                    modifier = Modifier.testTag(ForecastTestTags.DAYS_CARD),
                ) {
                    DayPillsRow(state.days, onDayClick = onDayClick)
                }
            }
        }
        state.mapPreview?.let { preview ->
            item(key = "map", contentType = "map") {
                val darkMap = WeatherThemeTokens.colors.isDark
                SectionCard(
                    icon = UiGlyph.PIN,
                    title = stringResource(R.string.forecast_map_title),
                    modifier = Modifier.testTag(ForecastTestTags.MAP_CARD),
                    onClick = onMapClick,
                ) {
                    MapPreviewThumbnail(
                        geocode = preview.geocode,
                        darkTheme = darkMap,
                        radarFrame = preview.radarFrame,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(164.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
        }
        // Ekran godzinowy ma sens dopiero, gdy prognoza godzinowa jest pobrana.
        tilesGridItems(
            tiles = state.tiles,
            contentWidth = contentWidth,
            onMetricClick = onMetricClick.takeIf { state.hours.isNotEmpty() },
            onSunClick = onSunClick,
            onAirQualityClick = onAirQualityClick,
        )
        if (state.sourceName.isNotBlank()) {
            item(key = "source", contentType = "source") {
                SourceChip(
                    name = state.sourceName,
                    // Brak przeglądarki w urządzeniu nie może wywrócić ekranu.
                    onClick = state.sourceUrl?.let { url -> { runCatching { uriHandler.openUri(url) } } },
                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                )
            }
        }
    }
}

/** Nagłówek na tle nieba: warunki, wielka temperatura, odczuwalna oraz maksimum i minimum doby. */
@Composable
private fun NowHeader(now: NowUi, lightOnSky: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkyWeatherIcon(now.glyph, lightOnSky, Modifier.size(28.dp))
            if (now.condition != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    now.condition,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(ForecastTestTags.CONDITION),
                )
            }
        }
        Text(
            now.temperature,
            style = MaterialTheme.typography.displayLarge,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag(ForecastTestTags.TEMPERATURE),
        )
        if (now.feelsLike != null) {
            Text(stringResource(R.string.forecast_feels_like, now.feelsLike), style = MaterialTheme.typography.bodyLarge)
        }
        if (now.high != null && now.low != null) {
            Text(
                stringResource(R.string.forecast_high_low, now.high, now.low),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
