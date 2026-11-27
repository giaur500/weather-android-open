package emsoft.weather.core.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.icon.WeatherIcon
import emsoft.weather.core.designsystem.shape.windArrowPath
import emsoft.weather.core.designsystem.theme.WeatherColors
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricExtraKind
import emsoft.weather.core.ui.model.MetricHourUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.MetricSummaryUi
import kotlin.math.PI
import kotlin.math.sin

/**
 * Karta ekranu szczegółów miary: podpis („Dzisiejsza najwyższa wartość", „Obecne warunki"),
 * wartość z opisem i dodatkami, a dla opadów, wiatru, UV i wilgotności — także wykres godzin.
 * Widoczność i ciśnienie mają w karcie grafikę warunków bieżących, a godziny w [MetricHoursCard].
 */
@Composable
fun MetricSummaryCard(details: MetricDetailsUi, modifier: Modifier = Modifier) {
    val colors = WeatherThemeTokens.colors
    val summary = details.summary
    Surface(
        modifier = modifier.testTag(UiTestTags.METRIC_SUMMARY),
        shape = CardShape,
        color = colors.card,
        contentColor = colors.onCard,
    ) {
        Column {
            if (summary != null) {
                when (details.kind) {
                    MetricKind.VISIBILITY -> VisibilityHeader(summary)
                    MetricKind.PRESSURE -> PressureHeader(summary)
                    else -> SummaryText(summary, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp))
                }
            }
            if (!details.hoursSeparate && details.hours.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                MetricHoursRow(details)
                Spacer(Modifier.height(20.dp))
            } else if (details.kind != MetricKind.VISIBILITY) {
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

/** Godziny miary w osobnej karcie — dla widoczności i ciśnienia, pod kartą warunków bieżących. */
@Composable
fun MetricHoursCard(details: MetricDetailsUi, modifier: Modifier = Modifier) {
    SectionCard(UiGlyph.CLOCK, stringResource(R.string.ui_hourly_forecast), modifier.testTag(UiTestTags.METRIC_HOURS)) {
        MetricHoursRow(details)
    }
}

@Composable
private fun SummaryText(summary: MetricSummaryUi, modifier: Modifier = Modifier, captionColor: Color = Color.Unspecified) {
    Column(modifier) {
        Text(caption(summary), style = MaterialTheme.typography.bodySmall, color = captionColor)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(summary.value.text, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
            if (summary.description != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    summary.description,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        summary.extras.forEach { extra ->
            Text(
                stringResource(extraText(extra.kind), extra.value),
                style = MaterialTheme.typography.bodyMedium,
                color = WeatherThemeTokens.colors.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Widoczność: tło z falami wypełnionymi do ułamka skali, jak na makiecie. */
@Composable
private fun VisibilityHeader(summary: MetricSummaryUi) {
    val colors = WeatherThemeTokens.colors
    val fraction = (summary.fraction ?: 0f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(VISIBILITY_HEIGHT).clip(CardShape)) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                val waves = buildVisibilityWaves(size, fraction, 14.dp.toPx(), colors.accent)
                onDrawBehind {
                    waves.forEach { wave -> drawPath(wave.path, wave.color) }
                }
            },
        )
        SummaryText(
            summary,
            Modifier.align(Alignment.CenterStart).padding(horizontal = 20.dp),
            captionColor = colors.highlightText,
        )
    }
}

/** Ciśnienie: wartość i poziomy wskaźnik w skali tafelka ciśnienia. */
@Composable
private fun PressureHeader(summary: MetricSummaryUi) {
    val colors = WeatherThemeTokens.colors
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        SummaryText(summary)
        val fraction = summary.fraction
        if (fraction != null) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(GAUGE_HEIGHT).clip(CircleShape).background(colors.gaugeTrack)) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .background(colors.gauge),
                )
            }
        }
    }
}

/** Przewijany wiersz kolumn godzin; wygląd kolumny zależy od miary. */
@Composable
private fun MetricHoursRow(details: MetricDetailsUi) {
    val hasLabels = remember(details.hours) { details.hours.any { it.label != null } }
    val hasSecondary = remember(details.hours) { details.hours.any { it.secondary != null } }
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp)) {
        items(details.hours, key = { it.id }) { hour ->
            MetricColumn(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    hour.condition?.let { contentDescription = it }
                },
            ) {
                when (details.kind) {
                    MetricKind.PRECIPITATION -> PrecipColumn(hour)
                    MetricKind.WIND -> WindColumn(hour, hasLabels, hasSecondary)
                    MetricKind.UV -> UvColumn(hour)
                    MetricKind.HUMIDITY -> HumidityColumn(hour, hasSecondary)
                    MetricKind.PRESSURE -> PillColumn(hour, hasSecondary)
                    MetricKind.VISIBILITY -> PillColumn(hour, reserveSecondary = false)
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .testTag(UiTestTags.METRIC_HOUR)
            .widthIn(min = COLUMN_MIN_WIDTH)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

/** Opad: ikona, kreska grubsza przy większym opadzie, ilość, szansa, godzina. */
@Composable
private fun PrecipColumn(hour: MetricHourUi) {
    val colors = WeatherThemeTokens.colors
    hour.glyph?.let { WeatherIcon(it, Modifier.size(24.dp)) }
    Box(Modifier.height(CHART_HEIGHT).width(BAR_WIDTH), contentAlignment = Alignment.BottomCenter) {
        val thickness = BAR_MIN + (BAR_MAX - BAR_MIN) * hour.level.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(thickness).background(colors.marker, CircleShape))
    }
    Spacer(Modifier.height(8.dp))
    ChartText(hour.value)
    Spacer(Modifier.height(4.dp))
    ChartText(hour.label.orEmpty())
    Spacer(Modifier.height(4.dp))
    TimeText(hour.time)
}

/** Wiatr: pastylka rosnąca z prędkością, w kolumnie najsilniejszego wiatru koło ze strzałką. */
@Composable
private fun WindColumn(hour: MetricHourUi, reserveLabel: Boolean, reserveSecondary: Boolean) {
    val colors = WeatherThemeTokens.colors
    Box(Modifier.height(CHART_HEIGHT), contentAlignment = Alignment.BottomCenter) {
        val rotation = hour.arrowRotation
        if (rotation != null) {
            Spacer(
                Modifier.size(PEAK_SIZE).drawWithCache {
                    if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                    val arrow = Size(size.width * ARROW_SCALE, size.height * ARROW_SCALE)
                    val path = windArrowPath(arrow, rotation)
                    val dx = (size.width - arrow.width) / 2f
                    val dy = (size.height - arrow.height) / 2f
                    onDrawBehind {
                        drawCircle(colors.marker)
                        translate(dx, dy) { drawPath(path, colors.card) }
                    }
                },
            )
        } else {
            val height = PILL_MIN + (PILL_MAX - PILL_MIN) * hour.level.coerceIn(0f, 1f)
            Box(Modifier.size(width = BAR_WIDTH, height = height).background(colors.marker, CircleShape))
        }
    }
    Spacer(Modifier.height(8.dp))
    if (reserveLabel) {
        ChartText(hour.label.orEmpty())
        Spacer(Modifier.height(4.dp))
    }
    ChartText(hour.value)
    if (reserveSecondary) {
        Spacer(Modifier.height(2.dp))
        ChartText(hour.secondary?.let { stringResource(R.string.ui_metric_gust_short, it) }.orEmpty(), color = colors.highlightText)
    }
    Spacer(Modifier.height(4.dp))
    TimeText(hour.time)
}

/** UV: kreska w kolorze kategorii, indeks, ikona warunków, godzina. */
@Composable
private fun UvColumn(hour: MetricHourUi) {
    val color = hour.uvLevel?.let { WeatherColors.uvScale.getOrNull(it) } ?: WeatherThemeTokens.colors.marker
    Box(Modifier.height(CHART_HEIGHT).width(BAR_WIDTH), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().height(UV_LINE).background(color, CircleShape))
    }
    Spacer(Modifier.height(8.dp))
    ChartText(hour.value)
    Spacer(Modifier.height(4.dp))
    hour.glyph?.let { WeatherIcon(it, Modifier.size(22.dp)) }
    Spacer(Modifier.height(4.dp))
    TimeText(hour.time)
}

/** Wilgotność: kapsuła wypełniona do poziomu wilgotności, z kroplą u góry wypełnienia. */
@Composable
private fun HumidityColumn(hour: MetricHourUi, reserveSecondary: Boolean) {
    val colors = WeatherThemeTokens.colors
    Box(
        Modifier
            .size(width = CAPSULE_WIDTH, height = CAPSULE_HEIGHT)
            .clip(CircleShape)
            .background(colors.gaugeTrack),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val fill = CAPSULE_WIDTH + (CAPSULE_HEIGHT - CAPSULE_WIDTH) * hour.level.coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxWidth().height(fill).clip(CircleShape).background(colors.marker),
            contentAlignment = Alignment.TopCenter,
        ) {
            UiIcon(UiGlyph.HUMIDITY, Modifier.padding(top = 6.dp).size(14.dp), tint = colors.card)
        }
    }
    Spacer(Modifier.height(8.dp))
    ChartText(hour.value)
    if (reserveSecondary) {
        Spacer(Modifier.height(2.dp))
        ChartText(hour.secondary.orEmpty(), color = colors.textSecondary)
    }
    Spacer(Modifier.height(4.dp))
    TimeText(hour.time)
}

/** Ciśnienie i widoczność w osobnej karcie: pastylka względem pozostałych godzin. */
@Composable
private fun PillColumn(hour: MetricHourUi, reserveSecondary: Boolean) {
    val colors = WeatherThemeTokens.colors
    Box(Modifier.height(MARKER_MAX), contentAlignment = Alignment.BottomCenter) {
        val height = MARKER_MIN + (MARKER_MAX - MARKER_MIN) * hour.level.coerceIn(0f, 1f)
        Box(Modifier.size(width = MARKER_WIDTH, height = height).background(colors.marker, CircleShape))
    }
    Spacer(Modifier.height(8.dp))
    ChartText(hour.value)
    if (reserveSecondary) {
        Spacer(Modifier.height(2.dp))
        ChartText(hour.secondary.orEmpty(), color = colors.textSecondary)
    }
    Spacer(Modifier.height(4.dp))
    TimeText(hour.time)
}

@Composable
private fun ChartText(text: String, color: Color = Color.Unspecified) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, softWrap = false)
}

@Composable
private fun TimeText(time: String) {
    Text(time, style = MaterialTheme.typography.bodySmall, color = WeatherThemeTokens.colors.textSecondary, maxLines = 1, softWrap = false)
}

@Composable
private fun caption(summary: MetricSummaryUi): String {
    val date = summary.date.orEmpty()
    return when (summary.caption) {
        MetricCaption.TODAY_TOTAL -> stringResource(R.string.ui_metric_today_total)
        MetricCaption.DAY_TOTAL -> stringResource(R.string.ui_metric_day_total, date)
        MetricCaption.TODAY_HIGHEST -> stringResource(R.string.ui_metric_today_highest)
        MetricCaption.DAY_HIGHEST -> stringResource(R.string.ui_metric_day_highest, date)
        MetricCaption.TODAY_AVERAGE -> stringResource(R.string.ui_metric_today_average)
        MetricCaption.DAY_AVERAGE -> stringResource(R.string.ui_metric_day_average, date)
        MetricCaption.DAY_LOWEST -> stringResource(R.string.ui_metric_day_lowest, date)
        MetricCaption.CURRENT -> stringResource(R.string.ui_metric_current)
    }
}

@StringRes
private fun extraText(kind: MetricExtraKind): Int = when (kind) {
    MetricExtraKind.GUSTS_UP_TO -> R.string.ui_metric_gusts_up_to
    MetricExtraKind.DEW_POINT_NOW -> R.string.ui_metric_dew_point_now
    MetricExtraKind.SURFACE_PRESSURE_NOW -> R.string.ui_metric_surface_pressure_now
    MetricExtraKind.PRECIP_LAST_24H -> R.string.ui_metric_precip_last_24h
}

/**
 * Trzy nakładające się fale od lewej krawędzi do [fraction] szerokości: najjaśniejsza najdalej,
 * najciemniejsza najbliżej — jak na makiecie widoczności.
 */
private fun buildVisibilityWaves(size: Size, fraction: Float, amplitude: Float, color: Color): List<WaveLayer> {
    val reach = size.width * fraction.coerceIn(0f, 1f)
    return buildList(WAVE_LAYERS.size) {
        WAVE_LAYERS.forEach { (extra, alpha) ->
            val edge = (reach + size.width * extra).coerceAtMost(size.width)
            if (edge <= 0f) return@forEach
            val wave = Path().apply {
                moveTo(0f, 0f)
                lineTo(edge, 0f)
                for (step in 0..WAVE_STEPS) {
                    val y = size.height * step / WAVE_STEPS
                    lineTo(edge - amplitude * (1f + sin(2f * PI.toFloat() * y / size.height * WAVES)) / 2f, y)
                }
                lineTo(0f, size.height)
                close()
            }
            add(WaveLayer(wave, color.copy(alpha = alpha)))
        }
    }
}

private class WaveLayer(val path: Path, val color: Color)

private val WAVE_LAYERS = listOf(0.14f to 0.18f, 0.07f to 0.35f, 0f to 0.7f)

private val VISIBILITY_HEIGHT = 110.dp
private val GAUGE_HEIGHT = 8.dp
private val CHART_HEIGHT = 64.dp
private val COLUMN_MIN_WIDTH = 46.dp
private val BAR_WIDTH = 40.dp
private val BAR_MIN = 2.dp
private val BAR_MAX = 8.dp
private val UV_LINE = 3.dp
private val PILL_MIN = 26.dp
private val PILL_MAX = 40.dp
private val PEAK_SIZE = 42.dp
private const val ARROW_SCALE = 0.62f
private val CAPSULE_WIDTH = 40.dp
private val CAPSULE_HEIGHT = 96.dp
private val MARKER_MIN = 13.dp
private val MARKER_MAX = 21.dp
private val MARKER_WIDTH = 22.dp
private const val WAVE_STEPS = 48
private const val WAVES = 1.5f
