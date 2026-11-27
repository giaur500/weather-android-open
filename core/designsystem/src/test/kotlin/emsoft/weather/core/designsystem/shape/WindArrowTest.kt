package emsoft.weather.core.designsystem.shape

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertTrue

/** Geometria grotu kafelka wiatru — czysta matematyka, bez Androida. */
class WindArrowTest {
    private val center = Offset(100f, 100f)
    private val radius = 100f

    /** Kolejno: grot, prawy tylny róg, wcięcie, lewy tylny róg. */
    private fun outline(rotation: Float) = windArrowOutline(center, radius, rotation)

    private fun assertNear(expected: Offset, actual: Offset) =
        assertTrue((expected - actual).getDistance() < 0.01f, "oczekiwano $expected, jest $actual")

    @Test
    fun `without rotation the tip points up and the notch is behind the centre`() {
        // tak wygląda wiatr południowy: wieje z południa na północ
        val (tip, right, notch, left) = outline(0f)

        assertNear(Offset(100f, 0f), tip)
        assertTrue(tip.y < minOf(right.y, notch.y, left.y), "grot jest najwyżej")
        assertTrue(left.x < center.x && right.x > center.x, "tylne rogi po obu stronach osi")
        assertTrue(notch.y > center.y, "wcięcie leży za środkiem")
        assertTrue(notch.y < right.y && notch.y < left.y, "wcięcie wchodzi między tylne rogi")
    }

    @Test
    fun `rotation turns the tip clockwise from north`() {
        assertNear(Offset(200f, 100f), outline(90f).first())
        assertNear(Offset(100f, 200f), outline(180f).first())
        assertNear(Offset(0f, 100f), outline(270f).first())
        assertNear(Offset(170.7107f, 29.2893f), outline(45f).first())
    }

    @Test
    fun `the arrow fits in the circle of the tile`() {
        (0 until 360 step 15).forEach { rotation ->
            outline(rotation.toFloat()).forEach { point ->
                assertTrue((point - center).getDistance() <= radius + 0.01f, "punkt $point dla $rotation° poza kołem")
            }
        }
    }
}
