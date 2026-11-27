package emsoft.weather.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import emsoft.weather.feature.airquality.AirQualityKey
import emsoft.weather.feature.airquality.airQualityEntry
import emsoft.weather.feature.daily.DailyKey
import emsoft.weather.feature.daily.dailyEntry
import emsoft.weather.feature.forecast.ForecastKey
import emsoft.weather.feature.forecast.forecastEntry
import emsoft.weather.feature.locations.SearchKey
import emsoft.weather.feature.locations.locationsEntry
import emsoft.weather.feature.locations.searchEntry
import emsoft.weather.feature.map.PrecipitationMapKey
import emsoft.weather.feature.map.precipitationMapEntry
import emsoft.weather.feature.metric.MetricKey
import emsoft.weather.feature.metric.metricEntry
import emsoft.weather.feature.settings.BackendConfigKey
import emsoft.weather.feature.settings.SettingsKey
import emsoft.weather.feature.settings.backendConfigEntry
import emsoft.weather.feature.settings.settingsEntry
import emsoft.weather.feature.sun.SunKey
import emsoft.weather.feature.sun.sunEntry

/**
 * Nawigacja aplikacji (Navigation 3). Stos to lista kluczy; ekrany rejestrują moduły funkcji,
 * a przejścia między nimi są spinane tutaj, więc funkcje nie zależą od siebie nawzajem.
 *
 * Lista lokalizacji leży zawsze na dnie stosu; przy zimnym starcie nad nią mogą od razu leżeć
 * szczegóły aktualnej lokalizacji albo — ze skrótu ikony aplikacji — wybranej lokalizacji (decyduje
 * [StartViewModel]). Z listy prowadzą: szczegóły lokalizacji,
 * dalej prognoza wielodniowa oraz ekrany godzinowy miary i wschodu słońca, a obok wyszukiwarka i ustawienia.
 * Wyszukiwarka nie zostaje pod szczegółami wybranego trafienia — stamtąd „wstecz" prowadzi na listę.
 *
 * Ekrany zmieniają się od razu, bez animacji — tak jak rozmowy w Wiadomościach Google — w obie strony
 * i także przy geście „wstecz".
 *
 * @param startKeys stos na start; stos zapisany przez aktywność (obrót, powrót procesu) ma pierwszeństwo
 * @param stackRequest stos, który ma zastąpić bieżący (skrót ikony aplikacji przy działającej aplikacji);
 *   po podmianie wywoływane jest [onStackRequestDone]
 */
@Composable
fun WeatherNavDisplay(
    startKeys: List<NavKey>,
    modifier: Modifier = Modifier,
    stackRequest: StackRequest? = null,
    onStackRequestDone: (StackRequest) -> Unit = {},
) {
    val backStack = rememberNavBackStack(*startKeys.toTypedArray())
    val goBack: () -> Unit = { backStack.pop() }

    LaunchedEffect(stackRequest) {
        val request = stackRequest ?: return@LaunchedEffect
        backStack.resetTo(request.keys)
        onStackRequestDone(request)
    }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = goBack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            // ViewModel każdego ekranu żyje tak długo, jak jego wpis na stosie.
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { switchTo(newOnTop = true) },
        popTransitionSpec = { switchTo(newOnTop = true) },
        predictivePopTransitionSpec = { switchTo(newOnTop = false) },
        entryProvider = entryProvider {
            locationsEntry(
                onOpenLocation = { locationId, night -> backStack.push(ForecastKey(locationId, night)) },
                onOpenSearch = { backStack.push(SearchKey) },
                onOpenSettings = { backStack.push(SettingsKey) },
            )
            searchEntry(
                onBack = goBack,
                // Prognoza trafienia zastępuje wyszukiwarkę — „wstecz" ze szczegółów wraca prosto do listy.
                // („+" przy trafieniu zostawia wyszukiwarkę otwartą, żeby dodać kilka miejscowości).
                onOpenLocation = { locationId -> backStack.replace(SearchKey, ForecastKey(locationId)) },
            )
            forecastEntry(
                onBack = goBack,
                onOpenDay = { locationId, date, night -> backStack.push(DailyKey(locationId, date, night)) },
                onOpenMetric = { locationId, metric, night -> backStack.push(MetricKey(locationId, metric, night = night)) },
                onOpenSun = { locationId, night -> backStack.push(SunKey(locationId, night = night)) },
                onOpenAirQuality = { locationId, night -> backStack.push(AirQualityKey(locationId, night)) },
                onOpenMap = { locationId, night -> backStack.push(PrecipitationMapKey(locationId, night)) },
            )
            dailyEntry(
                onBack = goBack,
                onOpenMetric = { locationId, metric, date, night ->
                    backStack.push(MetricKey(locationId, metric, date, night))
                },
                onOpenSun = { locationId, date, night -> backStack.push(SunKey(locationId, date, night)) },
            )
            metricEntry(onBack = goBack)
            sunEntry(onBack = goBack)
            airQualityEntry(onBack = goBack)
            precipitationMapEntry(onBack = goBack)
            settingsEntry(
                onBack = goBack,
                onConfigureBackend = { backendId -> backStack.push(BackendConfigKey(backendId)) },
            )
            backendConfigEntry(onBack = goBack)
        },
    )
}

/**
 * Zmiana ekranu bez animacji. Stary ekran zostaje jeszcze przez dwie klatki w kompozycji, więc nowy leży
 * nad nim ([newOnTop]) i widać go od pierwszej klatki. Tylko w czasie gestu „wstecz" poprzedni ekran
 * leży pod zamykanym: do puszczenia widać zamykany, po puszczeniu od razu poprzedni.
 */
private fun switchTo(newOnTop: Boolean) = ContentTransform(
    targetContentEnter = EnterTransition.None,
    initialContentExit = ExitTransition.None,
    targetContentZIndex = if (newOnTop) 1f else -1f,
    sizeTransform = null,
)

/** Dokłada ekran, chyba że właśnie on jest na wierzchu (podwójne stuknięcie nie otwiera go dwa razy). */
private fun NavBackStack<NavKey>.push(key: NavKey) {
    if (lastOrNull() != key) add(key)
}

/**
 * Zamienia ekran [current] z wierzchu na [key]: zamykany ekran znika ze stosu (razem ze swoim
 * ViewModelem), zanim pokaże się nowy. Gdy na wierzchu jest co innego — zwykłe [push].
 */
private fun NavBackStack<NavKey>.replace(current: NavKey, key: NavKey) {
    if (lastOrNull() == current) set(lastIndex, key) else push(key)
}

/**
 * Zastępuje cały stos przez [keys]. Wspólny początek — lista lokalizacji na dnie — zostaje ze swoim
 * stanem i ViewModelem; zdjęte ekrany tracą swoje ViewModele jak przy zwykłym „wstecz".
 */
private fun NavBackStack<NavKey>.resetTo(keys: List<NavKey>) {
    val common = zip(keys).takeWhile { (current, wanted) -> current == wanted }.size
    while (size > common) removeAt(lastIndex)
    addAll(keys.drop(common))
}

/** Zdejmuje ekran z wierzchu; ekran startowy zostaje. */
private fun NavBackStack<NavKey>.pop() {
    if (size > 1) removeAt(lastIndex)
}
