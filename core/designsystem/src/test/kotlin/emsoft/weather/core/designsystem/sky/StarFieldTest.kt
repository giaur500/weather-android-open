package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Model migoczących gwiazd — czysta matematyka, bez Androida. */
class StarFieldTest {
    private val width = 450f
    private val height = 990f
    private val field = StarField(count = 140, width = width, height = height)

    private fun samples(star: StarField.Star) = (0 until 400).map { it * star.period / 400 }

    @Test
    fun `stars fill the upper part of the sky like on the former images`() {
        assertEquals(140, field.stars.size)
        field.at(0.0).forEach { star ->
            assertTrue(star.x in 0f..width, "x = ${star.x}")
            assertTrue(star.y in 0f..height * StarField.SKY_SHARE, "y = ${star.y}")
        }
    }

    @Test
    fun `every star twinkles visibly between a quarter of its brightness and full`() {
        field.stars.forEach { star ->
            val alphas = samples(star).map { star.alphaAt(it) }
            assertEquals(star.brightness * StarField.DIM_SHARE, alphas.min(), 0.01f)
            assertTrue(alphas.max() >= star.brightness - 0.01f)
            assertTrue(alphas.max() - alphas.min() >= star.brightness * 0.7f, "różnica widoczna")
            // po pełnym okresie wraca do tego samego stanu
            assertEquals(star.alphaAt(1.3), star.alphaAt(1.3 + star.period), 1e-4f)
        }
    }

    @Test
    fun `flaring stars flare up to full white and grow then fade`() {
        val flaring = field.stars.filter { it.flares }
        assertTrue(flaring.size in 10..35, "rozbłyskujących: ${flaring.size}")
        flaring.forEach { star ->
            val times = samples(star)
            assertEquals(1f, times.maxOf { star.alphaAt(it) }, 0.01f)
            assertEquals(StarField.FLARE_GROWTH * star.radius, times.maxOf { star.radiusAt(it) }, 0.01f)
            // rozbłysk jest krótki: przez większość okresu go nie ma
            assertTrue(times.count { star.flareAt(it) == 0f } > times.size / 2)
        }
        field.stars.filterNot { it.flares }.forEach { star ->
            assertTrue(samples(star).all { star.flareAt(it) == 0f && star.radiusAt(it) == star.radius })
        }
    }

    @Test
    fun `stars do not twinkle in step`() {
        assertTrue(field.stars.all { it.period in StarField.PERIOD })
        val bright = field.stars.count { it.waveAt(2.0) > 0.9f }
        assertTrue(bright < field.stars.size / 3, "naraz najjaśniejszych: $bright")
    }

    @Test
    fun `the same seed gives the same picture`() {
        assertEquals(field.at(3.7), StarField(count = 140, width = width, height = height).at(3.7))
    }

    @Test
    fun `number of stars follows the screen size`() {
        assertEquals(140, SkyField.countFor(140, width, height))
        assertEquals(280, SkyField.countFor(140, width * 2, height))
        assertEquals(0, StarField(count = 0, width = width, height = height).stars.size)
    }
}
