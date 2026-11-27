package emsoft.weather.core.domain.usecase

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.domain.model.Granularity
import emsoft.weather.core.domain.model.HourlyEntry
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Przeniesione z testów wtyczki Kodi (lista godzinowa: kwadranse, potem pełne godziny). */
class BuildHourlyTimelineUseCaseTest {
    private val buildTimeline = BuildHourlyTimelineUseCase()

    // Obserwacja z 13:31 → kwadranse od 13:45 (28 wpisów, do 20:30), godziny od 14:00.
    private val forecast = SampleForecasts.forecast()

    private fun List<HourlyEntry>.times(): List<String> =
        map { it.time.format(DateTimeFormatter.ofPattern("HH:mm")) }

    @Test
    fun `quarters lead for one hour then full hours follow`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours, leadHours = 1)

        assertEquals(
            listOf("13:45", "14:00", "14:15", "14:30", "14:45", "15:00", "16:00"),
            timeline.times().take(7),
        )
        assertEquals(5, timeline.count { it.granularity == Granularity.QUARTER })
    }

    @Test
    fun `three hour lead keeps quarters up to the limit inclusive`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours, leadHours = 3)

        assertEquals("16:45", timeline.times()[12])
        assertEquals("17:00", timeline.times()[13])
        assertEquals(Granularity.HOUR, timeline[13].granularity)
    }

    @Test
    fun `lead longer than the series keeps all quarters`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours, leadHours = 7)

        assertEquals(forecast.quarters, timeline.take(forecast.quarters.size))
        assertEquals("21:00", timeline.times()[forecast.quarters.size])
    }

    @Test
    fun `by default all quarters lead and hours follow after the last of them`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours)

        assertEquals(forecast.quarters, timeline.take(forecast.quarters.size))
        assertEquals(listOf("20:15", "20:30", "21:00", "22:00"), timeline.times().subList(26, 30))
        assertTrue(timeline.drop(forecast.quarters.size).all { it.granularity == Granularity.HOUR })
    }

    @Test
    fun `zero lead returns hours only`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours, leadHours = 0)

        assertEquals(listOf("14:00", "15:00", "16:00"), timeline.times().take(3))
        assertEquals(forecast.hours, timeline)
    }

    @Test
    fun `missing quarters fall back to hours`() {
        val timeline = buildTimeline(emptyList(), forecast.hours, leadHours = 3)

        assertEquals(forecast.hours, timeline)
    }

    @Test
    fun `timeline is strictly ascending`() {
        val timeline = buildTimeline(forecast.quarters, forecast.hours, leadHours = 2)

        assertTrue(timeline.zipWithNext().all { (a, b) -> a.time.isBefore(b.time) })
    }
}
