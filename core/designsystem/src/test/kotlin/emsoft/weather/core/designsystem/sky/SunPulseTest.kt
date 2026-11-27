package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Puls słońca — czysta matematyka, bez Androida. */
class SunPulseTest {

    private val samples = (0 until 600).map { it * SunPulse.PERIOD / 600 }

    @Test
    fun `rays breathe gently within the range`() {
        repeat(SunPulse.RAYS) { ray ->
            val brightness = samples.map { SunPulse.rayBrightness(ray, it) }
            assertEquals(SunPulse.MIN_BRIGHTNESS, brightness.min(), 0.01f)
            assertEquals(1f, brightness.max(), 0.01f)
            val length = samples.map { SunPulse.rayLength(ray, it) }
            assertEquals(1 - SunPulse.LENGTH_SWING, length.min(), 0.001f)
            assertEquals(1 + SunPulse.LENGTH_SWING, length.max(), 0.001f)
        }
        samples.forEach { assertTrue(SunPulse.glowBrightness(it) in 0.8f - 1e-4f..1f + 1e-4f) }
    }

    @Test
    fun `pulse repeats every period`() {
        repeat(SunPulse.RAYS) { ray ->
            assertEquals(SunPulse.rayBrightness(ray, 1.1), SunPulse.rayBrightness(ray, 1.1 + SunPulse.PERIOD), 1e-4f)
        }
    }

    @Test
    fun `neighbouring rays pulse in opposite phase`() {
        samples.forEach { time ->
            assertEquals(-SunPulse.wave(0, time), SunPulse.wave(1, time), 1e-4f)
            assertEquals(SunPulse.wave(0, time), SunPulse.wave(2, time), 1e-4f)
        }
    }

    @Test
    fun `rays turn very slowly`() {
        assertEquals(0f, SunPulse.rotation(0.0), 1e-4f)
        assertEquals(1.5f, SunPulse.rotation(1.0), 1e-3f) // 360° na 4 minuty
        assertEquals(SunPulse.rotation(10.0), SunPulse.rotation(10.0 + SunPulse.ROTATION_PERIOD), 1e-3f)
        assertTrue(SunPulse.rotation(SunPulse.ROTATION_PERIOD - 0.1) < 360f)
    }
}
