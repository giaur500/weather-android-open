package emsoft.weather.core.designsystem.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Skala interfejsu działa jak DPI: rośnie wszystko w dp, a miejsca w dp ubywa. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w450dp-h990dp-xhdpi")
class InterfaceScaleTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `everything measured in dp grows with the scale`() {
        var density = 0f
        composeRule.setContent {
            density = LocalDensity.current.density
            InterfaceScale(1.1f) {
                Box(Modifier.size(100.dp).testTag("box"))
            }
        }

        val width = composeRule.onNodeWithTag("box").fetchSemanticsNode().size.width
        assertEquals((100 * density * 1.1f).roundToInt(), width)
    }

    @Test
    fun `larger scale leaves fewer dp on the screen`() {
        var available = 0.dp
        composeRule.setContent {
            Box(Modifier.size(450.dp)) {
                InterfaceScale(1.5f) {
                    BoxWithConstraints { available = maxWidth }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(300f, available.value, 0.5f)
    }
}
