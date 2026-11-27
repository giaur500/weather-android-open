package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Model spadającego deszczu i śniegu — czysta matematyka, bez Androida. */
class PrecipitationFieldTest {
    private val width = 450f
    private val height = 990f

    private fun rain(count: Int = 110) = PrecipitationField(PrecipitationKind.RAIN, count, width, height)
    private fun snow(count: Int = 130) = PrecipitationField(PrecipitationKind.SNOW, count, width, height)

    @Test
    fun `rain drops fall fast along the slant of the streak`() {
        val before = rain().at(1.0)
        val after = rain().at(1.01)

        val moved = before.zip(after).filter { (a, b) -> b.y > a.y } // bez kropli, które właśnie wróciły na górę
        assertTrue(moved.size > before.size * 0.9, "prawie wszystkie krople spadły")
        moved.forEach { (a, b) ->
            val dy = b.y - a.y
            assertTrue(dy in 7.4f..13.1f, "w 10 ms kropla spada o 7,5–13 dp, a spadła o $dy")
            if (b.x < a.x) assertEquals(-PrecipitationField.RAIN_SLANT.toFloat(), (b.x - a.x) / dy, 0.01f)
        }
    }

    @Test
    fun `snowflakes fall slowly and sway sideways`() {
        val flakes = snow()
        val before = flakes.at(1.0)
        val after = flakes.at(1.1)

        before.zip(after).filter { (a, b) -> b.y > a.y }.forEach { (a, b) ->
            val dy = b.y - a.y
            assertTrue(dy in 3.4f..9.1f, "w 100 ms płatek opada o 3,5–9 dp, a opadł o $dy")
        }
        // Kołysanie: płatek przesuwa się na boki raz w lewo, raz w prawo.
        val path = (0..60).map { flakes.at(it * 0.1)[0].x }
        val steps = path.zipWithNext { a, b -> b - a }.filter { kotlin.math.abs(it) < 50f }
        assertTrue(steps.any { it > 0f } && steps.any { it < 0f }, "płatek kołysze się: $steps")
    }

    @Test
    fun `particles that fall out at the bottom come back at the top and stay in the field`() {
        val rain = rain()
        val snow = snow()
        listOf(0.0, 0.37, 2.5, 13.0, 600.0, 7_200.0).forEach { t ->
            rain.at(t).forEach {
                assertTrue(it.y >= -it.size && it.y < height, "kropla w pionie w polu: $it")
                assertTrue(it.x >= 0f && it.x < width + 120f, "kropla w poziomie w polu: $it")
            }
            snow.at(t).forEach {
                assertTrue(it.y >= -it.size && it.y < height + it.size, "płatek w pionie w polu: $it")
                assertTrue(it.x >= 0f && it.x < width, "płatek w poziomie w polu: $it")
            }
        }
        // po czasie dłuższym niż przelot przez ekran krople są znów rozsiane po całej wysokości
        val ys = rain.at(60.0).map { it.y }
        assertTrue(ys.any { it < height / 4 } && ys.any { it > height * 3 / 4 })
    }

    @Test
    fun `rain is much faster than snow`() {
        fun meanFall(field: PrecipitationField): Double {
            val a = field.at(5.0)
            val b = field.at(5.05)
            return a.zip(b).filter { (p, q) -> q.y > p.y }.map { (p, q) -> (q.y - p.y).toDouble() }.average()
        }
        assertTrue(meanFall(rain()) > 8 * meanFall(snow()))
    }

    @Test
    fun `the same seed gives the same picture`() {
        assertEquals(rain().at(3.3), rain().at(3.3))
        assertEquals(snow().at(3.3), snow().at(3.3))
    }

    @Test
    fun `looks like the former still images`() {
        rain().at(0.0).forEach {
            assertTrue(it.size in 15f..33f, "długość smugi: ${it.size}")
            assertTrue(it.alpha in 0.12f..0.31f, "krycie smugi: ${it.alpha}")
        }
        snow().at(0.0).forEach {
            assertTrue(it.size in 1f..2.7f, "promień płatka: ${it.size}")
            assertTrue(it.alpha in 0.43f..0.9f, "krycie płatka: ${it.alpha}")
        }
    }

    @Test
    fun `number of particles follows the scene and the screen size`() {
        assertEquals(110, SkyScene.RAIN.particles)
        assertEquals(70, SkyScene.STORM.particles)
        assertEquals(130, SkyScene.SNOW.particles)
        listOf(SkyScene.CLEAR, SkyScene.PARTLY_CLOUDY, SkyScene.CLOUDY, SkyScene.FOG).forEach {
            assertEquals(PrecipitationKind.NONE, it.precipitation, it.name)
        }
        assertEquals(PrecipitationKind.RAIN, SkyScene.STORM.precipitation)

        assertEquals(110, PrecipitationField.countFor(110, 450f, 990f))
        assertEquals(220, PrecipitationField.countFor(110, 900f, 990f))
        assertEquals(330, PrecipitationField.countFor(110, 3000f, 3000f), "na dużym ekranie najwyżej trzy razy więcej")
        assertEquals(110, rain().count)
        assertEquals(0, PrecipitationField(PrecipitationKind.NONE, 50, width, height).count)
    }
}
