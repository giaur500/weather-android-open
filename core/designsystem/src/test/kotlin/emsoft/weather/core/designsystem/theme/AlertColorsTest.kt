package emsoft.weather.core.designsystem.theme

import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Barwy stopni ostrzeżeń: czytelny tekst na tle i różne kolory poziomów. */
class AlertColorsTest {

    @Test
    fun `text on every alert colour meets wcag aa`() {
        listOf(false, true).forEach { dark ->
            AlertLevel.entries.forEach { level ->
                val colors = level.colors(dark)
                val (light, deep) = listOf(colors.container.luminance(), colors.content.luminance()).sortedDescending()
                val contrast = (light + 0.05) / (deep + 0.05)
                assertTrue(contrast >= 4.5, "$level ${if (dark) "ciemny" else "jasny"}: %.2f : 1".format(contrast))
            }
        }
    }

    @Test
    fun `levels look different`() {
        listOf(false, true).forEach { dark ->
            val containers = AlertLevel.entries.map { it.colors(dark).container }
            assertTrue(containers.toSet().size == containers.size)
        }
        assertNotEquals(AlertLevel.RED.colors(dark = false), AlertLevel.RED.colors(dark = true))
    }
}
