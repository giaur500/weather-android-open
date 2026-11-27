package emsoft.weather.feature.locations.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.component.LoadingPane
import emsoft.weather.core.ui.component.MessagePane
import emsoft.weather.core.ui.component.SystemBarIcons
import emsoft.weather.core.ui.component.ActionPillBadge
import emsoft.weather.core.ui.component.ActionPillButton
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.core.ui.component.errorMessage
import emsoft.weather.feature.locations.R
import emsoft.weather.feature.locations.presentation.SearchResultUi
import emsoft.weather.feature.locations.presentation.SearchResultsUi
import emsoft.weather.feature.locations.presentation.SearchUiState
import emsoft.weather.core.ui.R as UiR

/** Znaczniki testowe wyszukiwarki. */
object SearchTestTags {
    const val QUERY = "search_query"
    const val CLEAR = "search_clear"
    const val RESULT = "search_result"
    const val ADD = "search_add"
    const val ADDED = "search_added"
    const val HINT = "search_hint"
}

/** Wymiary z makiety: wiersz trafienia i przycisk dodawania w kształcie pastylki. */
private val ROW_MIN_HEIGHT = 48.dp

/**
 * Wyszukiwarka miejscowości. Bezstanowa: dostaje [SearchUiState] i zgłasza zdarzenia. Pole
 * tekstowe dostaje fokus od razu, a wyniki pojawiają się w trakcie pisania. Stuknięcie trafienia
 * pokazuje jego prognozę; na listę zapisanych dodaje przycisk „+" po prawej.
 */
@Composable
internal fun SearchScreen(
    uiState: SearchUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onResultClick: (locationId: String) -> Unit,
    onAddClick: (locationId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WeatherThemeTokens.colors
    SystemBarIcons(dark = !colors.isDark)
    val focusRequester = remember { FocusRequester() }
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focusedOnce) {
            focusedOnce = true
            focusRequester.requestFocus()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.listCard,
        contentColor = colors.onBackground,
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag(UiTestTags.BACK)) {
                        UiIcon(UiGlyph.BACK, contentDescription = stringResource(UiR.string.ui_back))
                    }
                    TextField(
                        value = uiState.query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f).focusRequester(focusRequester).testTag(SearchTestTags.QUERY),
                        placeholder = { Text(stringResource(R.string.search_placeholder)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.testTag(SearchTestTags.CLEAR)) {
                            UiIcon(UiGlyph.CLOSE, contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.textSecondary)
            }
        },
    ) { padding ->
        // Wyniki nie chowają się pod klawiaturą.
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            when (val results = uiState.results) {
                SearchResultsUi.Idle -> Text(
                    stringResource(R.string.search_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 21.dp, vertical = 16.dp).testTag(SearchTestTags.HINT),
                )
                SearchResultsUi.Searching -> LoadingPane()
                is SearchResultsUi.Empty -> MessagePane(stringResource(R.string.search_empty, results.query))
                SearchResultsUi.Unsupported -> MessagePane(stringResource(R.string.search_unsupported))
                is SearchResultsUi.Failed -> MessagePane(errorMessage(results.error), onRetry = onSearch)
                is SearchResultsUi.Found -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp),
                ) {
                    items(results.items, key = { it.id }) { result ->
                        ResultRow(
                            result = result,
                            onClick = { onResultClick(result.id) },
                            onAdd = { onAddClick(result.id) },
                        )
                    }
                }
            }
        }
    }
}

/** Trafienie: nazwa (stuknięcie pokazuje prognozę) i przycisk dodania do listy albo znaczek „zapisana". */
@Composable
private fun ResultRow(result: SearchResultUi, onClick: () -> Unit, onAdd: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(SearchTestTags.RESULT)
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(start = 21.dp, end = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            result.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        if (result.isSaved) SavedBadge(result.title) else AddButton(result.title, onAdd)
    }
}

/** Niebieska pastylka z plusem — dodaje miejscowość do zapisanych. */
@Composable
private fun AddButton(title: String, onClick: () -> Unit) {
    ActionPillButton(
        onClick = onClick,
        contentDescription = stringResource(R.string.search_add, title),
        modifier = Modifier.testTag(SearchTestTags.ADD),
    ) {
        UiIcon(UiGlyph.ADD, Modifier.size(16.dp))
    }
}

/** Miejscowość jest już na liście: w miejscu przycisku zostaje znaczek, którego nie da się nacisnąć. */
@Composable
private fun SavedBadge(title: String) {
    // Przycisk „+" zajmuje co najmniej 48 dp (obszar dotyku) — znaczek trzyma ten sam układ wiersza.
    // Osobny element dla czytników ekranu — inaczej zlałby się z nazwą w klikalnym wierszu.
    ActionPillBadge(
        contentDescription = stringResource(R.string.search_added, title),
        modifier = Modifier.padding(horizontal = 1.dp).testTag(SearchTestTags.ADDED),
    ) {
        UiIcon(UiGlyph.CHECK, Modifier.size(16.dp))
    }
}
