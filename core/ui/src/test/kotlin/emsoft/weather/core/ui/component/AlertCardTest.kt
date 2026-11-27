package emsoft.weather.core.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.AlertLevel
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.designsystem.theme.colors
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.SynopticCommentaryUi
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Karta ostrzeżeń: jedno bez pagera, kilka z pagerem „1/3”; domyślnie tytuł i daty, reszta po „Więcej”. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "pl-w412dp-h900dp")
class AlertCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val wind = AlertUi(
        id = "wiatr",
        level = AlertLevel.ORANGE,
        title = "Ostrzeżenie przed silnym wiatrem",
        from = "czw., 19 lis, 02:00",
        to = "czw., 19 lis, 23:59",
        description = "Strong winds expected along the coasts and on the islands, with gusts up to 90 km/h. " +
            "Rough seas and storm surges are possible on exposed shores. Ferry connections may be delayed or " +
            "cancelled. Strong winds expected along the coasts and on the islands, with gusts up to 90 km/h.",
        instruction = "BE PREPARED. Take precautions.",
        issuer = "Servizio Meteorologico - Italy",
        source = "EUMETNET - MeteoAlarm",
        sourceUrl = "https://meteoalarm.org",
    )
    private val storm = wind.copy(id = "burza", level = AlertLevel.YELLOW, title = "Ostrzeżenie przed burzą", to = null)
    private val rain = wind.copy(id = "deszcz", level = AlertLevel.RED, title = "Ostrzeżenie przed ulewą")

    private fun show(alerts: List<AlertUi>) {
        composeRule.setContent { WeatherTheme(darkTheme = false) { AlertCard(alerts) } }
    }

    @Test
    fun `single alert has no pager`() {
        show(listOf(wind))

        composeRule.onNodeWithText("Ostrzeżenie przed silnym wiatrem").assertExists()
        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.ALERT_NEXT).assertDoesNotExist()
    }

    @Test
    fun `validity says clearly from when until when`() {
        show(listOf(wind))

        composeRule.onNodeWithTag(UiTestTags.ALERT_VALIDITY)
            .assert(hasText("Od: czw., 19 lis, 02:00", substring = true))
            .assert(hasText("Do: czw., 19 lis, 23:59", substring = true))
    }

    @Test
    fun `alert without an end lasts until further notice`() {
        show(listOf(storm))

        composeRule.onNodeWithTag(UiTestTags.ALERT_VALIDITY).assert(hasText("Do: do odwołania", substring = true))
    }

    @Test
    fun `several alerts share one card with a pager on top`() {
        show(listOf(wind, storm, rain))

        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertTextEquals("1/3")
        composeRule.onNodeWithTag(UiTestTags.ALERT_PREVIOUS).assertIsNotEnabled()

        composeRule.onNodeWithTag(UiTestTags.ALERT_NEXT).assertIsEnabled().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(UiTestTags.ALERT_COUNTER).assertTextEquals("2/3")
        composeRule.onNodeWithText("Ostrzeżenie przed burzą").assertExists()
        composeRule.onNodeWithTag(UiTestTags.ALERT_PREVIOUS).assertIsEnabled()
    }

    @Test
    fun `card takes the colour of the alert on the current page`() {
        show(listOf(wind, rain))
        val orange = AlertLevel.ORANGE.colors(dark = false).container
        val red = AlertLevel.RED.colors(dark = false).container
        assertTrue(cardColour().isCloseTo(orange), "najpierw pomarańczowe")

        composeRule.onNodeWithTag(UiTestTags.ALERT_NEXT).performClick()
        composeRule.waitForIdle()

        assertTrue(cardColour().isCloseTo(red), "po przejściu czerwone")
    }

    @Test
    fun `card shows only the title and the dates until more is chosen`() {
        show(listOf(wind))

        composeRule.onNodeWithText("Ostrzeżenie przed silnym wiatrem").assertExists()
        composeRule.onNodeWithTag(UiTestTags.ALERT_VALIDITY).assertExists()
        composeRule.onNodeWithText("Strong winds expected", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Zalecenia").assertDoesNotExist()
        composeRule.onNodeWithText("Wystawca: Servizio Meteorologico - Italy").assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.ALERT_SOURCE, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.ALERT_MORE, useUnmergedTree = true).assertTextEquals("Więcej")
    }

    @Test
    fun `more shows the text, what to do, the issuer and the source`() {
        show(listOf(wind))

        composeRule.onNodeWithTag(UiTestTags.ALERT_PAGE).performClick()

        composeRule.onNodeWithText("Strong winds expected", substring = true).assertExists()
        composeRule.onNodeWithText("Zalecenia").assertExists()
        composeRule.onNodeWithText("BE PREPARED. Take precautions.").assertExists()
        composeRule.onNodeWithText("Wystawca: Servizio Meteorologico - Italy").assertExists()
        composeRule.onNodeWithTag(UiTestTags.ALERT_SOURCE, useUnmergedTree = true).assertTextEquals("EUMETNET - MeteoAlarm")
        composeRule.onNodeWithTag(UiTestTags.ALERT_MORE, useUnmergedTree = true).assertTextEquals("Mniej")

        composeRule.onNodeWithTag(UiTestTags.ALERT_PAGE).performClick()

        composeRule.onNodeWithText("Zalecenia").assertDoesNotExist()
    }

    @Test
    fun `alert with nothing more to say has no more`() {
        show(listOf(AlertUi(id = "a", level = AlertLevel.YELLOW, title = "Ostrzeżenie", from = "czw., 19 lis, 02:00", to = null)))

        composeRule.onNodeWithTag(UiTestTags.ALERT_MORE, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `synoptic commentary card uses neutral background and expands on more`() {
        var neutralCardColor = Color.Unspecified
        val commentary = SynopticCommentaryUi(
            id = "synoptic-6304",
            title = "Komentarz synoptyka: 2026-11-27",
            body = "Sytuacja baryczna prawie nie zmieniła się w ciągu ostatniej doby.\n\nNa północy okresami opady śniegu.",
            author = "Zespół Synoptyków",
            publishedAt = "pt., 27 lis, 07:03",
            source = "Demo (offline)",
            sourceUrl = "https://weather.example/2026-11-27",
        )
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                neutralCardColor = WeatherThemeTokens.colors.card
                SynopticCommentaryCard(commentary)
            }
        }

        val pixel = composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_CARD).captureToImage().toPixelMap()
        assertTrue(pixel[pixel.width / 2, 3].isCloseTo(neutralCardColor), "komentarz ma neutralne tło karty")

        composeRule.onNodeWithText("Komentarz synoptyka: 2026-11-27").assertExists()
        composeRule.onNodeWithText("Opublikowano: pt., 27 lis, 07:03", substring = true).assertExists()
        composeRule.onNodeWithText("Autor: Zespół Synoptyków").assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_SOURCE, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_MORE, useUnmergedTree = true).assertTextEquals("Więcej")

        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_CARD).performClick()

        composeRule.onNodeWithText("Na północy okresami opady śniegu.", substring = true).assertExists()
        composeRule.onNodeWithText("Autor: Zespół Synoptyków").assertExists()
        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_SOURCE, useUnmergedTree = true).assertTextEquals("Demo (offline)")
        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_MORE, useUnmergedTree = true).assertTextEquals("Mniej")

        composeRule.onNodeWithTag(UiTestTags.SYNOPTIC_CARD).performClick()
        composeRule.onNodeWithText("Autor: Zespół Synoptyków").assertDoesNotExist()
    }

    /** Kolor tła karty w środku górnej krawędzi (pod licznikiem, poza zaokrąglonymi rogami). */
    private fun cardColour(): Color {
        val map = composeRule.onNodeWithTag(UiTestTags.ALERT_CARD).captureToImage().toPixelMap()
        return map[map.width / 2, 3]
    }

    private fun Color.isCloseTo(other: Color): Boolean =
        abs(red - other.red) < 0.02f && abs(green - other.green) < 0.02f && abs(blue - other.blue) < 0.02f
}
