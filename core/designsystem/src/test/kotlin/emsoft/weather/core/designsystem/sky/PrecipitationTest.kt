package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Warstwa opadu naprawdę się rusza: obraz zmienia się z upływem czasu. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrecipitationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(kind: PrecipitationKind) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(Modifier.size(200.dp, 400.dp).background(Color.Black).testTag(SKY)) {
                val clock = rememberSkyTime()
                Precipitation(kind, phoneCount = 130, time = { clock.doubleValue }, Modifier.size(200.dp, 400.dp))
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
    }

    private fun pixels(): IntArray {
        val map = composeRule.onNodeWithTag(SKY).captureToImage().toPixelMap()
        return IntArray(map.width * map.height) { i ->
            val color = map[i % map.width, i / map.width]
            ((color.red * 255).toInt() shl 16) or ((color.green * 255).toInt() shl 8) or (color.blue * 255).toInt()
        }
    }

    @Test
    fun `rain drops move as time passes`() {
        show(PrecipitationKind.RAIN)
        val before = pixels()
        composeRule.mainClock.advanceTimeBy(250)
        val after = pixels()

        assertTrue(before.any { it != 0 }, "smugi są narysowane")
        assertFalse(before.contentEquals(after), "po 250 ms smugi są gdzie indziej")
    }

    @Test
    fun `snowflakes move as time passes`() {
        show(PrecipitationKind.SNOW)
        val before = pixels()
        composeRule.mainClock.advanceTimeBy(1_000)
        val after = pixels()

        assertTrue(before.any { it != 0 }, "płatki są narysowane")
        assertFalse(before.contentEquals(after), "po sekundzie płatki są gdzie indziej")
    }

    @Test
    fun `clear sky draws nothing`() {
        show(PrecipitationKind.NONE)

        assertTrue(pixels().all { it == 0 })
    }

    private companion object {
        const val SKY = "sky"
    }
}
