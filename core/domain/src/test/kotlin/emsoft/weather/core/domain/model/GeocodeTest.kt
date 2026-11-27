package emsoft.weather.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class GeocodeTest {
    @Test
    fun `query form matches the python client`() {
        assertEquals("53.843,22.982", Geocode(53.843, 22.982).asQuery())
        assertEquals("51.9,19.5", Geocode(51.9, 19.5).asQuery())
        assertEquals("52.0,-21.01", Geocode(52.0, -21.01).asQuery())
    }
}
