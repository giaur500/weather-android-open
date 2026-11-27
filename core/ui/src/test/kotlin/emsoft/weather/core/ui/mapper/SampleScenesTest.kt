package emsoft.weather.core.ui.mapper

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.data.fake.SampleScenes
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.ui.TestFormat
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Wzorniki tła w demo: każdy pokazuje swoją scenę i porę o każdej godzinie, a razem — wszystkie przypadki. */
class SampleScenesTest {
    private val mapper = WeatherUiMapper(TestFormat.formatter())

    private val expected = listOf(
        SkyScene.CLEAR, SkyScene.PARTLY_CLOUDY, SkyScene.CLOUDY, SkyScene.FOG,
        SkyScene.RAIN, SkyScene.SNOW, SkyScene.STORM,
    ).flatMap { listOf(it to false, it to true) }

    private val noon = OffsetDateTime.parse("2026-11-18T12:00:00+01:00")
    private val midnight = OffsetDateTime.parse("2026-11-18T00:10:00+01:00")

    @Test
    fun `every pattern shows its scene and time of day at noon and at midnight`() {
        assertEquals(expected.size, SampleScenes.all.size)
        SampleScenes.all.zip(expected).forEach { (pattern, case) ->
            listOf(noon, midnight).forEach { at ->
                val forecast = SampleForecasts.forecast(observedAt = at, profile = SampleForecasts.profileFor(pattern.location))
                assertEquals(case, mapper.sky(forecast) to mapper.isNight(forecast), "${pattern.location.name} o $at")
            }
        }
    }

    @Test
    fun `patterns cover every scene by day and by night`() {
        assertEquals(SkyScene.entries.size * 2, expected.toSet().size)
        assertEquals(SkyScene.entries.toSet(), expected.map { it.first }.toSet())
    }

    @Test
    fun `patterns follow the usual places on the demo list`() {
        val ids = SampleLocations.demoSaved.map { it.id }
        assertEquals(SampleScenes.locations.map { it.id }, ids.takeLast(SampleScenes.locations.size))
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SampleScenes.locations.none { it in SampleLocations.all }, "wyszukiwarka ich nie zna")
        assertEquals("Bezchmurnie — dzień", SampleScenes.locations.first().name)
        assertEquals("Burza — noc", SampleScenes.all.last().location.name)
    }
}
