package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Harmonogram i kształt błyskawic — czysta matematyka, bez Androida. */
class LightningStormTest {
    private val width = 450f
    private val height = 990f
    private val storm = LightningStorm(width, height)

    @Test
    fun `nothing flashes at the start so the still picture is calm`() {
        assertNull(storm.activeAt(0.0))
        assertNull(storm.activeAt(LightningStorm.FIRST_STRIKE - 0.01))
        assertTrue(storm.activeAt(LightningStorm.FIRST_STRIKE + 0.05) != null)
    }

    @Test
    fun `strikes alternate between several places in the upper sky`() {
        assertTrue(storm.spots.size >= 4)
        storm.spots.forEach { assertTrue(it.y < height * 0.4f && it.x in 0f..width) }
        storm.strikes.zipWithNext().forEach { (a, b) ->
            assertNotEquals(a.spot, b.spot, "to samo miejsce dwa razy z rzędu")
            assertEquals(LightningStorm.INTERVAL, b.start - a.start, 1e-9)
        }
        // także na przełomie cyklu
        assertNotEquals(storm.strikes.last().spot, storm.strikes.first().spot)
        assertEquals(storm.spots.indices.toSet(), storm.strikes.map { it.spot }.toSet(), "błyska w każdym miejscu")
    }

    @Test
    fun `a strike is a quick flash with a weaker second flicker and then darkness`() {
        val samples = (0..70).map { LightningStorm.flash(it / 100.0) }
        assertEquals(1f, samples.max(), 0.02f)
        val peak = samples.indexOf(samples.max())
        assertTrue(peak <= 5, "rozbłysk w pierwszych 50 ms")
        // drugie mignięcie: po spadku jasność znów rośnie
        val dip = (peak until 18).minByOrNull { samples[it] }!!
        assertTrue((dip until 30).any { samples[it] > samples[dip] + 0.2f })
        assertEquals(0f, LightningStorm.flash(LightningStorm.DURATION))
        assertTrue(samples.last() < 0.05f)
    }

    @Test
    fun `after a flash goes out the sky stays dark for 800 ms before the next one`() {
        assertEquals(0.8, LightningStorm.PAUSE)
        // Próbki co 10 ms po numerach, żeby błędy zaokrągleń czasu nie gubiły początków.
        val active = BooleanArray(3_000) { storm.activeAt(it / 100.0) != null }
        val starts = active.indices.filter { it > 0 && active[it] && !active[it - 1] }
        val ends = active.indices.filter { it > 0 && !active[it] && active[it - 1] }
        assertTrue(starts.size >= 18, "uderzeń w 30 s: ${starts.size}")
        starts.drop(1).forEach { next ->
            val previousEnd = ends.last { it < next }
            // ± jedna próbka (10 ms) na zaokrąglenie czasu na granicy
            assertTrue(next - previousEnd in 79..81, "ciemność przed błyskiem w ${next / 100.0} s: ${(next - previousEnd) * 10} ms")
        }
        // sam błysk trwa 0,7 s
        starts.zip(ends).forEach { (on, off) -> assertTrue(off - on in 69..71, "błysk: ${(off - on) * 10} ms") }
    }

    @Test
    fun `flashes stay below three per second`() {
        // Bezpieczny próg dla osób wrażliwych na błyski (WCAG 2.3.1): najwyżej 3 błyski na sekundę.
        val brightness = (0 until 3_000).map { storm.activeAt(it * 0.01)?.second ?: 0f }
        val flashes = brightness.indices.filter { i ->
            i > 0 && brightness[i] >= FLASH && brightness[i - 1] < FLASH
        }
        (0 until 3_000 - 100).forEach { window ->
            val count = flashes.count { it in window until window + 100 }
            assertTrue(count <= 3, "$count błysków w sekundzie od ${window / 100.0} s")
        }
    }

    @Test
    fun `schedule repeats without end`() {
        val time = LightningStorm.FIRST_STRIKE + 0.05
        assertEquals(storm.activeAt(time)?.second, storm.activeAt(time + storm.cycle)?.second)
        assertEquals(storm.activeAt(time)?.first?.spot, storm.activeAt(time + 3 * storm.cycle)?.first?.spot)
    }

    @Test
    fun `each bolt runs down from its spot and has its own shape`() {
        val shapes = storm.strikes.take(6).map { strike ->
            val bolt = storm.bolt(strike)
            val main = bolt.first()
            assertEquals(storm.spots[strike.spot], main.first())
            main.zipWithNext().forEach { (a, b) -> assertTrue(b.y > a.y, "piorun biegnie w dół") }
            assertEquals(2, bolt.size, "z jedną odnogą")
            bolt
        }
        assertEquals(shapes.size, shapes.toSet().size)
        assertEquals(storm.bolt(storm.strikes[0]), storm.bolt(storm.strikes[0]))
    }

    @Test
    fun `lightning strikes below the title bar`() {
        val clearTop = 88f
        val below = LightningStorm(width, height, clearTop)
        below.spots.forEach { spot -> assertTrue(spot.y > clearTop + 10f, "błysk w ${spot.y} dp, pasek $clearTop dp") }
        below.strikes.forEach { strike ->
            below.bolt(strike).flatten().forEach { assertTrue(it.y > clearTop, "piorun sięga paska") }
        }
    }

    private companion object {
        /** Jasność, od której mignięcie liczy się jako błysk. */
        const val FLASH = 0.3f
    }
}
