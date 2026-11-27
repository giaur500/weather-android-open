package emsoft.weather.core.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.theme.WeatherTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Szkielet ekranu mówi tłu, gdzie kończy się pasek tytułu — niebo zostawia nad tą linią czyste tło. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "pl-w412dp-h900dp")
class ScreenScaffoldTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `background gets the bottom edge of the title bar`() {
        val reported = mutableListOf<Dp>()
        composeRule.setContent {
            WeatherTheme(darkTheme = false) {
                ScreenScaffold(
                    title = "Augustów",
                    subtitle = "Stan na: 21:20",
                    onBack = {},
                    background = { titleBarBottom -> reported += titleBarBottom },
                ) {
                    Box(Modifier.fillMaxSize().testTag(CONTENT))
                }
            }
        }
        composeRule.waitForIdle()

        // dopóki pasek nie jest zmierzony — nieznana; potem dolna krawędź paska, czyli tam, gdzie
        // szkielet zaczyna treść ekranu
        assertEquals(Dp.Unspecified, reported.first())
        val bottom = reported.last()
        val content = composeRule.onNodeWithTag(CONTENT).getBoundsInRoot()
        assertEquals(content.top.value, bottom.value, 0.5f)
        // cały pasek ze strzałką wstecz leży nad tą linią
        val back = composeRule.onNodeWithTag(UiTestTags.BACK).getBoundsInRoot()
        assertTrue(back.bottom <= bottom, "strzałka ${back.bottom}, krawędź $bottom")
    }

    private companion object {
        const val CONTENT = "content"
    }
}
