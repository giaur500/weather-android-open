package emsoft.weather.feature.metric.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import emsoft.weather.core.ui.component.DETAIL_SCREEN_PADDING
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.MetricHoursCard
import emsoft.weather.core.ui.component.MetricSummaryCard
import emsoft.weather.core.ui.component.RefreshableColumn
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.feature.metric.R
import emsoft.weather.feature.metric.presentation.MetricUiState
import emsoft.weather.core.ui.R as UiR

/** Znaczniki testowe ekranu godzinowego. */
object MetricTestTags {
    const val ABOUT = "metric_about"
    const val NO_DATA = "metric_no_data"
}

/**
 * Ekran szczegółów miary w kolejności z makiet: najpierw informacja ogólna (karta z wartością
 * doby albo warunkami bieżącymi), pod nią dane szczegółowe (godziny — w karcie albo, dla
 * widoczności i ciśnienia, w osobnej karcie), na końcu tekst informacyjny. Bezstanowy — dostaje
 * gotowy [MetricUiState] i zgłasza zdarzenia.
 */
@Composable
internal fun MetricScreen(
    uiState: MetricUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? MetricUiState.Content
    LocationScreenFrame(
        isNight = uiState.isNight,
        title = stringResource(titleOf(uiState.kind)),
        subtitle = content?.asOf?.let { stringResource(UiR.string.ui_as_of, it) },
        onBack = onBack,
        modifier = modifier,
        refreshError = content?.refreshError,
        onMessageShown = onMessageShown,
    ) {
        when (uiState) {
            is MetricUiState.Loading -> LoadingPane()
            is MetricUiState.Missing -> MessagePane(stringResource(R.string.metric_missing))
            is MetricUiState.Error -> MessagePane(
                errorMessage(uiState.error),
                onRetry = onRefresh,
                isRetrying = uiState.isRefreshing,
            )
            is MetricUiState.Content -> RefreshableColumn(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                horizontalPadding = DETAIL_SCREEN_PADDING,
            ) {
                Spacer(Modifier.height(4.dp))
                val details = uiState.details
                if (details != null) {
                    MetricSummaryCard(details, Modifier.fillMaxWidth())
                    if (details.hoursSeparate && details.hours.isNotEmpty()) {
                        MetricHoursCard(details, Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                } else {
                    Text(
                        stringResource(R.string.metric_no_data),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag(MetricTestTags.NO_DATA),
                    )
                }
                About(uiState.kind)
            }
        }
    }
}

/** Tytuł ekranu — taki sam jak nagłówek kafelka, z którego się go otwiera. */
@StringRes
private fun titleOf(kind: MetricKind): Int = when (kind) {
    MetricKind.PRECIPITATION -> UiR.string.ui_tile_precipitation
    MetricKind.WIND -> UiR.string.ui_tile_wind
    MetricKind.UV -> UiR.string.ui_tile_uv
    MetricKind.HUMIDITY -> UiR.string.ui_tile_humidity
    MetricKind.PRESSURE -> UiR.string.ui_tile_pressure
    MetricKind.VISIBILITY -> UiR.string.ui_tile_visibility
}

/** Akapit tekstu informacyjnego; [title] — pogrubiony początek (kategorie indeksu UV). */
private data class Paragraph(@StringRes val text: Int, @StringRes val title: Int? = null)

/** Tekst informacyjny na końcu ekranu, akapit po akapicie. */
@Composable
private fun About(kind: MetricKind) {
    Column(
        modifier = Modifier.padding(top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        paragraphsOf(kind).forEach { paragraph ->
            val title = paragraph.title?.let { stringResource(it) }
            val text = stringResource(paragraph.text)
            Text(
                text = buildAnnotatedString {
                    if (title != null) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(title) }
                        append(" ")
                    }
                    append(text)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag(MetricTestTags.ABOUT),
            )
        }
    }
}

private val PRECIPITATION_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_precipitation_1),
    Paragraph(R.string.metric_about_precipitation_2),
)
private val WIND_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_wind_1),
    Paragraph(R.string.metric_about_wind_2),
)
private val UV_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_uv_1),
    Paragraph(R.string.metric_about_uv_2),
    Paragraph(R.string.metric_about_uv_low, title = R.string.metric_about_uv_low_title),
    Paragraph(R.string.metric_about_uv_mid, title = R.string.metric_about_uv_mid_title),
    Paragraph(R.string.metric_about_uv_high, title = R.string.metric_about_uv_high_title),
)
private val HUMIDITY_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_humidity_1),
    Paragraph(R.string.metric_about_humidity_2),
)
private val PRESSURE_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_pressure_1),
    Paragraph(R.string.metric_about_pressure_2),
)
private val VISIBILITY_PARAGRAPHS = listOf(
    Paragraph(R.string.metric_about_visibility_1),
)

private fun paragraphsOf(kind: MetricKind): List<Paragraph> = when (kind) {
    MetricKind.PRECIPITATION -> PRECIPITATION_PARAGRAPHS
    MetricKind.WIND -> WIND_PARAGRAPHS
    MetricKind.UV -> UV_PARAGRAPHS
    MetricKind.HUMIDITY -> HUMIDITY_PARAGRAPHS
    MetricKind.PRESSURE -> PRESSURE_PARAGRAPHS
    MetricKind.VISIBILITY -> VISIBILITY_PARAGRAPHS
}
