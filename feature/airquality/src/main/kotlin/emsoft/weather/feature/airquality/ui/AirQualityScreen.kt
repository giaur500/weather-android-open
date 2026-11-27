package emsoft.weather.feature.airquality.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R as UiR
import emsoft.weather.core.ui.component.AirQualityScaleBar
import emsoft.weather.core.ui.component.CardShape
import emsoft.weather.core.ui.component.DETAIL_SCREEN_PADDING
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.RefreshableColumn
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.core.ui.model.AirQualityDetailsUi
import emsoft.weather.core.ui.model.AirQualityGroup
import emsoft.weather.feature.airquality.R
import emsoft.weather.feature.airquality.presentation.AirQualityUiState

/** Znaczniki testowe ekranu jakości powietrza. */
object AirQualityTestTags {
    const val CARD = "air_quality_card"
    const val HEADLINE = "air_quality_headline"
    const val SCALE = "air_quality_scale"
    const val POLLUTANT = "air_quality_pollutant"
    const val MESSAGE = "air_quality_message"
    const val ABOUT = "air_quality_about"
    const val NO_DATA = "air_quality_no_data"
}

/**
 * Ekran „Jakość powietrza” jak na makiecie: karta „Obecne warunki” — nagłówek z kategorią, pasek
 * skali EAQI ze znacznikiem, główne zanieczyszczenie i opisy z serwisu — a pod nią objaśnienia
 * indeksu. Bezstanowy: dostaje gotowy [AirQualityUiState] i zgłasza zdarzenia.
 */
@Composable
internal fun AirQualityScreen(
    uiState: AirQualityUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? AirQualityUiState.Content
    LocationScreenFrame(
        isNight = uiState.isNight,
        title = stringResource(UiR.string.ui_tile_air_quality),
        onBack = onBack,
        modifier = modifier,
        refreshError = content?.refreshError,
        onMessageShown = onMessageShown,
    ) {
        when (uiState) {
            is AirQualityUiState.Loading -> LoadingPane()
            is AirQualityUiState.Missing -> MessagePane(stringResource(R.string.air_quality_missing))
            is AirQualityUiState.Error -> MessagePane(
                errorMessage(uiState.error),
                onRetry = onRefresh,
                isRetrying = uiState.isRefreshing,
            )
            is AirQualityUiState.Content -> RefreshableColumn(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                horizontalPadding = DETAIL_SCREEN_PADDING,
            ) {
                Spacer(Modifier.height(4.dp))
                val details = uiState.details
                if (details == null) {
                    Text(
                        stringResource(R.string.air_quality_no_data),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag(AirQualityTestTags.NO_DATA),
                    )
                } else {
                    CurrentConditions(details)
                    About(includeEaqi = details.isEaqiScale)
                }
            }
        }
    }
}

/** Karta „Obecne warunki”: opis z serwisu na tle paska skali. */
@Composable
private fun CurrentConditions(details: AirQualityDetailsUi) {
    val colors = WeatherThemeTokens.colors
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(AirQualityTestTags.CARD),
        shape = CardShape,
        color = colors.card,
        contentColor = colors.onCard,
    ) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.air_quality_now), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Text(
                details.headline,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.testTag(AirQualityTestTags.HEADLINE),
            )
            AirQualityScaleBar(details.position, Modifier.fillMaxWidth().testTag(AirQualityTestTags.SCALE))
            details.primaryPollutant?.let { pollutant ->
                Text(
                    stringResource(R.string.air_quality_primary_pollutant, pollutant),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(AirQualityTestTags.POLLUTANT),
                )
            }
            details.messages.forEach { message ->
                val label = when (message.group) {
                    AirQualityGroup.GENERAL -> stringResource(R.string.air_quality_general)
                    AirQualityGroup.SENSITIVE -> stringResource(R.string.air_quality_sensitive)
                    null -> null
                }
                Text(
                    if (label == null) message.text else "$label ${message.text}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(AirQualityTestTags.MESSAGE),
                )
            }
        }
    }
}

/** Objaśnienia indeksu pod kartą — jak na makiecie; opis EAQI tylko dla europejskiej skali EAQI. */
@Composable
private fun About(includeEaqi: Boolean) {
    val paragraphs = if (includeEaqi) ABOUT_PARAGRAPHS else ABOUT_PARAGRAPHS_GENERIC
    Column(Modifier.padding(top = 10.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
        paragraphs.forEach {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(AirQualityTestTags.ABOUT),
            )
        }
    }
}

private val ABOUT_PARAGRAPHS_GENERIC = listOf(
    R.string.air_quality_about_index,
    R.string.air_quality_about_health,
)

private val ABOUT_PARAGRAPHS = ABOUT_PARAGRAPHS_GENERIC + R.string.air_quality_about_eaqi
