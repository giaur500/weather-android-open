package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Animacje nieba nie psują czytelności napisów nagłówka szczegółów (miejscowość, opis,
 * temperatura, odczuwalna, maks. i min.). Tło pod napisami liczone jest jako średnia z okien
 * 8 × 8 dp — tyle mniej więcej zajmuje litera małego napisu — więc pojedyncza gwiazda czy kropla
 * nie przesądza; kontrast jak w WCAG.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h900dp-mdpi")
class SkyReadabilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Przypadek nieba i kolor napisów nad nim — jak w `ForecastScreen`. */
    private data class Case(val scene: SkyScene, val night: Boolean, val dimmed: Boolean) {
        val text: Color = when {
            night || dimmed -> NIGHT_TEXT
            scene == SkyScene.STORM -> Color.White
            else -> DAY_TEXT
        }

        override fun toString() = "$scene ${if (night) "noc" else if (dimmed) "dzień w ciemnym motywie" else "dzień"}"
    }

    private fun variants(scene: SkyScene) = listOf(
        Case(scene, night = false, dimmed = false),
        Case(scene, night = true, dimmed = false),
        Case(scene, night = false, dimmed = true),
    )

    @Test
    fun `header labels stay readable over drifting clouds, fog, twinkling stars and the sun`() {
        val cases = listOf(SkyScene.CLEAR, SkyScene.PARTLY_CLOUDY, SkyScene.CLOUDY, SkyScene.FOG).flatMap(::variants)
        val failures = measure(cases, MOMENTS).flatMap { (case, contrasts) ->
            contrasts.mapIndexedNotNull { index, contrast ->
                "$case po ${MOMENTS[index] / 1000.0} s: %.2f : 1".format(contrast).takeIf { contrast < AA }
            }
        }
        assertTrue(failures.isEmpty(), "za słaby kontrast napisów (WCAG AA 4,5 : 1):\n" + failures.joinToString("\n"))
    }

    @Test
    fun `lightning flash barely lowers the contrast of the header labels`() {
        val before = (LightningStorm.FIRST_STRIKE * 1000).toLong() - 100
        val peak = (LightningStorm.FIRST_STRIKE * 1000).toLong() + 40
        val failures = measure(variants(SkyScene.STORM), listOf(before, peak)).mapNotNull { (case, contrasts) ->
            val (calm, flash) = contrasts
            "$case: %.2f → %.2f : 1".format(calm, flash).takeIf { flash < calm * FLASH_KEEPS }
        }
        assertTrue(failures.isEmpty(), "błysk za mocno obniża kontrast napisów:\n" + failures.joinToString("\n"))
    }

    /** Najsłabszy kontrast napisów każdego przypadku w podanych chwilach animacji (ms od pojawienia się tła). */
    private fun measure(cases: List<Case>, moments: List<Long>): List<Pair<Case, List<Double>>> {
        composeRule.mainClock.autoAdvance = false
        val case = mutableStateOf(cases.first())
        composeRule.setContent {
            Box(Modifier.size(WIDTH.dp, HEIGHT.dp).testTag(SKY)) {
                // Każdy przypadek od nowa — z własnym zegarem animacji, od chwili 0.
                key(case.value) {
                    val current = case.value
                    SkyBackground(
                        current.scene,
                        current.night,
                        Modifier.size(WIDTH.dp, HEIGHT.dp),
                        dimmed = current.dimmed,
                        clearTop = TITLE_BAR_BOTTOM.dp,
                    )
                }
            }
        }
        return cases.map { next ->
            case.value = next
            composeRule.mainClock.advanceTimeByFrame()
            var elapsed = 0L
            next to moments.map { moment ->
                composeRule.mainClock.advanceTimeBy(moment - elapsed)
                elapsed = moment
                worstContrast(next.text)
            }
        }
    }

    /** Najsłabszy kontrast napisu w kolorze [text] z tłem w pasie napisów nagłówka. */
    private fun worstContrast(text: Color): Double {
        val map = composeRule.onNodeWithTag(SKY).captureToImage().toPixelMap()
        val rows = LABELS_BOTTOM - LABELS_TOP
        val luminance = DoubleArray(map.width * rows) { i -> map[i % map.width, LABELS_TOP + i / map.width].luminance().toDouble() }
        val textLuminance = text.luminance().toDouble()
        var worst = Double.MAX_VALUE
        for (y in 0..rows - WINDOW step WINDOW / 2) {
            for (x in SIDE..map.width - SIDE - WINDOW step WINDOW / 2) {
                var sum = 0.0
                for (dy in 0 until WINDOW) for (dx in 0 until WINDOW) sum += luminance[(y + dy) * map.width + x + dx]
                val background = sum / (WINDOW * WINDOW)
                worst = minOf(worst, (maxOf(background, textLuminance) + 0.05) / (minOf(background, textLuminance) + 0.05))
            }
        }
        return worst
    }

    private companion object {
        const val SKY = "sky"
        const val WIDTH = 411
        const val HEIGHT = 900

        /** Pas napisów nagłówka (dp od góry ekranu, przy 1 px na dp) i margines boczny treści. */
        const val LABELS_TOP = 35
        const val LABELS_BOTTOM = 260
        const val SIDE = 16
        const val WINDOW = 8

        const val AA = 4.5

        /** Dolna krawędź paska tytułu (dp): pasek stanu 24 dp i pasek tytułu 64 dp, jak na emulatorze. */
        const val TITLE_BAR_BOTTOM = 88

        /** W chwili błysku kontrast napisów zostaje co najmniej na takim poziomie względem spokojnego nieba. */
        const val FLASH_KEEPS = 0.85

        /** Chwile animacji (ms od pojawienia się tła), także w trakcie błyskawicy. */
        val MOMENTS = listOf(0L, 1_560L, 9_700L, 23_300L, 47_100L)

        val DAY_TEXT = Color(0xFF1C1E44)
        val NIGHT_TEXT = Color(0xFFFEFDFF)
    }
}
