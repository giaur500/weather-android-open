package emsoft.weather.feature.map.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.domain.model.LegendMiniStripSpec
import emsoft.weather.core.domain.model.LegendRowSpec
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.feature.map.R

/**
 * Generyczna, rozwijana legenda warstwy mapy renderowana z [MapLegendSpec] dostarczanego przez
 * aktywną wtyczkę backendu: zwinięta pastylka z paskami kolorów albo rozwinięta karta sekcji
 * dopasowanych do bieżącego [UnitSystem] i języka interfejsu.
 */
@Composable
internal fun PrecipitationLegend(
    legend: MapLegendSpec,
    expanded: Boolean,
    unitSystem: UnitSystem,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val containerColor = if (colors.isDark) colors.listCard.copy(alpha = 0.94f) else colors.accentMuted.copy(alpha = 0.95f)
    val contentColor = colors.onBackground
    val languageTag = currentLanguageTag()

    AnimatedContent(
        targetState = expanded,
        label = "map_layer_legend",
        modifier = modifier,
    ) { isExpanded ->
        if (!isExpanded) {
            CollapsedLegendPill(
                legend = legend,
                unitSystem = unitSystem,
                languageTag = languageTag,
                containerColor = containerColor,
                contentColor = contentColor,
                onClick = onToggle,
            )
        } else {
            ExpandedLegendCard(
                legend = legend,
                unitSystem = unitSystem,
                languageTag = languageTag,
                containerColor = containerColor,
                contentColor = contentColor,
                onCollapse = onToggle,
            )
        }
    }
}

@Composable
private fun currentLanguageTag(): String = LocalLocale.current.toLanguageTag()

@Composable
private fun CollapsedLegendPill(
    legend: MapLegendSpec,
    unitSystem: UnitSystem,
    languageTag: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val expandDesc = stringResource(R.string.map_legend_expand)
    val metric = unitSystem == UnitSystem.METRIC
    val leftLabel = (if (metric) legend.collapsedLeftMetric else legend.collapsedLeftImperial).resolve(languageTag)
    val rightLabel = (if (metric) legend.collapsedRightMetric else legend.collapsedRightImperial)?.resolve(languageTag)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 2.dp,
        modifier = Modifier
            .testTag(MapTestTags.LEGEND_PILL)
            .semantics { contentDescription = expandDesc },
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(leftLabel, style = MaterialTheme.typography.labelSmall)
            LegendMiniBars(legend.miniStrips)
            if (rightLabel != null) {
                Text(rightLabel, style = MaterialTheme.typography.labelSmall)
            }
            UiIcon(UiGlyph.CHEVRON_UP, Modifier.size(16.dp))
        }
    }
}

@Composable
private fun LegendMiniBars(strips: List<LegendMiniStripSpec>) {
    val borderColor = Color.Black.copy(alpha = 0.32f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        strips.forEach { strip ->
            ColorStrip(
                colors = strip.colorsArgb.map(::Color),
                segmentWidthDp = strip.segmentWidthDp,
                borderColor = borderColor,
            )
        }
    }
}

@Composable
private fun ColorStrip(
    colors: List<Color>,
    segmentWidthDp: Int,
    borderColor: Color,
) {
    Row(
        modifier = Modifier
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .border(0.7.dp, borderColor, RoundedCornerShape(5.dp)),
    ) {
        colors.forEach { color ->
            Box(Modifier.width(segmentWidthDp.dp).height(10.dp).background(color))
        }
    }
}

@Composable
private fun ExpandedLegendCard(
    legend: MapLegendSpec,
    unitSystem: UnitSystem,
    languageTag: String,
    containerColor: Color,
    contentColor: Color,
    onCollapse: () -> Unit,
) {
    val metric = unitSystem == UnitSystem.METRIC

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        modifier = Modifier
            .widthIn(min = 216.dp, max = 264.dp)
            .heightIn(max = 360.dp)
            .testTag(MapTestTags.LEGEND_CARD),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            legend.sections.forEachIndexed { sectionIndex, section ->
                val title = (if (metric) section.metricTitle else section.imperialTitle).resolve(languageTag)
                if (sectionIndex == 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.widthIn(min = 192.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        )
                        IconButton(
                            onClick = onCollapse,
                            modifier = Modifier.size(32.dp).testTag(MapTestTags.LEGEND_COLLAPSE),
                        ) {
                            UiIcon(
                                UiGlyph.CHEVRON_DOWN,
                                modifier = Modifier.size(18.dp),
                                contentDescription = stringResource(R.string.map_legend_collapse),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    )
                }

                section.rows.forEach { row ->
                    LegendRow(row = row, metric = metric, languageTag = languageTag)
                }
            }
        }
    }
}

@Composable
private fun LegendRow(row: LegendRowSpec, metric: Boolean, languageTag: String) {
    val label = (if (metric) row.metricLabel else row.imperialLabel).resolve(languageTag)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(end = 8.dp),
    ) {
        Box(
            Modifier
                .size(width = 20.dp, height = 9.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(row.colorArgb))
                .border(0.7.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(5.dp)),
        )
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
