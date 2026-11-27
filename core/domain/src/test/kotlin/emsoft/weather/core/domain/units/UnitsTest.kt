package emsoft.weather.core.domain.units

import kotlin.test.Test
import kotlin.test.assertEquals

class UnitsTest {
    @Test
    fun temperature() {
        assertEquals(64.4, Units.celsiusToFahrenheit(18.0), 1e-9)
        assertEquals(14.0, Units.celsiusToFahrenheit(-10.0), 1e-9)
        assertEquals(291.15, Units.celsiusToKelvin(18.0), 1e-9)
    }

    @Test
    fun speed() {
        assertEquals(11.8, Units.kmhToMph(19.0), 0.01)
        assertEquals(5.0, Units.kmhToMetersPerSecond(18.0), 1e-9)
        assertEquals(10.26, Units.kmhToKnots(19.0), 0.01)
    }

    @Test
    fun `beaufort scale boundaries`() {
        assertEquals(0, Units.kmhToBeaufort(0.5))
        assertEquals(1, Units.kmhToBeaufort(1.0))
        assertEquals(3, Units.kmhToBeaufort(18.9))
        assertEquals(4, Units.kmhToBeaufort(19.0))
        assertEquals(12, Units.kmhToBeaufort(117.0))
        assertEquals(12, Units.kmhToBeaufort(200.0))
    }

    @Test
    fun `precipitation distance and pressure`() {
        assertEquals(1.0, Units.millimetersToInches(25.4), 1e-9)
        assertEquals(9.94, Units.kilometersToMiles(16.0), 0.01)
        assertEquals(29.92, Units.hectopascalsToInchesOfMercury(1013.25), 0.01)
    }
}
