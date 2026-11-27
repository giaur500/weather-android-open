package emsoft.weather.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.designsystem.theme.colors
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.SynopticCommentaryUi
import kotlinx.coroutines.launch

/**
 * Karta obowiązujących ostrzeżeń w szczegółach prognozy, w kolorze stopnia ostrzeżenia
 * (czerwony — najwyższy). Jedno ostrzeżenie to zwykła karta. Kilka — jedna karta z pagerem:
 * u góry licznik „1/3” ze strzałkami, a kolor karty płynnie przechodzi do stopnia bieżącej strony.
 *
 * Strona domyślnie pokazuje tylko ikonę z tytułem i wyraźne „Od … / Do …”. Stuknięcie („Więcej”)
 * rozwija opis, zalecenia, wystawcę ze źródłem i zastrzeżenie serwisu.
 */
@Composable
fun AlertCard(alerts: List<AlertUi>, modifier: Modifier = Modifier) {
    if (alerts.isEmpty()) return
    val pager = rememberPagerState { alerts.size }
    val current = alerts[pager.currentPage.coerceIn(alerts.indices)]
    val target = current.level.colors
    val container = animateColorAsState(target.container, label = "alert_container")
    val content by animateColorAsState(target.content, label = "alert_content")
    Surface(
        modifier = modifier.fillMaxWidth().testTag(UiTestTags.ALERT_CARD),
        shape = CardShape,
        color = Color.Transparent,
        contentColor = content,
    ) {
        Column(
            Modifier
                .drawBehind { drawRect(container.value) }
                .padding(vertical = 16.dp),
        ) {
            if (alerts.size == 1) {
                AlertPage(alerts.single())
            } else {
                PagerHeader(pager, alerts.size)
                HorizontalPager(state = pager, verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) { page ->
                    AlertPage(alerts[page])
                }
            }
        }
    }
}

/** Licznik „1/3” ze strzałkami — także dla czytników ekranu, którym trudno przewijać palcem. */
@Composable
private fun PagerHeader(pager: PagerState, count: Int) {
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = { scope.launch { pager.animateScrollToPage(page - 1) } },
            enabled = page > 0,
            modifier = Modifier.testTag(UiTestTags.ALERT_PREVIOUS),
        ) {
            UiIcon(UiGlyph.CHEVRON_LEFT, contentDescription = stringResource(R.string.ui_alert_previous))
        }
        val description = stringResource(R.string.ui_alert_counter_description, page + 1, count)
        Text(
            text = stringResource(R.string.ui_alert_counter, page + 1, count),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(UiTestTags.ALERT_COUNTER).semantics { contentDescription = description },
        )
        IconButton(
            onClick = { scope.launch { pager.animateScrollToPage(page + 1) } },
            enabled = page < count - 1,
            modifier = Modifier.testTag(UiTestTags.ALERT_NEXT),
        ) {
            UiIcon(UiGlyph.CHEVRON_RIGHT, contentDescription = stringResource(R.string.ui_alert_next))
        }
    }
}

@Composable
private fun AlertPage(alert: AlertUi) {
    var expanded by rememberSaveable(alert.id) { mutableStateOf(false) }
    // Domyślnie tylko tytuł i daty; reszta — po „Więcej”, o ile jest co pokazać.
    val expandable = alert.description != null ||
        alert.instruction != null ||
        alert.issuer != null ||
        alert.source != null ||
        alert.disclaimer != null
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (expandable) Modifier.clickable { expanded = !expanded } else Modifier)
            .padding(horizontal = 20.dp)
            .testTag(UiTestTags.ALERT_PAGE),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UiIcon(UiGlyph.ALERT, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(alert.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Validity(alert)
        if (expanded) {
            alert.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            alert.instruction?.let { instruction ->
                Text(stringResource(R.string.ui_alert_instruction), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(instruction, style = MaterialTheme.typography.bodyMedium)
            }
            alert.issuer?.let { Text(stringResource(R.string.ui_alert_issuer, it), style = MaterialTheme.typography.bodySmall) }
            alert.source?.let { source ->
                val url = alert.sourceUrl
                Text(
                    text = source,
                    style = MaterialTheme.typography.bodySmall.copy(textDecoration = if (url != null) TextDecoration.Underline else null),
                    modifier = if (url != null) {
                        // Brak przeglądarki w urządzeniu nie może wywrócić ekranu.
                        Modifier.clickable { runCatching { uriHandler.openUri(url) } }.testTag(UiTestTags.ALERT_SOURCE)
                    } else {
                        Modifier.testTag(UiTestTags.ALERT_SOURCE)
                    },
                )
            }
            alert.disclaimer?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        if (expandable) {
            Text(
                text = stringResource(if (expanded) R.string.ui_alert_less else R.string.ui_alert_more),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(UiTestTags.ALERT_MORE),
            )
        }
    }
}

/** „Od: …” i „Do: …” — wyraźnie, z pogrubionymi etykietami; bez końca — „do odwołania”. */
@Composable
private fun Validity(alert: AlertUi) {
    Column(Modifier.testTag(UiTestTags.ALERT_VALIDITY).semantics(mergeDescendants = true) {}) {
        alert.from?.let { ValidityLine(stringResource(R.string.ui_alert_from), it) }
        ValidityLine(stringResource(R.string.ui_alert_to), alert.to ?: stringResource(R.string.ui_alert_until_cancelled))
    }
}

@Composable
private fun ValidityLine(label: String, value: String) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$label: ") }
            append(value)
        },
        style = MaterialTheme.typography.bodyMedium,
    )
}

/**
 * Karta komentarza synoptyka wzorowana na [AlertCard], ale w neutralnych barwach zwykłej karty
 * ([WeatherThemeTokens.colors.card]). Domyślnie pokazuje tytuł, datę publikacji, krótki fragment
 * tekstu i przycisk „Więcej”; stuknięcie rozwija pełny komentarz, autora i link do źródła.
 */
@Composable
fun SynopticCommentaryCard(
    commentary: SynopticCommentaryUi,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    var expanded by rememberSaveable(commentary.id) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Surface(
        modifier = modifier.fillMaxWidth().testTag(UiTestTags.SYNOPTIC_CARD),
        shape = CardShape,
        color = colors.card,
        contentColor = colors.onCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UiIcon(UiGlyph.CLOUD, Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(commentary.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            commentary.publishedAt?.let { published ->
                ValidityLine(stringResource(R.string.ui_commentary_published), published)
            }
            if (expanded) {
                Text(commentary.body, style = MaterialTheme.typography.bodyMedium)
                commentary.author?.let { author ->
                    Text(
                        text = stringResource(R.string.ui_commentary_author, author),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                commentary.source?.let { source ->
                    val url = commentary.sourceUrl
                    Text(
                        text = source,
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDecoration = if (url != null) TextDecoration.Underline else null,
                        ),
                        color = colors.textSecondary,
                        modifier = if (url != null) {
                            Modifier.clickable { runCatching { uriHandler.openUri(url) } }.testTag(UiTestTags.SYNOPTIC_SOURCE)
                        } else {
                            Modifier.testTag(UiTestTags.SYNOPTIC_SOURCE)
                        },
                    )
                }
            } else {
                Text(
                    text = commentary.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(if (expanded) R.string.ui_alert_less else R.string.ui_alert_more),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(UiTestTags.SYNOPTIC_MORE),
            )
        }
    }
}
