package emsoft.weather.core.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.WeatherIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.model.DayUi
import emsoft.weather.core.ui.model.HourUi

/** Tryb temperatury wyświetlany w pasku godzinowym. */
private enum class HourlyTemperatureMode(@StringRes val labelRes: Int, val tag: String) {
    AIR(R.string.ui_hourly_temp_air, UiTestTags.HOURLY_TEMP_AIR),
    GROUND(R.string.ui_hourly_temp_ground, UiTestTags.HOURLY_TEMP_GROUND),
    GROUND_MIN(R.string.ui_hourly_temp_ground_min, UiTestTags.HOURLY_TEMP_GROUND_MIN),
    GROUND_AVG(R.string.ui_hourly_temp_ground_avg, UiTestTags.HOURLY_TEMP_GROUND_AVG),
    GROUND_MAX(R.string.ui_hourly_temp_ground_max, UiTestTags.HOURLY_TEMP_GROUND_MAX),
}

/**
 * Karta „Prognoza godzinowa": przewijany poziomo pasek godzin. Gdy serwis dostarcza temperaturę
 * powierzchni/gruntu, nad paskiem pojawia się przełącznik trybu (Powietrze / Grunt min / Grunt śr. / Grunt max).
 *
 * @param initialIndex od której pozycji pasek ma być widoczny po otwarciu
 * @param scrollKey zmiana wartości (np. wybranego dnia) ustawia pasek od nowa na [initialIndex]
 */
@Composable
fun HourlyCard(
    hours: List<HourUi>,
    modifier: Modifier = Modifier,
    initialIndex: Int = 0,
    scrollKey: Any? = null,
) {
    val availableModes = remember(hours) {
        val hasMin = hours.any { it.groundTemperatureMin != null }
        val hasMax = hours.any { it.groundTemperatureMax != null }
        val hasAvg = hours.any { it.groundTemperature != null }
        when {
            !hasMin && !hasMax && !hasAvg -> emptyList()
            hasMin || hasMax -> buildList {
                add(HourlyTemperatureMode.AIR)
                if (hasMin) add(HourlyTemperatureMode.GROUND_MIN)
                if (hasAvg) add(HourlyTemperatureMode.GROUND_AVG)
                if (hasMax) add(HourlyTemperatureMode.GROUND_MAX)
            }
            else -> listOf(HourlyTemperatureMode.AIR, HourlyTemperatureMode.GROUND)
        }
    }
    var selectedMode by rememberSaveable(scrollKey) { mutableStateOf(HourlyTemperatureMode.AIR) }
    val activeMode = selectedMode.takeIf { it in availableModes } ?: HourlyTemperatureMode.AIR

    SectionCard(UiGlyph.CLOCK, stringResource(R.string.ui_hourly_forecast), modifier) {
        if (availableModes.isNotEmpty()) {
            HourlyTemperatureModeSwitch(
                modes = availableModes,
                selected = activeMode,
                onSelect = { selectedMode = it },
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        val state = rememberSaveable(scrollKey, saver = LazyListState.Saver) {
            LazyListState(firstVisibleItemIndex = initialIndex.coerceIn(0, (hours.size - 1).coerceAtLeast(0)))
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = 10.dp)) {
            items(hours, key = { it.id }) { hour -> HourColumn(hour, activeMode) }
        }
    }
}

@Composable
private fun HourlyTemperatureModeSwitch(
    modes: List<HourlyTemperatureMode>,
    selected: HourlyTemperatureMode,
    onSelect: (HourlyTemperatureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(horizontal = 20.dp)
            .testTag(UiTestTags.HOURLY_TEMP_SWITCH),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        modes.forEach { mode ->
            val isSelected = mode == selected
            val background = if (isSelected) colors.accent else Color.Transparent
            val border = if (isSelected) {
                BorderStroke(1.5.dp, colors.pillOutlineSelected)
            } else {
                BorderStroke(1.dp, colors.pillOutline)
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(background, CircleShape)
                    .border(border, CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelect(mode) },
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag(mode.tag),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(mode.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) colors.onCard else colors.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun HourColumn(hour: HourUi, mode: HourlyTemperatureMode) {
    val colors = WeatherThemeTokens.colors
    val displayTemp = when (mode) {
        HourlyTemperatureMode.AIR -> hour.temperature
        HourlyTemperatureMode.GROUND, HourlyTemperatureMode.GROUND_AVG -> hour.groundTemperature ?: MISSING_VALUE
        HourlyTemperatureMode.GROUND_MIN -> hour.groundTemperatureMin ?: MISSING_VALUE
        HourlyTemperatureMode.GROUND_MAX -> hour.groundTemperatureMax ?: MISSING_VALUE
    }
    Column(
        modifier = Modifier.width(HOUR_WIDTH).semantics(mergeDescendants = true) {}.testTag(UiTestTags.HOUR),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(displayTemp, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        WeatherIcon(hour.glyph, Modifier.size(24.dp), contentDescription = hour.condition)
        Spacer(Modifier.height(8.dp))
        // Puste pole trzyma wysokość kolumny, gdy opad nie jest przewidywany.
        Text(hour.precipChance.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(8.dp))
        Text(
            hour.time,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Pasek kapsuł dni. Z [selectedId] działa jak przełącznik (zaznaczona kapsuła ma wyraźną
 * obwódkę), bez niego kapsuły są zwykłymi przyciskami.
 */
@Composable
fun DayPillsRow(
    days: List<DayUi>,
    onDayClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedId: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    // Zaznaczony dzień widać od razu, z jednym dniem przed nim dla kontekstu.
    val state = rememberSaveable(saver = LazyListState.Saver) {
        val selectedIndex = if (selectedId == null) -1 else days.indexOfFirst { it.id == selectedId }
        LazyListState(firstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0))
    }
    var previousSelectedId by remember { mutableStateOf(selectedId) }
    val latestDays by rememberUpdatedState(days)
    LaunchedEffect(selectedId) {
        val changed = previousSelectedId != selectedId
        previousSelectedId = selectedId
        if (!changed || selectedId == null) return@LaunchedEffect
        val index = latestDays.indexOfFirst { it.id == selectedId }
        if (index < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val viewportEnd = info.viewportEndOffset - info.afterContentPadding
        val fullyVisible = info.visibleItemsInfo.any {
            it.index == index && it.offset >= 0 && it.offset + it.size <= viewportEnd
        }
        if (!fullyVisible) {
            state.animateScrollToItem((index - 1).coerceAtLeast(0))
        }
    }
    LazyRow(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(days, key = { it.id }) { day ->
            DayPill(
                day = day,
                selected = if (selectedId == null) null else day.id == selectedId,
                onClick = { onDayClick(day.id) },
            )
        }
    }
}

@Composable
private fun DayPill(day: DayUi, selected: Boolean?, onClick: () -> Unit) {
    val colors = WeatherThemeTokens.colors
    val border = if (selected == true) {
        BorderStroke(2.dp, colors.pillOutlineSelected)
    } else {
        BorderStroke(1.5.dp, colors.pillOutline)
    }
    val interaction = if (selected == null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
    }
    Column(
        modifier = Modifier
            .width(PILL_WIDTH)
            .clip(CircleShape)
            .border(border, CircleShape)
            .then(interaction)
            .testTag(UiTestTags.DAY)
            .padding(vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(day.high, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        Text(
            day.low,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(5.dp))
        WeatherIcon(day.glyph, Modifier.size(24.dp), contentDescription = day.condition)
        Spacer(Modifier.height(5.dp))
        Text(day.precipChance.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(5.dp))
        Text(day.dayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
        Text(
            day.date,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val HOUR_WIDTH = 42.dp
private val PILL_WIDTH = 48.dp
private const val MISSING_VALUE = "—"
