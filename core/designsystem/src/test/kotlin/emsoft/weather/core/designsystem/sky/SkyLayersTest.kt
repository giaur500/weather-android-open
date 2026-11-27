package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Gwiazdy, chmury, mgła, słońce i błyskawice naprawdę się ruszają, a zegar stoi tam, gdzie powinien. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyLayersTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(layer: @Composable (time: () -> Double) -> Unit) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val clock = rememberSkyTime()
            Box(Modifier.size(300.dp, 500.dp).background(Color.Black).testTag(SKY)) {
                layer { clock.doubleValue }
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

    private fun assertMoves(millis: Long, what: String) {
        val before = pixels()
        composeRule.mainClock.advanceTimeBy(millis)
        val after = pixels()
        assertTrue(before.any { it != 0 }, "$what: coś jest narysowane")
        assertFalse(before.contentEquals(after), "$what: po $millis ms obraz jest inny")
    }

    @Test
    fun `stars twinkle`() {
        show { time -> TwinklingStars(phoneCount = 24, time = time, Modifier.size(300.dp, 500.dp)) }
        assertMoves(1_500, "gwiazdy")
    }

    @Test
    fun `cloud banks drift`() {
        show { time -> DriftingClouds(CloudCover.OVERCAST, night = false, time = time, Modifier.size(300.dp, 500.dp)) }
        assertMoves(1_000, "chmury")
    }

    @Test
    fun `fog drifts at night`() {
        show { time -> DriftingFog(night = true, time = time, Modifier.size(300.dp, 500.dp)) }
        assertMoves(1_000, "mgła")
    }

    @Test
    fun `layer is gone above the title bar and thinned evenly under the header labels`() {
        composeRule.setContent {
            Box(Modifier.size(300.dp, 600.dp).background(Color.Black).testTag(SKY)) {
                Spacer(
                    Modifier.size(300.dp, 600.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithCache {
                            val calm = HeaderCalm(size.width, this, clearTop = BAR.dp)
                            onDrawBehind {
                                drawRect(Color.White)
                                with(calm) { apply() }
                            }
                        },
                )
            }
        }
        val map = composeRule.onNodeWithTag(SKY).captureToImage().toPixelMap()
        // px na dp z szerokości (wysokość pola może przyciąć ekran testowy)
        fun at(xDp: Int, yDp: Int) = map[xDp * map.width / 300, yDp * map.width / 300].red
        val calm = 1 - HeaderCalm.STRENGTH
        listOf(10, 150, 290).forEach { x ->
            // pasek tytułu: warstwy nie ma wcale
            listOf(5, 40, BAR - 2).forEach { y -> assertEquals(0f, at(x, y), 0.01f, "pasek ($x, $y)") }
            // pod napisami: równo przerzedzone od lewej do prawej krawędzi
            listOf(BAR + 40, BAR + 120, BAR + 180).forEach { y -> assertEquals(calm, at(x, y), 0.03f, "napisy ($x, $y)") }
        }
        // niżej pełna siła warstwy
        assertEquals(1f, at(150, BAR + 300), 0.02f)
    }

    @Test
    fun `clouds fog and lightning never reach the title bar`() {
        val layers: List<Pair<String, @Composable (() -> Double) -> Unit>> = listOf(
            "zachmurzenie" to { time -> DriftingClouds(CloudCover.OVERCAST, night = false, time = time, Modifier.size(300.dp, 500.dp), clearTop = BAR.dp) },
            "częściowe" to { time -> DriftingClouds(CloudCover.PARTLY, night = true, time = time, Modifier.size(300.dp, 500.dp), clearTop = BAR.dp) },
            "mgła" to { time -> DriftingFog(night = false, time = time, Modifier.size(300.dp, 500.dp), clearTop = BAR.dp) },
            "błyskawica" to { time -> Lightning(time = time, Modifier.size(300.dp, 500.dp), clearTop = BAR.dp) },
        )
        var current by mutableStateOf(layers.first())
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val clock = rememberSkyTime()
            Box(Modifier.size(300.dp, 500.dp).background(Color.Black).testTag(SKY)) {
                current.second { clock.doubleValue }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        // chwile w ruchu chmur i mgły, także w trakcie błysku (pierwszy po 1,5 s)
        val moments = listOf(0L, 1_540L, 1_620L, 12_000L, 40_000L)
        layers.forEach { layer ->
            current = layer
            var elapsed = 0L
            moments.forEach { moment ->
                composeRule.mainClock.advanceTimeBy(moment - elapsed)
                elapsed = moment
                val map = composeRule.onNodeWithTag(SKY).captureToImage().toPixelMap()
                val bar = BAR * map.width / 300
                val drawn = (0 until bar).sumOf { y -> (0 until map.width).count { x -> map[x, y].red > 0.004f } }
                assertEquals(0, drawn, "${layer.first} po ${moment / 1000.0} s: piksele nad krawędzią paska")
                if (layer.first != "błyskawica") {
                    assertTrue((bar until map.height).any { y -> map[map.width / 2, y].red > 0.004f }, "${layer.first} pod paskiem jest")
                }
            }
        }
    }

    @Test
    fun `sun rays pulse`() {
        show { time -> SunRays(time = time, Modifier.size(300.dp, 500.dp)) }
        assertMoves(1_500, "słońce")
    }

    @Test
    fun `lightning flashes after a moment and goes dark again`() {
        show { time -> Lightning(time = time, Modifier.size(300.dp, 500.dp)) }
        assertTrue(pixels().all { it == 0 }, "na początku ciemno")

        composeRule.mainClock.advanceTimeBy((LightningStorm.FIRST_STRIKE * 1000).toLong() + 40)
        assertTrue(pixels().any { it != 0 }, "błysk")

        composeRule.mainClock.advanceTimeBy((LightningStorm.DURATION * 1000).toLong())
        assertTrue(pixels().all { it == 0 }, "po błysku znów ciemno")
    }

    @Test
    fun `lightning saveLayer matches full-screen offscreen layer pixel for pixel`() {
        val moment = LightningStorm.FIRST_STRIKE + 0.04
        composeRule.setContent {
            Box(Modifier.size(300.dp, 500.dp)) {
                Box(Modifier.size(300.dp, 500.dp).background(Color.Black).testTag(SKY)) {
                    Lightning(time = { moment }, Modifier.size(300.dp, 500.dp), clearTop = BAR.dp)
                }
                Box(Modifier.size(300.dp, 500.dp).background(Color.Black).testTag("ref")) {
                    Spacer(
                        Modifier.size(300.dp, 500.dp)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithCache {
                                val storm = LightningStorm(size.width / density, size.height / density, BAR.toFloat())
                                val glowRadius = 150.dp.toPx()
                                val flashLight = Color(0xFFE6ECFF)
                                val glows = storm.spots.map { spot ->
                                    androidx.compose.ui.graphics.Brush.radialGradient(
                                        0f to flashLight.copy(alpha = 0.22f),
                                        0.4f to flashLight.copy(alpha = 0.22f * 0.45f),
                                        1f to flashLight.copy(alpha = 0f),
                                        center = androidx.compose.ui.geometry.Offset(spot.x * density, spot.y * density),
                                        radius = glowRadius,
                                    )
                                }
                                val halo = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 5.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                )
                                val core = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 1.4.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                )
                                val calm = HeaderCalm(size.width, this, BAR.dp, HeaderCalm.FLASH_STRENGTH)
                                onDrawBehind {
                                    val (strike, brightness) = storm.activeAt(moment) ?: return@onDrawBehind
                                    val spot = storm.spots[strike.spot]
                                    drawCircle(
                                        glows[strike.spot],
                                        radius = glowRadius,
                                        center = androidx.compose.ui.geometry.Offset(spot.x * density, spot.y * density),
                                        alpha = brightness,
                                    )
                                    val bolt = androidx.compose.ui.graphics.Path().apply {
                                        storm.bolt(strike).forEach { line ->
                                            moveTo(line.first().x * density, line.first().y * density)
                                            line.drop(1).forEach { lineTo(it.x * density, it.y * density) }
                                        }
                                    }
                                    drawPath(bolt, flashLight, alpha = brightness * 0.18f, style = halo)
                                    drawPath(bolt, flashLight, alpha = brightness * 0.6f, style = core)
                                    with(calm) { apply() }
                                }
                            },
                    )
                }
            }
        }
        val actual = composeRule.onNodeWithTag(SKY).captureToImage().toPixelMap()
        val expected = composeRule.onNodeWithTag("ref").captureToImage().toPixelMap()
        assertEquals(expected.width, actual.width)
        assertEquals(expected.height, actual.height)
        var nonBlack = 0
        for (y in 0 until expected.height) {
            for (x in 0 until expected.width) {
                val e = expected[x, y]
                val a = actual[x, y]
                if (e.red > 0.01f) nonBlack++
                assertEquals(e.red, a.red, 0.005f, "R at ($x,$y)")
                assertEquals(e.green, a.green, 0.005f, "G at ($x,$y)")
                assertEquals(e.blue, a.blue, 0.005f, "B at ($x,$y)")
            }
        }
        assertTrue(nonBlack > 100, "błysk rzeczywiście narysowany")
    }

    @Test
    fun `empty sky layers draw nothing without crashing`() {
        composeRule.setContent {
            val time = { LightningStorm.FIRST_STRIKE + 0.04 }
            Box(Modifier.size(0.dp).testTag(SKY)) {
                TwinklingStars(phoneCount = 40, time = time, Modifier.size(0.dp))
                DriftingClouds(CloudCover.OVERCAST, night = false, time = time, Modifier.size(0.dp))
                DriftingFog(night = false, time = time, Modifier.size(0.dp))
                SunRays(time = time, Modifier.size(0.dp))
                Lightning(time = time, Modifier.size(0.dp))
                Precipitation(PrecipitationKind.SNOW, phoneCount = 40, time = time, Modifier.size(0.dp))
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `no stars draw nothing`() {
        show { time -> TwinklingStars(phoneCount = 0, time = time, Modifier.size(300.dp, 500.dp)) }
        assertTrue(pixels().all { it == 0 })
    }

    @Test
    fun `with the automatic test clock the sky stands still instead of blocking the test`() {
        // Zegar testów z automatycznym przesuwaniem wstrzymuje animacje nieskończone — tak jak
        // testy ekranów, które czekają na bezczynność; obraz zostaje z chwili 0.
        composeRule.setContent {
            Box(Modifier.size(300.dp, 500.dp).testTag(SKY)) {
                SkyBackground(SkyScene.CLEAR, isNight = true, Modifier.size(300.dp, 500.dp))
            }
        }
        val before = pixels()
        composeRule.mainClock.advanceTimeBy(1_500)
        assertTrue(before.contentEquals(pixels()))
    }

    private companion object {
        const val SKY = "sky"

        /** Dolna krawędź paska tytułu (dp) — jak pasek stanu 24 dp i pasek tytułu 64 dp. */
        const val BAR = 88
    }
}
