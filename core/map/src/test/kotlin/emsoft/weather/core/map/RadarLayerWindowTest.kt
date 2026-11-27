package emsoft.weather.core.map

import kotlin.test.Test
import kotlin.test.assertEquals

/** Testy okna wstępnie ładowanych klatek radaru dla płynnej animacji osi czasu. */
class RadarLayerWindowTest {
    @Test
    fun `empty timeline produces empty window`() {
        assertEquals(emptySet(), RadarLayerWindow.activeIndices(frameCount = 0, selectedIndex = 0))
    }

    @Test
    fun `middle frame keeps one behind and two ahead`() {
        assertEquals(setOf(4, 5, 6, 7), RadarLayerWindow.activeIndices(frameCount = 20, selectedIndex = 5))
    }

    @Test
    fun `start of timeline clamps cleanly to zero`() {
        assertEquals(setOf(0, 1, 2), RadarLayerWindow.activeIndices(frameCount = 20, selectedIndex = 0))
    }

    @Test
    fun `end of timeline preloads frame zero for seamless loop`() {
        assertEquals(setOf(18, 19, 0), RadarLayerWindow.activeIndices(frameCount = 20, selectedIndex = 19))
    }
}
