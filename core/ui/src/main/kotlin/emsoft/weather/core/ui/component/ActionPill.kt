package emsoft.weather.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens

/**
 * Niebieska pastylka działania — jak „+" przy trafieniu wyszukiwarki i „Zapisz" w pasku
 * szczegółów miejscowości. [content] to ikona albo krótki napis (w kolorze `onAction`).
 */
@Composable
fun ActionPillButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Button
        },
        shape = CircleShape,
        color = colors.action,
        contentColor = colors.onAction,
    ) {
        PillRow(content)
    }
}

/**
 * Znaczek w miejscu pastylki, gdy działanie jest już wykonane (miejscowość na liście): jasne tło
 * w kolorze akcji, treść w kolorze akcji, bez kliknięcia. Osobny element dla czytników ekranu.
 */
@Composable
fun ActionPillBadge(
    contentDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    CompositionLocalProvider(LocalContentColor provides colors.action) {
        PillRow(
            content = content,
            modifier = modifier
                .background(colors.action.copy(alpha = BADGE_ALPHA), CircleShape)
                .semantics(mergeDescendants = true) { this.contentDescription = contentDescription },
        )
    }
}

@Composable
private fun PillRow(content: @Composable RowScope.() -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(ACTION_PILL_HEIGHT)
            .widthIn(min = ACTION_PILL_MIN_WIDTH)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Wymiary pastylki z wyników wyszukiwania (46 × 32 dp dla samej ikony). */
val ACTION_PILL_HEIGHT = 32.dp
val ACTION_PILL_MIN_WIDTH = 46.dp
private const val BADGE_ALPHA = 0.16f
