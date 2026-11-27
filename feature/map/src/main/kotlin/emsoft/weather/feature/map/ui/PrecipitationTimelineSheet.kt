package emsoft.weather.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R as UiR
import emsoft.weather.core.ui.component.CardShape
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.feature.map.R
import emsoft.weather.feature.map.presentation.RadarFrameUi
import emsoft.weather.feature.map.presentation.RadarOverlayUi
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Dolny panel sterowania osią czasu mapy „Opady”: duża wyśrodkowana godzina, okrągły przycisk
 * Play/Pause oraz suwak 15-minutowy ze stałym niebieskim znacznikiem na środku — przesuwanie osi
 * bezpośrednio zmienia wybraną godzinę i warstwę radaru bez potrzeby klikania.
 */
@Composable
internal fun PrecipitationTimelineSheet(
    overlay: RadarOverlayUi,
    onSelectFrame: (Int) -> Unit,
    onTogglePlayback: () -> Unit,
    onRetryRadar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val containerColor = if (colors.isDark) colors.listCard.copy(alpha = 0.96f) else colors.accentMuted.copy(alpha = 0.97f)

    Surface(
        shape = CardShape,
        color = containerColor,
        contentColor = colors.onBackground,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth().testTag(MapTestTags.TIMELINE_CARD),
    ) {
        when (overlay) {
            RadarOverlayUi.Loading -> TimelineLoadingBody()
            is RadarOverlayUi.Error -> TimelineErrorBody(overlay, onRetryRadar)
            is RadarOverlayUi.Ready -> TimelineReadyBody(overlay, onSelectFrame, onTogglePlayback)
        }
    }
}

@Composable
private fun TimelineLoadingBody() {
    Box(
        modifier = Modifier.fillMaxWidth().height(TIMELINE_SHEET_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
    }
}

@Composable
private fun TimelineErrorBody(
    error: RadarOverlayUi.Error,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(TIMELINE_SHEET_HEIGHT)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${stringResource(R.string.map_radar_error)} ${errorMessage(error.kind)}",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(MapTestTags.RADAR_ERROR),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onRetry,
            enabled = !error.isRetrying,
            modifier = Modifier.testTag(UiTestTags.RETRY),
        ) {
            if (error.isRetrying) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(UiR.string.ui_retry))
        }
    }
}

@Composable
private fun TimelineReadyBody(
    ready: RadarOverlayUi.Ready,
    onSelectFrame: (Int) -> Unit,
    onTogglePlayback: () -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = ready.selectedIndex)
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState, snapPosition = SnapPosition.Center)

    val latestSelected by rememberUpdatedState(ready.selectedIndex)
    val latestOnSelectFrame by rememberUpdatedState(onSelectFrame)
    var programmaticScroll by remember { mutableStateOf(false) }
    val timelineKey = remember(ready.frames) {
        ready.frames.firstOrNull()?.frame?.tileUrlTemplate to ready.frames.size
    }
    var lastTimelineKey by remember { mutableStateOf(timelineKey) }

    // Przesuwanie podziałki pod stałym znacznikiem natychmiast przełącza godzinę (bez tapnięcia).
    LaunchedEffect(listState) {
        var sawUserScroll = false
        snapshotFlow {
            centeredItemIndex(listState.layoutInfo) to listState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { (centered, scrolling) ->
                if (scrolling && !programmaticScroll) {
                    sawUserScroll = true
                    if (centered != null && centered != latestSelected) {
                        latestOnSelectFrame(centered)
                    }
                } else if (!scrolling && sawUserScroll) {
                    sawUserScroll = false
                    if (centered != null && centered != latestSelected) {
                        latestOnSelectFrame(centered)
                    }
                }
            }
    }

    // Zmiana warstwy (nowa oś) natychmiast ustawia wybraną klatkę na środku; w obrębie tej samej osi
    // animacja Play lub kliknięcie konkretnej kreski płynnie ją przesuwa.
    LaunchedEffect(timelineKey, ready.selectedIndex) {
        val timelineChanged = lastTimelineKey != timelineKey
        lastTimelineKey = timelineKey
        if (!timelineChanged && listState.isScrollInProgress && !programmaticScroll) return@LaunchedEffect
        if (!timelineChanged) {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val alreadyCentered = info.visibleItemsInfo.firstOrNull { it.index == ready.selectedIndex }?.let { item ->
                abs((item.offset + item.size / 2) - viewportCenter) <= CENTER_TOLERANCE_PX
            } ?: false
            if (alreadyCentered) return@LaunchedEffect
        }
        programmaticScroll = true
        try {
            if (timelineChanged) {
                listState.scrollToItem(ready.selectedIndex)
            } else {
                listState.animateScrollToItem(ready.selectedIndex)
            }
        } finally {
            programmaticScroll = false
        }
    }

    val playDescription = stringResource(if (ready.isPlaying) R.string.map_pause else R.string.map_play)
    val timelineDescription = stringResource(R.string.map_timeline_description)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Górny wiersz: wyśrodkowana godzina i okrągły przycisk Play/Pause po prawej (jak na makiecie).
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ready.current.timeLabel,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag(MapTestTags.TIMELINE_TIME),
            )
            Surface(
                onClick = onTogglePlayback,
                shape = CircleShape,
                color = colors.marker,
                contentColor = if (colors.isDark) colors.background else colors.onBackground,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(44.dp)
                    .testTag(MapTestTags.PLAY_PAUSE)
                    .semantics { contentDescription = playDescription },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    UiIcon(
                        glyph = if (ready.isPlaying) UiGlyph.PAUSE else UiGlyph.PLAY,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Przewijalna podziałka kreseczek pod stałym niebieskim znacznikiem na środku (jak na makiecie).
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sidePadding = ((maxWidth - TICK_ITEM_WIDTH) / 2).coerceAtLeast(0.dp)

            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = sidePadding),
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MapTestTags.TIMELINE_SCRUBBER)
                    .semantics { contentDescription = timelineDescription },
            ) {
                itemsIndexed(
                    items = ready.frames,
                    key = { _, item -> item.frame.timestamp.epochSecond },
                ) { index, item ->
                    TimelineTick(
                        item = item,
                        isSelected = index == ready.selectedIndex,
                        onClick = { onSelectFrame(index) },
                    )
                }
            }

            // Stały niebieski znacznik na środku podziałki.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp)
                    .width(4.5.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.action)
                    .testTag(MapTestTags.TIMELINE_CENTER_INDICATOR),
            )
        }
    }
}

@Composable
private fun TimelineTick(
    item: RadarFrameUi,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    val isHour = item.hourTickLabel != null
    val barColor = when {
        // Kreska pod stałym niebieskim znacznikiem zostaje przezroczysta, żeby nie prześwitywała po bokach.
        isSelected -> colors.action.copy(alpha = 0f)
        isHour -> colors.onBackground.copy(alpha = 0.72f)
        else -> colors.onBackground.copy(alpha = 0.45f)
    }
    val barHeight = if (isHour) 28.dp else 20.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(TICK_ITEM_WIDTH)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(MapTestTags.TIMELINE_TICK)
            .semantics {
                contentDescription = item.timeLabel
                selected = isSelected
            },
    ) {
        Box(
            modifier = Modifier.height(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.hourTickLabel.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = if (isSelected) colors.action else colors.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun centeredItemIndex(layoutInfo: LazyListLayoutInfo): Int? {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return null
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    return visible.minByOrNull { item ->
        abs((item.offset + item.size / 2) - viewportCenter)
    }?.index
}

private val TICK_ITEM_WIDTH = 30.dp
private const val CENTER_TOLERANCE_PX = 2
internal val TIMELINE_SHEET_HEIGHT = 152.dp
