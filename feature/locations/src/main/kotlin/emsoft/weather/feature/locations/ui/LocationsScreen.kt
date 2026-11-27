package emsoft.weather.feature.locations.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.icon.WeatherIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.designsystem.theme.colors
import emsoft.weather.core.ui.R as UiR
import emsoft.weather.core.ui.component.SCREEN_PADDING
import emsoft.weather.core.ui.component.SystemBarIcons
import emsoft.weather.core.ui.component.staleDataMessage
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.AlertBadgeUi
import emsoft.weather.feature.locations.R
import emsoft.weather.feature.locations.presentation.CurrentLocationUi
import emsoft.weather.feature.locations.presentation.LocationCardUi
import emsoft.weather.feature.locations.presentation.LocationsMessage
import emsoft.weather.feature.locations.presentation.LocationsUiState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** Znaczniki testowe listy lokalizacji. */
object LocationsTestTags {
    const val SETTINGS = "locations_settings"
    const val SEARCH = "locations_search"
    const val CURRENT_CARD = "locations_current_card"
    const val SAVED_CARD = "locations_saved_card"
    const val REMOVE_BACKGROUND = "locations_remove_background"
    const val LOCATING = "locations_locating"
    const val ENABLE_LOCATION = "locations_enable_location"
    const val RETRY_LOCATION = "locations_retry_location"
    const val APPROXIMATE = "locations_approximate"
    const val USE_PRECISE = "locations_use_precise"
    const val ALERT = "locations_alert"
}

private val CARD_HEIGHT = 92.dp

/** Najmniejsza szerokość karty, od której lista dokłada kolejną kolumnę (tablety). */
private val CARD_MIN_WIDTH = 340.dp

/** Cień karty podniesionej do przestawienia. */
internal val LIFTED_ELEVATION = 8.dp

/** Kolory wyszarzonej, nieklikalnej karty dla lokalizacji nieobsługiwanej przez aktywny backend. */
private val DISABLED_CARD_LIGHT = Color(0xFFE5E5E8)
private val DISABLED_CONTENT_LIGHT = Color(0xFF6B6C78)
private val DISABLED_SECONDARY_LIGHT = Color(0xFF757682)
private val DISABLED_ICON_HOLDER_LIGHT = Color(0xFFDDDDE2)
private val DISABLED_CARD_DARK = Color(0xFF222430)
private val DISABLED_CONTENT_DARK = Color(0xFF8C8E9B)
private val DISABLED_SECONDARY_DARK = Color(0xFF7B7D8A)
private val DISABLED_ICON_HOLDER_DARK = Color(0xFF181A24)
private const val DISABLED_ICON_ALPHA = 0.4f

/**
 * Lista lokalizacji. Bezstanowy: dostaje [LocationsUiState] i zgłasza zdarzenia. Motyw według
 * systemu. Zapisaną lokalizację usuwa się przesunięciem karty w lewo albo w prawo (komunikat po
 * usunięciu pozwala to cofnąć), a kolejność zmienia przeciągnięciem karty po przytrzymaniu —
 * jak w aplikacjach Material: karta unosi się z cieniem, pozostałe rozsuwają się płynnie, a przy
 * krawędzi ekranu lista sama się przewija.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocationsScreen(
    uiState: LocationsUiState,
    onOpenLocation: (locationId: String, night: Boolean?) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRemove: (locationId: String) -> Unit,
    onUndoRemove: () -> Unit,
    onReorder: (order: List<String>) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    SystemBarIcons(dark = !colors.isDark)
    val haptics = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()

    // Kolejność ustawiana palcem. Biblioteka wymaga, żeby `onMove` zmienił listę od ręki — przez
    // ViewModel zmiana dotarłaby klatkę później i karta by migotała. Po upuszczeniu kolejność trafia
    // do ViewModelu, a lokalna trwa, aż zapisana ją dogoni. `null` = kolejność ze stanu.
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val stateOrder = remember(uiState.saved) { uiState.saved.map { it.id } }
    val latestStateOrder by rememberUpdatedState(stateOrder)
    val order = remember(stateOrder, dragOrder) { arranged(stateOrder, dragOrder) }
    val cards = remember(uiState.saved) { uiState.saved.associateBy { it.id } }
    val saved = remember(order, cards) { order.mapNotNull(cards::get) }
    LaunchedEffect(stateOrder, dragging) {
        if (!dragging && dragOrder != null && arranged(stateOrder, dragOrder) == stateOrder) dragOrder = null
    }
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val ids = arranged(latestStateOrder, dragOrder)
        val fromIndex = ids.indexOf(from.key)
        val toIndex = ids.indexOf(to.key)
        if (fromIndex >= 0 && toIndex >= 0) {
            dragOrder = ids.moved(fromIndex, toIndex)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    val onPickedUp: (Offset) -> Unit = {
        dragging = true
        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }
    val onDropped: () -> Unit = {
        dragging = false
        val dropped = arranged(latestStateOrder, dragOrder)
        if (dropped != latestStateOrder) onReorder(dropped)
        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
    }
    val moveUpLabel = stringResource(R.string.locations_move_up)
    val moveDownLabel = stringResource(R.string.locations_move_down)
    val removeLabel = stringResource(R.string.locations_remove)

    val snackbarHostState = remember { SnackbarHostState() }
    val pending = uiState.message
    val latestPending by rememberUpdatedState(pending)
    val latestOnUndoRemove by rememberUpdatedState(onUndoRemove)
    val latestOnMessageShown by rememberUpdatedState(onMessageShown)
    if (pending != null) {
        val text = when (pending) {
            is LocationsMessage.RefreshFailed -> staleDataMessage(pending.error)
            LocationsMessage.PermissionDenied -> stringResource(R.string.locations_permission_denied)
            is LocationsMessage.Removed -> stringResource(R.string.locations_removed, pending.name)
        }
        val undo = if (pending is LocationsMessage.Removed) stringResource(R.string.locations_undo) else null
        LaunchedEffect(pending) {
            try {
                val result = snackbarHostState.showSnackbar(
                    message = text,
                    actionLabel = undo,
                    // 4 sekundy, także z „Cofnij" (bez podanego czasu komunikat z akcją wisiałby bez końca);
                    // system wydłuża go sam, gdy w ustawieniach dostępności wybrano dłuższy czas na reakcję.
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) latestOnUndoRemove()
            } finally {
                // Czyścimy tylko, gdy żaden nowszy komunikat nie zastąpił właśnie tego.
                if (latestPending == pending) latestOnMessageShown()
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentColor = colors.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = { SearchButton(onOpenSearch) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(CARD_MIN_WIDTH),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                // dolny odstęp zostawia miejsce na przycisk szukania
                contentPadding = PaddingValues(start = SCREEN_PADDING, end = SCREEN_PADDING, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                fullWidth("title") { TitleRow(onOpenSettings) }
                uiState.current?.let { current ->
                    fullWidth("current-header") { SectionHeader(UiGlyph.MY_LOCATION, stringResource(R.string.locations_current)) }
                    item(key = "current") {
                        CurrentLocation(current, onOpenLocation, onRequestLocationPermission, onRefresh)
                    }
                }
                fullWidth("saved-header") { SectionHeader(UiGlyph.PIN, stringResource(R.string.locations_saved)) }
                itemsIndexed(saved, key = { _, card -> card.id }) { index, card ->
                    // Karty nieprzeciągane przesuwają się płynnie (`animateItem` w ReorderableItem) —
                    // przy zmianie kolejności i po usunięciu karty, gdy pozostałe dosuwają się na jej miejsce.
                    ReorderableItem(reorderState, key = card.id) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) LIFTED_ELEVATION else 0.dp, label = "lift")
                        // Czynności czytnika ekranu zamiast gestów: przeniesienie o jedno miejsce i usunięcie.
                        val actions = remember(index, order, card.id, moveUpLabel, moveDownLabel, removeLabel, onReorder, onRemove) {
                            buildList {
                                if (index > 0) {
                                    add(CustomAccessibilityAction(moveUpLabel) { onReorder(order.moved(index, index - 1)); true })
                                }
                                if (index < order.lastIndex) {
                                    add(CustomAccessibilityAction(moveDownLabel) { onReorder(order.moved(index, index + 1)); true })
                                }
                                add(CustomAccessibilityAction(removeLabel) { onRemove(card.id); true })
                            }
                        }
                        SwipeToRemove(onRemove = { onRemove(card.id) }, enabled = !isDragging) {
                            LocationCard(
                                card = card,
                                // Puszczenie podniesionej karty to nie stuknięcie; nieobsługiwanej karty nie da się otworzyć.
                                onClick = { if (!dragging && !card.isUnavailable) onOpenLocation(card.id, card.isNight) },
                                elevation = elevation,
                                actions = actions,
                                modifier = Modifier
                                    .longPressDraggableHandle(onDragStarted = onPickedUp, onDragStopped = onDropped)
                                    .testTag(LocationsTestTags.SAVED_CARD),
                            )
                        }
                    }
                }
                if (uiState.saved.isEmpty() && !uiState.isLoading) {
                    fullWidth("saved-empty") {
                        Text(
                            stringResource(R.string.locations_saved_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Identyfikatory [ids] w kolejności [order]; nieznane z [order] pomija, brakujące dokłada na końcu. */
private fun arranged(ids: List<String>, order: List<String>?): List<String> {
    if (order == null) return ids
    val known = ids.toSet()
    val placed = order.filter { it in known }
    val placedSet = placed.toSet()
    return placed + ids.filterNot { it in placedSet }
}

private fun List<String>.moved(from: Int, to: Int): List<String> = toMutableList().apply { add(to, removeAt(from)) }

/** Element zajmujący całą szerokość siatki (tytuł, nagłówki sekcji). */
private fun LazyGridScope.fullWidth(
    key: String,
    content: @Composable LazyGridItemScope.() -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }, content = content)

@Composable
private fun TitleRow(onOpenSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.locations_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onOpenSettings, modifier = Modifier.testTag(LocationsTestTags.SETTINGS)) {
            UiIcon(UiGlyph.SETTINGS, contentDescription = stringResource(R.string.locations_settings))
        }
    }
}

@Composable
private fun SectionHeader(icon: UiGlyph, title: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 2.dp, top = 18.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UiIcon(icon, Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun CurrentLocation(
    state: CurrentLocationUi,
    onOpenLocation: (String, Boolean?) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRetry: () -> Unit,
) {
    when (state) {
        is CurrentLocationUi.Available -> Column {
            LocationCard(
                card = state.card,
                onClick = { if (!state.card.isUnavailable) onOpenLocation(state.card.id, state.card.isNight) },
                modifier = Modifier.testTag(LocationsTestTags.CURRENT_CARD),
            )
            if (state.approximate) {
                ApproximateNotice(onRequestLocationPermission)
            }
        }
        CurrentLocationUi.Locating -> StatusCard(Modifier.testTag(LocationsTestTags.LOCATING)) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.locations_locating), style = MaterialTheme.typography.bodyMedium)
        }
        CurrentLocationUi.PermissionNeeded -> StatusCard {
            Text(
                stringResource(R.string.locations_permission_text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Button(onClick = onRequestLocationPermission, modifier = Modifier.testTag(LocationsTestTags.ENABLE_LOCATION)) {
                Text(stringResource(R.string.locations_permission_action))
            }
        }
        CurrentLocationUi.Unavailable -> StatusCard {
            Text(
                stringResource(R.string.locations_unavailable_text),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onRetry, modifier = Modifier.testTag(LocationsTestTags.RETRY_LOCATION)) {
                Text(stringResource(UiR.string.ui_retry))
            }
        }
    }
}

/** Pod kartą aktualnej lokalizacji: pozycja jest tylko przybliżona — z propozycją przyznania dokładnej. */
@Composable
private fun ApproximateNotice(onRequestLocationPermission: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 28.dp, end = 8.dp, top = 4.dp).testTag(LocationsTestTags.APPROXIMATE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.locations_approximate_text),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRequestLocationPermission, modifier = Modifier.testTag(LocationsTestTags.USE_PRECISE)) {
            Text(stringResource(R.string.locations_approximate_action))
        }
    }
}

/** Karta o kształcie karty lokalizacji na stany bez pogody (ustalanie pozycji, brak uprawnienia). */
@Composable
private fun StatusCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = WeatherThemeTokens.colors
    Surface(
        modifier = modifier.fillMaxWidth().height(CARD_HEIGHT),
        shape = CircleShape,
        color = colors.listCard,
        contentColor = colors.onBackground,
    ) {
        Row(Modifier.padding(start = 28.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/**
 * Usuwanie przesunięciem w dowolną stronę, jak w aplikacjach Material: pod odsuwaną kartą widać
 * czerwone tło z koszem po tej stronie, od której zaczęło się przesunięcie.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemove(
    onRemove: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Stan celowo nie jest zapamiętywany poza kompozycją: karta przywrócona po cofnięciu
    // usunięcia ma wrócić na miejsce, a nie do pozycji „odsunięta".
    val positionalThreshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember(positionalThreshold) { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold) }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = { RemoveBackground(state.dismissDirection) },
        // Podniesionej do przestawienia karty nie da się przy okazji odsunąć do kosza.
        gesturesEnabled = enabled,
        onDismiss = { onRemove() },
    ) {
        content()
    }
}

@Composable
private fun RemoveBackground(direction: SwipeToDismissBoxValue) {
    if (direction == SwipeToDismissBoxValue.Settled) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.errorContainer, CircleShape)
            .testTag(LocationsTestTags.REMOVE_BACKGROUND)
            .padding(horizontal = 30.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        UiIcon(UiGlyph.DELETE, tint = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/**
 * Karta-kapsuła lokalizacji: ikona warunków w kole, nazwa, warunki, maksimum i minimum, temperatura.
 *
 * @param elevation cień — karta podniesiona do przestawienia unosi się nad pozostałymi
 * @param actions czynności dla czytników ekranu — odpowiedniki gestów (przeniesienie, usunięcie)
 */
@Composable
internal fun LocationCard(
    card: LocationCardUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    elevation: Dp = 0.dp,
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val colors = WeatherThemeTokens.colors
    // Obowiązujące ostrzeżenie barwi całą kartę kolorem swojego stopnia (czerwony — najwyższy).
    val alertColors = if (card.isUnavailable) null else card.alert?.level?.colors
    val containerColor = when {
        card.isUnavailable -> if (colors.isDark) DISABLED_CARD_DARK else DISABLED_CARD_LIGHT
        alertColors != null -> alertColors.container
        else -> colors.listCard
    }
    val contentColor = when {
        card.isUnavailable -> if (colors.isDark) DISABLED_CONTENT_DARK else DISABLED_CONTENT_LIGHT
        alertColors != null -> alertColors.content
        else -> colors.onBackground
    }
    val secondaryColor = if (card.isUnavailable) {
        if (colors.isDark) DISABLED_SECONDARY_DARK else DISABLED_SECONDARY_LIGHT
    } else {
        colors.textSecondary
    }
    val iconHolderColor = if (card.isUnavailable) {
        if (colors.isDark) DISABLED_ICON_HOLDER_DARK else DISABLED_ICON_HOLDER_LIGHT
    } else {
        colors.iconHolder
    }
    val shape = CircleShape
    val range = if (!card.isUnavailable && card.high != null && card.low != null) {
        stringResource(R.string.locations_high_low, card.high, card.low)
    } else {
        null
    }
    // Surface z `onClick` przycina falę dotyku do kształtu, a cień rysuje poza nim.
    Surface(
        onClick = onClick,
        enabled = !card.isUnavailable,
        modifier = modifier
            .fillMaxWidth()
            .height(CARD_HEIGHT)
            .semantics { if (actions.isNotEmpty()) customActions = actions },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = elevation,
    ) {
        Row(Modifier.padding(start = 18.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).background(iconHolderColor, CircleShape), contentAlignment = Alignment.Center) {
                WeatherIcon(
                    card.glyph ?: WeatherGlyph.UNKNOWN,
                    Modifier.size(32.dp).alpha(if (card.isUnavailable) DISABLED_ICON_ALPHA else 1f),
                )
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(card.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (card.isUnavailable) {
                    Text(
                        stringResource(R.string.locations_no_data),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (card.alert != null) {
                    AlertLine(card.alert)
                } else if (card.condition != null) {
                    Text(
                        card.condition,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (range != null) {
                    Text(
                        "${card.high} ${card.low}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        modifier = Modifier.semantics { contentDescription = range },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (card.isUnavailable) WeatherFormatter.MISSING else (card.temperature ?: WeatherFormatter.MISSING),
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** „⚠ tytuł ostrzeżenia” w miejscu warunków; przy kilku ostrzeżeniach dopisane „+2”. */
@Composable
private fun AlertLine(alert: AlertBadgeUi) {
    val more = alert.more.takeIf { it > 0 }
    val moreDescription = more?.let { stringResource(R.string.locations_alert_more_description, it) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // Bez osobnego scalania — czytnik ekranu czyta ostrzeżenie razem z całą kartą.
        modifier = Modifier.testTag(LocationsTestTags.ALERT),
    ) {
        UiIcon(UiGlyph.ALERT, Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            alert.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (more != null && moreDescription != null) {
            Text(
                stringResource(R.string.locations_alert_more, more),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp).semantics { contentDescription = moreDescription },
            )
        }
    }
}

/** Duży przycisk szukania w rogu ekranu, jak na makiecie. */
@Composable
private fun SearchButton(onClick: () -> Unit) {
    val colors = WeatherThemeTokens.colors
    val description = stringResource(R.string.locations_search)
    Surface(
        onClick = onClick,
        modifier = Modifier.size(68.dp).testTag(LocationsTestTags.SEARCH).semantics { contentDescription = description },
        shape = RoundedCornerShape(22.dp),
        color = colors.fab,
        contentColor = colors.onFab,
        shadowElevation = 6.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            UiIcon(UiGlyph.SEARCH, Modifier.size(28.dp))
        }
    }
}
