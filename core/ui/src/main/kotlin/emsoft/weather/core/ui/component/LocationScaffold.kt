package emsoft.weather.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.designsystem.theme.isAppInDarkTheme
import emsoft.weather.core.ui.appearance.locationScreenIsDark
import emsoft.weather.core.ui.model.ErrorKind

/** Największa szerokość treści — na tabletach karty nie rozciągają się na cały ekran. */
private val CONTENT_MAX_WIDTH = 840.dp

/** Margines treści od krawędzi ekranu. */
val SCREEN_PADDING = 14.dp

/**
 * Wspólny szkielet ekranów jednej lokalizacji (szczegóły, prognoza wielodniowa, godziny miary,
 * słońce, jakość powietrza): dobiera motyw dzień/noc według [isNight] i motywu aplikacji, ustawia
 * ikony pasków systemowych i buduje [ScreenScaffold].
 *
 * @param forceLightOnSky `true`, gdy tło ekranu jest ciemne mimo dziennego motywu (burzowe niebo)
 */
@Composable
fun LocationScreenFrame(
    isNight: Boolean?,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    refreshError: ErrorKind? = null,
    onMessageShown: () -> Unit = {},
    forceLightOnSky: Boolean = false,
    background: @Composable (titleBarBottom: Dp, dark: Boolean) -> Unit = { _, _ -> },
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable (lightOnSky: Boolean) -> Unit,
) {
    // Ciemny motyw aplikacji: zawsze ciemno, także za dnia; jasny: ciemno tylko nocą w danym miejscu.
    val dark = locationScreenIsDark(isAppInDarkTheme(), isNight)
    WeatherTheme(darkTheme = dark) {
        val lightOnSky = dark || forceLightOnSky
        SystemBarIcons(dark = !lightOnSky)
        ScreenScaffold(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            modifier = modifier,
            message = refreshError?.let { staleDataMessage(it) },
            onMessageShown = onMessageShown,
            contentColor = if (lightOnSky && !dark) Color.White else WeatherThemeTokens.colors.onBackground,
            background = { titleBarBottom -> background(titleBarBottom, dark) },
            actions = actions,
        ) {
            content(lightOnSky)
        }
    }
}

/**
 * Szkielet ekranu z nagłówkiem: tło, strzałka wstecz z tytułem, miejsce na treść i jednorazowe
 * komunikaty. Paski systemowe są przezroczyste, więc szkielet sam odsuwa treść od ich krawędzi.
 *
 * @param message komunikat do jednorazowego pokazania; po zniknięciu wywoływane jest [onMessageShown]
 * @param contentColor kolor nagłówka i treści leżącej bezpośrednio na tle
 * @param background ilustracja pod całym ekranem (np. niebo); domyślnie samo tło motywu. Dostaje
 *   dolną krawędź paska tytułu (od góry ekranu, razem z paskiem stanu) — `Dp.Unspecified`, dopóki
 *   pasek nie jest zmierzony — żeby mogła zostawić pod nim czyste tło
 * @param actions przyciski po prawej stronie nagłówka (np. „Zapisz")
 */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    message: String? = null,
    onMessageShown: () -> Unit = {},
    contentColor: Color = WeatherThemeTokens.colors.onBackground,
    background: @Composable (titleBarBottom: Dp) -> Unit = {},
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val latestMessage by rememberUpdatedState(message)
    val latestOnMessageShown by rememberUpdatedState(onMessageShown)
    if (message != null) {
        LaunchedEffect(message) {
            try {
                snackbarHostState.showSnackbar(message)
            } finally {
                // Czyścimy tylko, gdy żaden nowszy komunikat nie zastąpił właśnie tego.
                if (latestMessage == message) latestOnMessageShown()
            }
        }
    }
    // Pasek tytułu leży w lewym górnym rogu szkieletu, więc jego wysokość to zarazem dolna krawędź.
    val titleBarBottomState = remember { mutableStateOf(Dp.Unspecified) }
    val density = LocalDensity.current
    Box(modifier.fillMaxSize().background(WeatherThemeTokens.colors.background)) {
        BackgroundHost(titleBarBottom = { titleBarBottomState.value }, background = background)
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = contentColor,
            topBar = {
                ScreenTopBar(
                    title = title,
                    subtitle = subtitle,
                    onBack = onBack,
                    actions = actions,
                    modifier = Modifier
                        .onSizeChanged { titleBarBottomState.value = with(density) { it.height.toDp() } }
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) { content() }
        }
    }
}

/** Odczyt dolnej krawędzi paska tytułu zostaje przy samym tle, bez rekompozycji całej treści ekranu. */
@Composable
private fun BackgroundHost(titleBarBottom: () -> Dp, background: @Composable (Dp) -> Unit) {
    background(titleBarBottom())
}

/**
 * Przewijana kolumna treści z odświeżaniem przez pociągnięcie w dół. Treść jest wyśrodkowana
 * i ma ograniczoną szerokość.
 *
 * @param horizontalPadding margines treści; zero, gdy ekran ma elementy od krawędzi do krawędzi
 *   i sam odsuwa pozostałe o [SCREEN_PADDING]
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableColumn(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = SCREEN_PADDING,
    content: @Composable ColumnScope.() -> Unit,
) {
    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag(UiTestTags.CONTENT),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth().padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(15.dp),
                content = content,
            )
        }
    }
}

/**
 * Leniwa wersja [RefreshableColumn] dla rozbudowanych ekranów (np. szczegółów prognozy):
 * sekcje poniżej dolnej krawędzi ekranu powstają dopiero przy przewijaniu, zamiast wydłużać
 * pierwszą klatkę. [content] dostaje szerokość użyteczną pasa treści (po uwzględnieniu limitu
 * [CONTENT_MAX_WIDTH] i [horizontalPadding]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableLazyColumn(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = SCREEN_PADDING,
    content: LazyListScope.(contentWidth: Dp) -> Unit,
) {
    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
        val sidePadding = ((windowWidth - CONTENT_MAX_WIDTH) / 2).coerceAtLeast(0.dp) + horizontalPadding
        val contentWidth = (windowWidth - sidePadding * 2).coerceAtLeast(0.dp)
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag(UiTestTags.CONTENT),
            contentPadding = PaddingValues(horizontal = sidePadding),
            verticalArrangement = Arrangement.spacedBy(15.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content(contentWidth)
        }
    }
}
