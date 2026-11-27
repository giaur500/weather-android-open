package emsoft.weather.core.designsystem.sky

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Model plam mgły — czysta matematyka, bez Androida. */
class FogDriftTest {
    private val width = 450f
    private val height = 990f
    private val fog = FogDrift(FogDrift.PHONE_COUNT, width, height)

    @Test
    fun `patches drift slowly to the right and come back from the left without jumps`() {
        fog.patches.forEach { patch ->
            assertTrue(patch.speed in FogDrift.SPEED)
            var previous = fog.xAt(patch, 0.0)
            var wrapped = false
            for (step in 1..3_000) {
                val x = fog.xAt(patch, step * 0.1)
                if (x < previous) {
                    assertTrue(previous > width + patch.reachX - 2f && x < -patch.reachX + 2f)
                    wrapped = true
                } else {
                    assertTrue(abs(x - previous) < 2f)
                }
                previous = x
            }
            assertTrue(wrapped)
        }
        assertEquals(fog.at(0.0).map { it.y }, fog.at(40.0).map { it.y }, "tylko w poziomie")
    }

    @Test
    fun `patches have no edges and are flat and wide`() {
        fog.patches.forEach { patch ->
            assertEquals(FogDrift.SOFTNESS.toFloat() * patch.size, patch.blur, 1e-3f)
            assertTrue(patch.blur > 25f, "rozmycie ${patch.blur} dp")
            assertTrue(patch.puffs.halfWidth() > 2.5f * patch.puffs.halfHeight(), "płaskie pasmo")
        }
    }

    @Test
    fun `fog is slower than the clouds`() {
        assertTrue(FogDrift.SPEED.endInclusive < CloudDeck.SPEED_FAR + 3 * CloudDeck.SPEED_STEP)
    }

    @Test
    fun `fog thickens and thins and mixes light and dark patches`() {
        fog.patches.forEach { patch ->
            val opacities = (0..200).map { fog.opacityAt(patch, it * patch.breathPeriod / 200) }
            assertEquals(patch.opacity, opacities.max(), 0.01f)
            assertEquals(patch.opacity * (1 - FogDrift.BREATH).toFloat(), opacities.min(), 0.01f)
        }
        assertEquals(setOf(FogDrift.LIGHT, FogDrift.DARK), fog.patches.map { it.tone }.toSet())
    }

    @Test
    fun `the same seed gives the same picture`() {
        assertEquals(fog.at(12.5), FogDrift(FogDrift.PHONE_COUNT, width, height).at(12.5))
    }

    @Test
    fun `patches lie below the title bar`() {
        val clearTop = 88f
        val below = FogDrift(FogDrift.PHONE_COUNT, width, height, clearTop)
        assertTrue(below.patches.all { it.y in clearTop..height }, "środki plam pod paskiem")
    }
}
