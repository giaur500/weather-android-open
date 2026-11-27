package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals

/** Która scena czym się rusza: opad zostaje jak był, reszta dostaje swój ruch, burza — błyskawice. */
class SkySceneTest {

    @Test
    fun `every scene has its own kind of motion`() {
        // tyle gwiazd, ile było na nocnych obrazach (generator już ich nie rysuje)
        assertEquals(SkyAmbience(stars = 140, sun = true), SkyScene.CLEAR.ambience)
        assertEquals(SkyAmbience(stars = 70, clouds = CloudCover.PARTLY), SkyScene.PARTLY_CLOUDY.ambience)
        assertEquals(SkyAmbience(clouds = CloudCover.OVERCAST), SkyScene.CLOUDY.ambience)
        assertEquals(SkyAmbience(fog = true), SkyScene.FOG.ambience)
        assertEquals(SkyAmbience(lightning = true), SkyScene.STORM.ambience)
        listOf(SkyScene.RAIN, SkyScene.SNOW).forEach { scene ->
            assertEquals(SkyAmbience.NONE, scene.ambience, "$scene")
        }
    }

    @Test
    fun `precipitation stays as it was`() {
        assertEquals(PrecipitationKind.RAIN to 110, SkyScene.RAIN.precipitation to SkyScene.RAIN.particles)
        assertEquals(PrecipitationKind.SNOW to 130, SkyScene.SNOW.precipitation to SkyScene.SNOW.particles)
        assertEquals(PrecipitationKind.RAIN to 70, SkyScene.STORM.precipitation to SkyScene.STORM.particles)
        listOf(SkyScene.CLEAR, SkyScene.PARTLY_CLOUDY, SkyScene.CLOUDY, SkyScene.FOG).forEach { scene ->
            assertEquals(PrecipitationKind.NONE, scene.precipitation, "$scene")
        }
    }
}
