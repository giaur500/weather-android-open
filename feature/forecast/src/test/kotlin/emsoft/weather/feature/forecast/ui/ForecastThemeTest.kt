package emsoft.weather.feature.forecast.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.LocalAppDarkTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Motyw aplikacji a pora doby w miejscu: w ciemnym motywie szczegóły dnia też są ciemne. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "pl-w450dp-h990dp")
class ForecastThemeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** Jasność środka karty prognozy wielodniowej. */
    private fun daysCardLuminance(appDark: Boolean): Float {
        composeRule.setContent {
            CompositionLocalProvider(LocalAppDarkTheme provides appDark) {
                ForecastScreen(
                    uiState = ForecastSampleStates.day,
                    onBack = {}, onRefresh = {}, onDayClick = {}, onMetricClick = {}, onSunClick = {}, onAirQualityClick = {}, onMapClick = {}, onMessageShown = {}, onSave = {},
                )
            }
        }
        val pixels = composeRule.onNodeWithTag(ForecastTestTags.DAYS_CARD).captureToImage().toPixelMap()
        val corner: Color = pixels[pixels.width / 2, 8]
        return corner.luminance()
    }

    @Test
    fun `day place in the light theme has light cards`() {
        assertTrue(daysCardLuminance(appDark = false) > 0.8f)
    }

    @Test
    fun `day place in the dark theme has dark cards`() {
        assertTrue(daysCardLuminance(appDark = true) < 0.1f)
    }
}
