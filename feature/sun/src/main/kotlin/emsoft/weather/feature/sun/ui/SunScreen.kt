package emsoft.weather.feature.sun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R as UiR
import emsoft.weather.core.ui.component.CardShape
import emsoft.weather.core.ui.component.DETAIL_SCREEN_PADDING
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.LocationScreenFrame
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.RefreshableColumn
import emsoft.weather.core.ui.component.SunPathCanvas
import emsoft.weather.core.ui.component.SunPathColors
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.feature.sun.R
import emsoft.weather.feature.sun.presentation.SunUiState

/** Znaczniki testowe ekranu słońca. */
object SunTestTags {
    const val CARD = "sun_card"
    const val TIME = "sun_time"
    const val ABOUT = "sun_about"
    const val NO_DATA = "sun_no_data"
    const val LENGTHS = "sun_lengths"
    const val GRAPHIC = "sun_graphic"
}

private val GRAPHIC_HEIGHT = 219.dp

/** Położenie horyzontu i wysokość fali na grafice (ułamki jej wysokości), zmierzone na makiecie. */
private const val GRAPHIC_HORIZON = 0.46f
private const val GRAPHIC_AMPLITUDE = 0.274f

/**
 * Ekran „Wschód i zachód słońca": grafika drogi słońca z południem słonecznym, godziny pór dnia,
 * pod nimi długość dnia i nocy, a na końcu objaśnienia pór. Bezstanowy — dostaje gotowy
 * [SunUiState] i zgłasza zdarzenia. Pory, których serwis nie podał albo które danego dnia nie
 * występują, nie są pokazywane.
 */
@Composable
internal fun SunScreen(
    uiState: SunUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? SunUiState.Content
    LocationScreenFrame(
        isNight = uiState.isNight,
        title = stringResource(UiR.string.ui_tile_sun),
        subtitle = content?.date,
        onBack = onBack,
        modifier = modifier,
        refreshError = content?.refreshError,
        onMessageShown = onMessageShown,
    ) {
        when (uiState) {
            is SunUiState.Loading -> LoadingPane()
            is SunUiState.Missing -> MessagePane(stringResource(R.string.sun_missing))
            is SunUiState.Error -> MessagePane(
                errorMessage(uiState.error),
                onRetry = onRefresh,
                isRetrying = uiState.isRefreshing,
            )
            is SunUiState.Content -> RefreshableColumn(
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
                horizontalPadding = DETAIL_SCREEN_PADDING,
            ) {
                Spacer(Modifier.height(4.dp))
                val sun = uiState.sun
                if (sun == null) {
                    Text(
                        stringResource(R.string.sun_no_data),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag(SunTestTags.NO_DATA),
                    )
                } else {
                    val moments = moments(sun)
                    SunCard(sun, moments)
                    DayAndNight(sun)
                    Explanations(moments)
                }
            }
        }
    }
}

/** Pora dnia do pokazania: nazwa, godzina i objaśnienie. */
private data class Moment(val label: String, val time: String, val about: String)

/** Pory w kolejności doby; tylko te, których godzinę znamy. */
@Composable
private fun moments(sun: SunDetailsUi): List<Moment> = listOfNotNull(
    sun.dawn?.let { Moment(stringResource(UiR.string.ui_sun_dawn), it, stringResource(R.string.sun_about_dawn)) },
    sun.sunrise?.let { Moment(stringResource(UiR.string.ui_tile_sunrise), it, stringResource(R.string.sun_about_sunrise)) },
    sun.solarNoon?.let { Moment(stringResource(UiR.string.ui_sun_noon), it, stringResource(R.string.sun_about_noon)) },
    sun.sunset?.let { Moment(stringResource(UiR.string.ui_tile_sunset), it, stringResource(R.string.sun_about_sunset)) },
    sun.dusk?.let { Moment(stringResource(UiR.string.ui_sun_dusk), it, stringResource(R.string.sun_about_dusk)) },
)

/** Karta: grafika drogi słońca, a pod nią godziny kolejnych pór. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SunCard(sun: SunDetailsUi, moments: List<Moment>) {
    val colors = WeatherThemeTokens.colors
    val pathColors = remember(colors) {
        SunPathColors(
            above = colors.accent,
            below = colors.sunPathBelow,
            ground = colors.sunGround,
            horizon = colors.horizon,
            marker = colors.sunMarker,
            markerRing = colors.sunSky,
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(SunTestTags.CARD),
        shape = CardShape,
        color = colors.card,
        contentColor = colors.onCard,
    ) {
        Column {
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = colors.highlightText)
            val markerLabel = remember(measurer, sun.elevation, labelStyle) {
                sun.elevation?.let { measurer.measure(it, labelStyle) }
            }
            val noonLabel = remember(measurer, sun.solarNoonElevation, labelStyle) {
                sun.solarNoonElevation?.let { measurer.measure(it, labelStyle) }
            }
            val elevationDescription = sun.elevation?.let { angle ->
                if (sun.belowHorizon) {
                    stringResource(R.string.sun_elevation_below, angle.removePrefix("-"))
                } else {
                    stringResource(R.string.sun_elevation_above, angle)
                }
            }
            val noonDescription = sun.solarNoonElevation?.let { angle ->
                stringResource(R.string.sun_noon_elevation, angle)
            }
            val graphicDescription = listOfNotNull(elevationDescription, noonDescription)
                .takeIf { it.isNotEmpty() }
                ?.joinToString(". ")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(GRAPHIC_HEIGHT)
                    .clip(CardShape)
                    .background(colors.sunSky)
                    .testTag(SunTestTags.GRAPHIC)
                    .semantics { graphicDescription?.let { contentDescription = it } },
            ) {
                SunPathCanvas(
                    colors = pathColors,
                    horizon = GRAPHIC_HORIZON,
                    amplitude = GRAPHIC_AMPLITUDE,
                    position = sun.position,
                    modifier = Modifier.matchParentSize(),
                    horizonWidth = 3.dp,
                    markerRadius = 11.dp,
                    noon = sun.solarNoon != null,
                    markerLabel = markerLabel,
                    markerBelow = sun.belowHorizon,
                    noonLabel = noonLabel,
                )
            }
            // Na wąskim ekranie albo przy dużej czcionce pory zawijają się do drugiego wiersza.
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                moments.forEach { moment ->
                    Column(
                        modifier = Modifier.semantics(mergeDescendants = true) {}.testTag(SunTestTags.TIME),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            moment.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.highlightText,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            moment.time,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Długość dnia i nocy (dane szczegółowe pod kartą); wiersz, którego nie da się policzyć, znika. */
@Composable
private fun DayAndNight(sun: SunDetailsUi) {
    val rows = listOfNotNull(
        sun.dayLength?.let { stringResource(R.string.sun_day_length) to it },
        sun.nightLength?.let { stringResource(R.string.sun_night_length) to it },
    )
    if (rows.isEmpty()) return
    Column(
        // Czytane razem: „Długość dnia: …, Długość nocy: …".
        modifier = Modifier.padding(top = 20.dp).semantics(mergeDescendants = true) {}.testTag(SunTestTags.LENGTHS),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { (label, value) ->
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$label:") }
                    append(" $value")
                },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Objaśnienia pokazanych pór: nazwa pogrubiona, po niej opis. */
@Composable
private fun Explanations(moments: List<Moment>) {
    Column(Modifier.padding(top = 6.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
        moments.forEach { moment ->
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(moment.label + ":") }
                    append(" " + moment.about)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(SunTestTags.ABOUT),
            )
        }
    }
}
