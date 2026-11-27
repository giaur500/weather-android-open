package emsoft.weather.feature.daily.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.WeatherIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.component.DayPillsRow
import emsoft.weather.core.ui.component.HourlyCard
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.RefreshableColumn
import emsoft.weather.core.ui.component.SCREEN_PADDING
import emsoft.weather.core.ui.component.TilesGrid
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.daily.R
import emsoft.weather.feature.daily.presentation.DailyUiState
import emsoft.weather.feature.daily.presentation.SelectedDayUi
import emsoft.weather.core.ui.R as UiR

/** Znaczniki testowe ekranu prognozy wielodniowej. */
object DailyTestTags {
    const val DATE = "daily_date"
    const val LOCATION = "daily_location"
    const val HIGH = "daily_high"
    const val LOW = "daily_low"
    const val CONDITION = "daily_condition"
}

/**
 * Ekran prognozy wielodniowej: kapsuły dni, a pod nimi szczegóły zaznaczonego dnia.
 * Bezstanowy — dostaje gotowy [DailyUiState] i zgłasza zdarzenia.
 */
@Composable
internal fun DailyScreen(
    uiState: DailyUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDaySelected: (String) -> Unit,
    onMetricClick: (MetricKind) -> Unit,
    onSunClick: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? DailyUiState.Content
    LocationScreenFrame(
        isNight = uiState.isNight,
        // Liczba dni w tytule jest taka, ile dni podał serwis; bez danych tytuł jej nie ma.
        title = content?.let { stringResource(UiR.string.ui_daily_forecast, it.days.size) }
            ?: stringResource(UiR.string.ui_daily_forecast_unknown),
        subtitle = content?.asOf?.let { stringResource(UiR.string.ui_as_of, it) },
        onBack = onBack,
        modifier = modifier,
        refreshError = content?.refreshError,
        onMessageShown = onMessageShown,
    ) {
        when (uiState) {
            is DailyUiState.Loading -> LoadingPane()
            is DailyUiState.Missing -> MessagePane(stringResource(R.string.daily_missing))
            is DailyUiState.Error -> MessagePane(
                errorMessage(uiState.error),
                onRetry = onRefresh,
                isRetrying = uiState.isRefreshing,
            )
            is DailyUiState.Content -> DailyContent(uiState, onRefresh, onDaySelected, onMetricClick, onSunClick)
        }
    }
}

@Composable
private fun DailyContent(
    state: DailyUiState.Content,
    onRefresh: () -> Unit,
    onDaySelected: (String) -> Unit,
    onMetricClick: (MetricKind) -> Unit,
    onSunClick: () -> Unit,
) {
    val selected = state.selected
    // Pasek dni biegnie od krawędzi do krawędzi; pozostałe elementy mają zwykły margines.
    RefreshableColumn(isRefreshing = state.isRefreshing, onRefresh = onRefresh, horizontalPadding = 0.dp) {
        DayPillsRow(
            days = state.days,
            onDayClick = onDaySelected,
            selectedId = selected.id,
            contentPadding = PaddingValues(horizontal = SCREEN_PADDING),
            modifier = Modifier.padding(top = 4.dp),
        )
        DayHeader(selected, state.locationName, Modifier.padding(start = 42.dp, end = SCREEN_PADDING, top = 28.dp, bottom = 20.dp))
        if (selected.hours.isNotEmpty()) {
            HourlyCard(
                hours = selected.hours,
                initialIndex = selected.hoursStartIndex,
                scrollKey = selected.id,
                modifier = Modifier.padding(horizontal = SCREEN_PADDING),
            )
        }
        // Prognoza godzinowa nie musi sięgać do wybranego dnia: nie ma wtedy ani karty godzin,
        // ani przejść do ekranów godzinowych — zostają dane z prognozy dziennej.
        TilesGrid(
            tiles = selected.tiles,
            onMetricClick = onMetricClick.takeIf { selected.hours.isNotEmpty() },
            // Wschód i zachód słońca nie zależą od prognozy godzinowej.
            onSunClick = onSunClick,
            modifier = Modifier.padding(horizontal = SCREEN_PADDING),
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** Data, miejscowość, maksimum i minimum z ikoną oraz opis warunków zaznaczonego dnia. */
@Composable
private fun DayHeader(day: SelectedDayUi, locationName: String, modifier: Modifier = Modifier) {
    val colors = WeatherThemeTokens.colors
    val highDescription = stringResource(R.string.daily_high, day.high)
    val lowDescription = stringResource(R.string.daily_low, day.low)
    Column(modifier.fillMaxWidth()) {
        Text(day.date, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag(DailyTestTags.DATE))
        Spacer(Modifier.height(10.dp))
        Text(locationName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag(DailyTestTags.LOCATION))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.high,
                style = MaterialTheme.typography.displayMedium,
                maxLines = 1,
                modifier = Modifier.testTag(DailyTestTags.HIGH).semantics { contentDescription = highDescription },
            )
            Text(
                day.low,
                style = MaterialTheme.typography.displayMedium,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.testTag(DailyTestTags.LOW).semantics { contentDescription = lowDescription },
            )
            Spacer(Modifier.width(6.dp))
            WeatherIcon(day.glyph, Modifier.size(46.dp))
        }
        if (day.condition != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                day.condition,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag(DailyTestTags.CONDITION),
            )
        }
    }
}
