package emsoft.weather.core.domain.astronomy

import java.time.OffsetDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SolarPositionTest {
    private val latitude = 53.14
    private val longitude = 23.07

    /**
     * Kąty geometryczne z `v2/astro` (`sun.elevations[].deg`) dla 53.14,23.07 i 18.11.2026,
     * pełne godziny 00:00–23:00 czasu lokalnego (+01:00).
     */
    private val serviceElevations = listOf(
        -54.717699, -50.142573, -43.194658, -34.92533, -26.063678, -17.106228, -8.437835, -0.412358,
        6.601219, 12.204517, 15.995263, 17.640855, 16.977771, 14.073047, 9.198035, 2.736217,
        -4.90704, -13.350604, -22.239414, -31.211589, -39.834089, -47.497915, -53.291263, -56.045872,
    )

    private fun at(text: String) = OffsetDateTime.parse(text).toInstant()

    @Test
    fun `whole day agrees with the hourly angles of the service`() {
        serviceElevations.forEachIndexed { hour, expected ->
            val time = at("2026-11-18T%02d:00:00+01:00".format(hour))
            val actual = SolarPosition.elevation(time, latitude, longitude, refraction = false)
            assertEquals(expected, actual, 0.2, "godzina $hour")
        }
    }

    @Test
    fun `solar noon is the highest point of the day`() {
        // Górowanie według serwisu: 11:14:16, 17,694°.
        val noon = SolarPosition.elevation(at("2026-11-18T11:14:16+01:00"), latitude, longitude, refraction = false)
        assertEquals(17.694, noon, 0.2)
        listOf("10:14", "12:14").forEach { time ->
            assertTrue(SolarPosition.elevation(at("2026-11-18T$time:16+01:00"), latitude, longitude, refraction = false) < noon)
        }
    }

    @Test
    fun `refraction lifts the sun most at the horizon`() {
        // O wschodzie (06:58:10) środek tarczy jest geometrycznie pod horyzontem, pozornie prawie na nim.
        val sunrise = at("2026-11-18T06:58:10+01:00")
        assertEquals(-0.70, SolarPosition.elevation(sunrise, latitude, longitude, refraction = false), 0.05)
        assertEquals(-0.23, SolarPosition.elevation(sunrise, latitude, longitude), 0.05)
        // Wyżej poprawka maleje do ułamków minuty kątowej.
        val morning = at("2026-11-18T09:08:00+01:00")
        assertEquals(
            0.07,
            SolarPosition.elevation(morning, latitude, longitude) - SolarPosition.elevation(morning, latitude, longitude, refraction = false),
            0.02,
        )
        assertEquals(0.0, SolarPosition.refractionDegrees(89.0))
    }

    @Test
    fun `signs hold on both hemispheres and at the equator`() {
        // Równonoc wiosenna, południe słoneczne na równiku: słońce prawie w zenicie.
        val equator = SolarPosition.elevation(at("2026-03-20T12:07:00Z"), 0.0, 0.0, refraction = false)
        assertTrue(equator > 88.0, "równik: $equator")
        // Grudzień: w Sydney w południe słońce wysoko, w Białymstoku nisko; o północy oba pod horyzontem.
        // Sydney w grudniu ma czas letni (+11), więc słońce góruje ok. 12:53: 90° − (33,87° − 23,44°) ≈ 79,6°.
        val sydneyNoon = SolarPosition.elevation(at("2026-12-21T12:53:00+11:00"), -33.87, 151.21)
        val bialystokNoon = SolarPosition.elevation(at("2026-12-21T11:16:00+01:00"), latitude, longitude)
        assertEquals(79.6, sydneyNoon, 0.3, "Sydney")
        assertTrue(abs(bialystokNoon - 13.4) < 0.5, "Białystok: $bialystokNoon")
        assertTrue(SolarPosition.elevation(at("2026-12-21T00:00:00+01:00"), latitude, longitude) < -50.0)
    }
}
