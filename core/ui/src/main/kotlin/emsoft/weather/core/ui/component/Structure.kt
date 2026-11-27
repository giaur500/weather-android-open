package emsoft.weather.core.ui.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.model.ErrorKind
import kotlinx.coroutines.delay

/** Znaczniki testowe wspólnych kompozycji. */
object UiTestTags {
    const val BACK = "ui_back"
    const val LOADING = "ui_loading"
    const val RETRY = "ui_retry"
    const val SOURCE = "ui_source"
    const val CONTENT = "ui_content"
    const val HOUR = "ui_hour"
    const val DAY = "ui_day"
    const val DAYS_HEADER = "ui_days_header"
    const val METRIC_HOUR = "ui_metric_hour"
    const val METRIC_SUMMARY = "ui_metric_summary"
    const val METRIC_HOURS = "ui_metric_hours"
    const val TILE_PRECIPITATION = "ui_tile_precipitation"
    const val TILE_WIND = "ui_tile_wind"
    const val TILE_SUN = "ui_tile_sun"
    const val TILE_UV = "ui_tile_uv"
    const val TILE_AIR_QUALITY = "ui_tile_air_quality"
    const val TILE_VISIBILITY = "ui_tile_visibility"
    const val TILE_HUMIDITY = "ui_tile_humidity"
    const val TILE_PRESSURE = "ui_tile_pressure"
    const val ALERT_CARD = "ui_alert_card"
    const val ALERT_PAGE = "ui_alert_page"
    const val ALERT_PREVIOUS = "ui_alert_previous"
    const val ALERT_NEXT = "ui_alert_next"
    const val ALERT_COUNTER = "ui_alert_counter"
    const val ALERT_VALIDITY = "ui_alert_validity"
    const val ALERT_MORE = "ui_alert_more"
    const val ALERT_SOURCE = "ui_alert_source"
    const val SYNOPTIC_CARD = "ui_synoptic_card"
    const val SYNOPTIC_MORE = "ui_synoptic_more"
    const val SYNOPTIC_SOURCE = "ui_synoptic_source"
    const val HOURLY_TEMP_SWITCH = "ui_hourly_temp_switch"
    const val HOURLY_TEMP_AIR = "ui_hourly_temp_air"
    const val HOURLY_TEMP_GROUND = "ui_hourly_temp_ground"
    const val HOURLY_TEMP_GROUND_MIN = "ui_hourly_temp_ground_min"
    const val HOURLY_TEMP_GROUND_AVG = "ui_hourly_temp_ground_avg"
    const val HOURLY_TEMP_GROUND_MAX = "ui_hourly_temp_ground_max"
    const val TILE_PRESSURE_SURFACE = "ui_tile_pressure_surface"
}

/** Zaokrąglenie kart i kafelków. */
val CardCorner = 28.dp

/** Współdzielony kształt kart i kafelków. */
val CardShape = RoundedCornerShape(CardCorner)

/** Margines treści ekranów szczegółowych (miara, słońce, jakość powietrza). */
val DETAIL_SCREEN_PADDING = 21.dp

/**
 * Nagłówek ekranu: strzałka wstecz, tytuł i opcjonalny podtytuł, a po prawej [actions]
 * (np. „Zapisz"). Kolor bierze z otoczenia.
 */
@Composable
fun ScreenTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag(UiTestTags.BACK)) {
            UiIcon(UiGlyph.BACK, contentDescription = stringResource(R.string.ui_back))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (actions != null) {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** Karta z nagłówkiem (ikona + tytuł); kliknięcie całej karty jest opcjonalne. */
@Composable
fun SectionCard(
    icon: UiGlyph,
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(vertical = 16.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                UiIcon(icon, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
    if (onClick != null) {
        Surface(onClick, modifier.fillMaxWidth(), shape = CardShape, color = colors.card, contentColor = colors.onCard, content = body)
    } else {
        Surface(modifier.fillMaxWidth(), shape = CardShape, color = colors.card, contentColor = colors.onCard, content = body)
    }
}

/** Etykieta źródła danych pod treścią ekranu; gdy [onClick] jest podane, kliknięcie otwiera stronę serwisu. */
@Composable
fun SourceChip(
    name: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    val description = stringResource(R.string.ui_source_description, name)
    val chipModifier = modifier.testTag(UiTestTags.SOURCE).semantics { contentDescription = description }
    val label: @Composable () -> Unit = {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.let { base ->
                if (onClick != null) base.copy(textDecoration = TextDecoration.Underline) else base
            },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = chipModifier,
            shape = CircleShape,
            color = colors.card,
            contentColor = colors.onCard,
            content = label,
        )
    } else {
        Surface(
            modifier = chipModifier,
            shape = CircleShape,
            color = colors.card,
            contentColor = colors.onCard,
            content = label,
        )
    }
}

/** Opóźnienie pokazania wskaźnika — przy odczycie z pamięci podręcznej ekran nie mruga kółkiem. */
private const val LOADING_INDICATOR_DELAY_MS = 150L

/** Wypełniacz ekranu na czas pierwszego wczytania danych. */
@Composable
fun LoadingPane(
    modifier: Modifier = Modifier,
    indicatorDelayMs: Long = LOADING_INDICATOR_DELAY_MS,
) {
    val description = stringResource(R.string.ui_loading)
    var showIndicator by remember(indicatorDelayMs) { mutableStateOf(indicatorDelayMs <= 0L) }
    LaunchedEffect(indicatorDelayMs) {
        if (indicatorDelayMs > 0L) {
            delay(indicatorDelayMs)
            showIndicator = true
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(UiTestTags.LOADING)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (showIndicator) {
            CircularProgressIndicator()
        }
    }
}

/** Komunikat na cały ekran z opcjonalnym przyciskiem ponowienia. */
@Composable
fun MessagePane(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    isRetrying: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRetry,
                enabled = !isRetrying,
                modifier = Modifier.testTag(UiTestTags.RETRY),
            ) {
                if (isRetrying) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(stringResource(R.string.ui_retry))
            }
        }
    }
}

/** Komunikat błędu źródła danych w języku interfejsu. */
@Composable
@ReadOnlyComposable
fun errorMessage(kind: ErrorKind): String = stringResource(
    when (kind) {
        ErrorKind.NO_CONNECTION -> R.string.ui_error_no_connection
        ErrorKind.SERVER -> R.string.ui_error_server
        ErrorKind.API_KEY_REJECTED -> R.string.ui_error_api_key
        ErrorKind.CONFIGURATION_REQUIRED -> R.string.ui_error_configuration_required
        ErrorKind.LOCATION_NOT_SUPPORTED -> R.string.ui_error_location_not_supported
        ErrorKind.MALFORMED -> R.string.ui_error_malformed
        ErrorKind.UNKNOWN -> R.string.ui_error_unknown
    },
)

/** Komunikat błędu odświeżania, gdy ekran nadal pokazuje dane z poprzedniego pobrania. */
@Composable
@ReadOnlyComposable
fun staleDataMessage(kind: ErrorKind): String =
    stringResource(R.string.ui_error_showing_cached, errorMessage(kind))

/**
 * Ustawia kolor ikon pasków systemowych odpowiednio do tła ekranu: [dark] = ciemne ikony
 * (na jasnym tle). Ekrany lokalizacji mają własny motyw dnia i nocy, więc każdy ustawia to sam.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, dark) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = dark
                isAppearanceLightNavigationBars = dark
            }
        }
        onDispose { }
    }
}

/** Odszukuje [Activity] z dowolnego [Context] (np. opakowanego przez `ContextWrapper`). */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
