package emsoft.weather.core.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Testy kontrolera przybliżenia mapy (`+` / `−` i ograniczenia zakresu). */
class RadarMapControllerTest {
    @Test
    fun `zoomIn and zoomOut step by one and clamp to bounds`() {
        val controller = RadarMapController(initialZoom = 5.0, minZoom = 4.0, maxZoom = 6.0)

        assertTrue(controller.canZoomIn)
        assertTrue(controller.canZoomOut)

        controller.zoomIn()
        assertEquals(6.0, controller.zoom)
        assertFalse(controller.canZoomIn)
        assertTrue(controller.canZoomOut)

        // Kolejne zoomIn nie przekracza maxZoom
        controller.zoomIn()
        assertEquals(6.0, controller.zoom)

        controller.zoomOut()
        controller.zoomOut()
        assertEquals(4.0, controller.zoom)
        assertTrue(controller.canZoomIn)
        assertFalse(controller.canZoomOut)

        // Kolejne zoomOut nie schodzi poniżej minZoom
        controller.zoomOut()
        assertEquals(4.0, controller.zoom)
    }
}
