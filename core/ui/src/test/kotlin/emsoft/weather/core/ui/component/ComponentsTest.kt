package emsoft.weather.core.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.ui.format.Measure
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricExtraKind
import emsoft.weather.core.ui.model.MetricExtraUi
import emsoft.weather.core.ui.model.MetricHourUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.MetricSummaryUi
import emsoft.weather.core.ui.model.PressureTileUi
import emsoft.weather.core.ui.preview.SampleUi
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Wspólne kompozycje dostają gotowe modele — test sprawdza, co widać i co da się kliknąć. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w412dp-h2000dp")
class ComponentsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent { WeatherTheme(darkTheme = true) { Surface { content() } } }
    }

    @Test
    fun `grid draws a tile for every measure with data`() {
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = {}) }

        listOf(
            UiTestTags.TILE_PRECIPITATION to "Opady",
            UiTestTags.TILE_WIND to "Wiatr",
            UiTestTags.TILE_SUN to "Wschód i zachód słońca",
            UiTestTags.TILE_UV to "Indeks UV",
            UiTestTags.TILE_AIR_QUALITY to "Jakość powietrza",
            UiTestTags.TILE_VISIBILITY to "Widoczność",
            UiTestTags.TILE_HUMIDITY to "Wilgotność",
            UiTestTags.TILE_PRESSURE to "Ciśnienie",
        ).forEach { (tag, title) -> composeRule.onNodeWithTag(tag).assertTextContains(title) }
    }

    @Test
    fun `tiles show values from the model`() {
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = {}) }

        composeRule.onNodeWithTag(UiTestTags.TILE_PRECIPITATION).assertTextContains("<0,1")
        composeRule.onNodeWithTag(UiTestTags.TILE_PRECIPITATION).assertTextContains("Dzienna suma opadów śniegu")
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).assertTextContains("14")
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).assertTextContains("km/godz.")
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).assertTextContains("Skąd: płd.")
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).assertTextContains("06:57")
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).assertTextContains("15:28")
        composeRule.onNodeWithTag(UiTestTags.TILE_UV).assertTextContains("Niski")
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).assertTextContains("Przeciętna")
        composeRule.onNodeWithTag(UiTestTags.TILE_VISIBILITY).assertTextContains("16")
        composeRule.onNodeWithTag(UiTestTags.TILE_HUMIDITY).assertTextContains("88%")
        composeRule.onNodeWithTag(UiTestTags.TILE_HUMIDITY).assertTextContains("Punkt rosy")
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertTextContains("1002")
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertTextContains("hPa")
    }

    @Test
    fun `tiles with an hourly screen report their measure`() {
        val clicked = mutableListOf<MetricKind>()
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = { clicked += it }) }

        listOf(
            UiTestTags.TILE_PRECIPITATION,
            UiTestTags.TILE_WIND,
            UiTestTags.TILE_UV,
            UiTestTags.TILE_VISIBILITY,
            UiTestTags.TILE_HUMIDITY,
            UiTestTags.TILE_PRESSURE,
        ).forEach { composeRule.onNodeWithTag(it).assertHasClickAction().performClick() }

        assertEquals(
            listOf(
                MetricKind.PRECIPITATION, MetricKind.WIND, MetricKind.UV,
                MetricKind.VISIBILITY, MetricKind.HUMIDITY, MetricKind.PRESSURE,
            ),
            clicked,
        )
        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).assertHasNoClickAction()
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).assertHasNoClickAction()
    }

    @Test
    fun `without hourly data the tiles only show their values`() {
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = null) }

        listOf(
            UiTestTags.TILE_PRECIPITATION,
            UiTestTags.TILE_WIND,
            UiTestTags.TILE_UV,
            UiTestTags.TILE_VISIBILITY,
            UiTestTags.TILE_HUMIDITY,
            UiTestTags.TILE_PRESSURE,
        ).forEach { composeRule.onNodeWithTag(it).assertHasNoClickAction() }
        composeRule.onNodeWithTag(UiTestTags.TILE_WIND).assertTextContains("14")
    }

    @Test
    fun `sun tile opens its own screen`() {
        var clicks = 0
        val metrics = mutableListOf<MetricKind>()
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = { metrics += it }, onSunClick = { clicks++ }) }

        composeRule.onNodeWithTag(UiTestTags.TILE_SUN).assertHasClickAction().performClick()

        assertEquals(1, clicks)
        assertEquals(emptyList<MetricKind>(), metrics)
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).assertHasNoClickAction()
    }

    @Test
    fun `air quality tile opens its own screen`() {
        var clicks = 0
        show { TilesGrid(SampleUi.nightTiles, onMetricClick = {}, onAirQualityClick = { clicks++ }) }

        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).assertHasClickAction().performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun `tiles without data are not drawn`() {
        show { TilesGrid(SampleUi.selectedDayTiles, onMetricClick = {}) }

        composeRule.onNodeWithTag(UiTestTags.TILE_HUMIDITY).assertExists()
        composeRule.onNodeWithTag(UiTestTags.TILE_AIR_QUALITY).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.TILE_VISIBILITY).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertDoesNotExist()
        composeRule.onNodeWithText("Punkt rosy").assertDoesNotExist()
    }

    @Test
    fun `number of columns follows the width`() {
        assertEquals(2, tileColumns(320.dp))
        assertEquals(2, tileColumns(380.dp))
        assertEquals(3, tileColumns(650.dp))
        assertEquals(4, tileColumns(808.dp))
        assertEquals(4, tileColumns(1400.dp))
    }

    @Test
    fun `hourly card starts with now`() {
        show { HourlyCard(SampleUi.nightHours) }

        composeRule.onNodeWithText("Prognoza godzinowa").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR).onFirst().assertTextContains("Teraz")
        composeRule.onAllNodesWithTag(UiTestTags.HOUR).onFirst().assertTextContains("6°")
        composeRule.onAllNodesWithTag(UiTestTags.HOUR).onFirst().assertTextContains("10%")
        composeRule.onNodeWithText("22:00").assertExists()
    }

    @Test
    fun `hourly card can open further along`() {
        show { HourlyCard(SampleUi.nightHours, initialIndex = 9) }

        // Pasek zaczyna się od wskazanej godziny; wcześniejsze zostają poza ekranem.
        composeRule.onNodeWithText("06:00").assertExists()
        composeRule.onNodeWithText("Teraz").assertDoesNotExist()
        composeRule.onNodeWithText("22:00").assertDoesNotExist()
    }

    @Test
    fun `day pills report the chosen day`() {
        val clicked = mutableListOf<String>()
        show { DayPillsRow(SampleUi.days, onDayClick = { clicked += it }) }

        composeRule.onNodeWithText("Wt.").performClick()

        assertEquals(listOf("2026-11-17"), clicked)
        composeRule.onAllNodesWithTag(UiTestTags.DAY).onFirst().assertTextContains("Dziś")
        composeRule.onAllNodesWithTag(UiTestTags.DAY).onFirst().assertTextContains("16.11")
    }

    @Test
    fun `selected pill is marked and visible from the start`() {
        show { DayPillsRow(SampleUi.days, onDayClick = {}, selectedId = "2026-11-25") }

        // Ostatni dzień jest zaznaczony i od razu na ekranie, więc początek paska się nie mieści.
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("25.11")).assertIsSelected()
        composeRule.onNode(hasTestTag(UiTestTags.DAY) and hasText("24.11")).assertIsNotSelected()
        composeRule.onNodeWithText("Dziś").assertDoesNotExist()
    }

    @Test
    fun `wind card shows the highest value, gusts and the hours from now`() {
        show { MetricSummaryCard(SampleUi.windDetails) }

        composeRule.onNodeWithText("Dzisiejsza najwyższa wartość").assertExists()
        composeRule.onNodeWithText("16 km/godz.").assertExists()
        composeRule.onNodeWithText("Porywy do 29 km/godz.").assertExists()
        with(composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst()) {
            assertTextContains("płd.-wsch.")
            assertTextContains("11")
            assertTextContains("Teraz")
        }
    }

    @Test
    fun `wind column shows the gust under the speed`() {
        val gusty = SampleUi.windDetails.copy(
            hours = SampleUi.windDetails.hours.mapIndexed { index, hour -> if (index == 0) hour.copy(secondary = "34") else hour },
        )
        show { MetricSummaryCard(gusty) }

        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("poryw 34")
    }

    @Test
    fun `precipitation card shows the day total, the measured amount and the chances`() {
        show { MetricSummaryCard(SampleUi.precipitationDetails) }

        composeRule.onNodeWithText("Dzisiejsze opady").assertExists()
        composeRule.onNodeWithText("<0,1 cm").assertExists()
        composeRule.onNodeWithText("Ostatnie 24 godz.: 0,3 mm").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("10%")
    }

    @Test
    fun `visibility card shows current conditions and its hours go to a separate card`() {
        show {
            MetricSummaryCard(SampleUi.visibilityDetails)
            MetricHoursCard(SampleUi.visibilityDetails)
        }

        composeRule.onNode(hasTestTag(UiTestTags.METRIC_SUMMARY) and hasAnyDescendant(hasText("Obecne warunki"))).assertExists()
        composeRule.onNodeWithText("8 km").assertExists()
        composeRule.onNode(hasTestTag(UiTestTags.METRIC_HOURS) and hasAnyDescendant(hasText("Prognoza godzinowa"))).assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("Teraz")
    }

    @Test
    fun `another day has a dated caption`() {
        val friday = SampleUi.windDetails.copy(
            summary = SampleUi.windDetails.summary?.copy(caption = MetricCaption.DAY_LOWEST, date = "pt., 20 lis"),
        )
        show { MetricSummaryCard(friday) }

        composeRule.onNodeWithText("Najniższa wartość · pt., 20 lis").assertExists()
    }

    @Test
    fun `top bar and source chip are clickable`() {
        var back = 0
        var source = 0
        show {
            androidx.compose.foundation.layout.Column {
                ScreenTopBar(title = "Wiatr", subtitle = "Stan na: 21:20", onBack = { back++ })
                SourceChip(name = "Demo", onClick = { source++ })
            }
        }

        composeRule.onNodeWithText("Wiatr").assertExists()
        composeRule.onNodeWithText("Stan na: 21:20").assertExists()
        composeRule.onNodeWithTag(UiTestTags.BACK).performClick()
        composeRule.onNodeWithTag(UiTestTags.SOURCE).performClick()

        assertEquals(1 to 1, back to source)
    }

    @Test
    fun `message pane offers a retry`() {
        var retries = 0
        show { MessagePane(errorMessage(ErrorKind.NO_CONNECTION), onRetry = { retries++ }) }

        composeRule.onNodeWithText("Brak połączenia z siecią.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.RETRY).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun `message pane disables retry while retrying`() {
        var retries = 0
        show { MessagePane(errorMessage(ErrorKind.NO_CONNECTION), onRetry = { retries++ }, isRetrying = true) }

        composeRule.onNodeWithTag(UiTestTags.RETRY).assertIsNotEnabled().performClick()

        assertEquals(0, retries)
    }

    @Test
    fun `every error kind has a message and loading has a description`() {
        show {
            androidx.compose.foundation.layout.Column {
                ErrorKind.entries.forEach { androidx.compose.material3.Text(staleDataMessage(it)) }
                LoadingPane()
            }
        }

        composeRule.onNodeWithText("Brak połączenia z siecią. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithText("Coś poszło nie tak. Pokazuję wcześniej pobrane dane.").assertExists()
        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
    }

    @Test
    fun `air quality scale bar handles very narrow width without crashing`() {
        show { AirQualityScaleBar(position = 0.5f, modifier = Modifier.width(8.dp)) }
        composeRule.waitForIdle()
    }

    @Test
    fun `loading pane delays showing the progress indicator so cache hits do not flash`() {
        composeRule.mainClock.autoAdvance = false
        show { LoadingPane() }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag(UiTestTags.LOADING).assertExists()
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(200)
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
    }

    @Test
    fun `hourly card hides ground temperature switcher when unavailable`() {
        show { HourlyCard(SampleUi.nightHours) }

        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_SWITCH).assertDoesNotExist()
    }

    @Test
    fun `hourly card switches between air and ground min avg max when available`() {
        val hoursWithGround = listOf(
            HourUi(
                id = "h1",
                time = "10:00",
                temperature = "2°",
                glyph = WeatherGlyph.CLOUDY,
                condition = "Pochmurno",
                precipChance = null,
                groundTemperature = "-1°",
                groundTemperatureMin = "-3°",
                groundTemperatureMax = "1°",
            ),
            HourUi(
                id = "h2",
                time = "11:00",
                temperature = "3°",
                glyph = WeatherGlyph.CLOUDY,
                condition = "Pochmurno",
                precipChance = null,
            ),
        )
        show { HourlyCard(hoursWithGround) }

        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_SWITCH).assertExists()
        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_AIR).assertIsSelected()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR).onFirst().assertTextContains("2°")

        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_GROUND_MIN).performClick()
        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_GROUND_MIN).assertIsSelected()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR)[0].assertTextContains("-3°")
        composeRule.onAllNodesWithTag(UiTestTags.HOUR)[1].assertTextContains("—")

        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_GROUND_AVG).performClick()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR)[0].assertTextContains("-1°")

        composeRule.onNodeWithTag(UiTestTags.HOURLY_TEMP_GROUND_MAX).performClick()
        composeRule.onAllNodesWithTag(UiTestTags.HOUR)[0].assertTextContains("1°")
    }

    @Test
    fun `pressure tile displays surface pressure alongside reduced pressure when provided`() {
        show {
            PressureTile(
                PressureTileUi(
                    value = Measure("1025", "hPa"),
                    fraction = 0.75f,
                    surfaceValue = Measure("1015", "hPa"),
                ),
            )
        }

        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE).assertTextContains("1025")
        composeRule.onNodeWithTag(UiTestTags.TILE_PRESSURE_SURFACE, useUnmergedTree = true).assertTextContains("Grunt: 1015 hPa")
    }

    @Test
    fun `pressure metric details show surface pressure in summary and hourly columns`() {
        val pressureDetails = MetricDetailsUi(
            kind = MetricKind.PRESSURE,
            summary = MetricSummaryUi(
                caption = MetricCaption.CURRENT,
                date = null,
                value = Measure("1025", "hPa"),
                fraction = 0.75f,
                extras = listOf(MetricExtraUi(MetricExtraKind.SURFACE_PRESSURE_NOW, "1015 hPa")),
            ),
            hours = listOf(
                MetricHourUi(id = "now", time = "Teraz", value = "1025", level = 0.5f, secondary = "1015"),
            ),
        )
        show {
            androidx.compose.foundation.layout.Column {
                MetricSummaryCard(pressureDetails)
                MetricHoursCard(pressureDetails)
            }
        }

        composeRule.onNodeWithText("Na poziomie gruntu: 1015 hPa").assertExists()
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("1025")
        composeRule.onAllNodesWithTag(UiTestTags.METRIC_HOUR).onFirst().assertTextContains("1015")
    }
}
