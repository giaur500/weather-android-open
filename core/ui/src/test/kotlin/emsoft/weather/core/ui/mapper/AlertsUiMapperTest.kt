package emsoft.weather.core.ui.mapper

import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleProfile
import emsoft.weather.core.data.fake.SampleTrend
import emsoft.weather.core.designsystem.theme.AlertLevel
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.AlertText
import emsoft.weather.core.domain.model.WeatherAlert
import emsoft.weather.core.ui.TestFormat
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Ostrzeżenia i nadchodzące zmiany na modelach ekranu — w czwartek 19 listopada 2026 o 10:00. */
class AlertsUiMapperTest {
    private val mapper = WeatherUiMapper(TestFormat.formatter())
    private val observedAt = OffsetDateTime.parse("2026-11-19T10:00:00+01:00")
    private val now: Instant = observedAt.toInstant()
    private val forecast = SampleForecasts.forecast(observedAt = observedAt)

    private val english = AlertText("en-GB", "Strong winds along the coasts.", "BE PREPARED.")
    private val italian = AlertText("it-IT", "Venti forti lungo le coste.", "ESSERE PREPARATI.")
    private val polish = AlertText("pl-PL", "Silny wiatr z zachodu.", "Zabezpiecz luźne przedmioty.")

    private fun alert(
        id: String,
        severity: AlertSeverity,
        start: String = "2026-11-19T02:00:00+01:00",
        end: String? = "2026-11-19T23:59:00+01:00",
        texts: List<AlertText> = listOf(english, italian),
        source: String? = "EUMETNET - MeteoAlarm",
    ) = WeatherAlert(
        id = id,
        title = "Ostrzeżenie $id",
        severity = severity,
        start = OffsetDateTime.parse(start),
        end = end?.let(OffsetDateTime::parse),
        issuer = "Servizio Meteorologico - Italy",
        source = source,
        area = "Toscana",
        texts = texts,
    )

    @Test
    fun `only alerts in force, from the highest, with clear dates of the place`() {
        val alerts = listOf(
            alert("jutro", AlertSeverity.EXTREME, start = "2026-11-20T06:00:00+01:00", end = "2026-11-20T18:00:00+01:00"),
            alert("deszcz", AlertSeverity.MODERATE),
            alert("wiatr", AlertSeverity.SEVERE),
        )

        val ui = mapper.alerts(forecast.copy(alerts = alerts), now)

        assertEquals(listOf("wiatr", "deszcz"), ui.map { it.id })
        with(ui.first()) {
            assertEquals(AlertLevel.ORANGE, level)
            assertEquals("Ostrzeżenie wiatr", title)
            assertEquals("czw., 19 lis, 02:00", from)
            assertEquals("czw., 19 lis, 23:59", to)
            assertEquals("Servizio Meteorologico - Italy", issuer)
        }
        assertEquals(AlertLevel.YELLOW, ui.last().level)
    }

    @Test
    fun `severity colours go up to red`() {
        assertEquals(
            listOf(AlertLevel.RED, AlertLevel.ORANGE, AlertLevel.YELLOW, AlertLevel.YELLOW, AlertLevel.YELLOW),
            AlertSeverity.entries.map { it.level },
        )
    }

    @Test
    fun `texts in the system language and otherwise in english`() {
        val italianAndEnglish = mapper.alerts(forecast.copy(alerts = listOf(alert("a", AlertSeverity.SEVERE))), now).single()
        assertEquals("Strong winds along the coasts.", italianAndEnglish.description)
        assertEquals("BE PREPARED.", italianAndEnglish.instruction)

        val withPolish = alert("b", AlertSeverity.MODERATE, texts = listOf(english, polish))
        assertEquals("Silny wiatr z zachodu.", mapper.alerts(forecast.copy(alerts = listOf(withPolish)), now).single().description)
    }

    @Test
    fun `alert without an end and without texts`() {
        val ui = mapper.alerts(forecast.copy(alerts = listOf(alert("a", AlertSeverity.MINOR, end = null, texts = emptyList()))), now).single()

        assertNull(ui.to)
        assertNull(ui.description)
    }

    @Test
    fun `meteoalarm source links to its site`() {
        val ui = mapper.alerts(forecast.copy(alerts = listOf(alert("a", AlertSeverity.SEVERE))), now).single()
        assertEquals("https://meteoalarm.org", ui.sourceUrl)

        val other = mapper.alerts(forecast.copy(alerts = listOf(alert("b", AlertSeverity.SEVERE, source = "NWS"))), now).single()
        assertNull(other.sourceUrl)
    }

    @Test
    fun `list card shows the highest alert and how many more`() {
        val alerts = listOf(alert("deszcz", AlertSeverity.MODERATE), alert("wiatr", AlertSeverity.SEVERE), alert("burza", AlertSeverity.MODERATE))

        val badge = assertNotNull(mapper.alertBadge(forecast.copy(alerts = alerts), now))

        assertEquals("Ostrzeżenie wiatr", badge.title)
        assertEquals(AlertLevel.ORANGE, badge.level)
        assertEquals(2, badge.more)
        assertNull(mapper.alertBadge(forecast, now))
    }

    @Test
    fun `upcoming changes only when the weather changes`() {
        assertNull(mapper.trends(forecast), "stabilna pogoda")

        val cooling = SampleForecasts.forecast(observedAt = observedAt, profile = SampleProfile.DEFAULT.copy(trend = SampleTrend.COOLING))
        val trends = assertNotNull(mapper.trends(cooling))

        assertEquals("W kolejnych 3 dniach nastąpi ochłodzenie.", trends.text.replace('\u00A0', ' '))
        assertEquals("2026-11-21", trends.date)

        val several = SampleForecasts.forecast(
            observedAt = observedAt,
            profile = SampleProfile.CLOUDY.copy(trend = SampleTrend.SEVERAL, dailySnow = 0.0),
        )
        val combined = assertNotNull(mapper.trends(several))
        assertEquals(
            "W kolejnych 3 dniach wystąpią znaczne opady śniegu i silny wiatr, a w kolejnych 7 dniach nastąpi ochłodzenie.",
            combined.text.replace('\u00A0', ' '),
        )
        assertEquals("2026-11-21", combined.date)
    }

    @Test
    fun `every demo trend pattern produces a sentence`() {
        SampleTrend.entries.forEach { sampleTrend ->
            val base = if (sampleTrend in setOf(SampleTrend.HEAVY_SNOW, SampleTrend.FREEZING_RAIN, SampleTrend.FOG, SampleTrend.SEVERAL)) {
                SampleProfile.CLOUDY.copy(dailySnow = 0.0)
            } else {
                SampleProfile.DEFAULT
            }
            val result = mapper.trends(SampleForecasts.forecast(observedAt = observedAt, profile = base.copy(trend = sampleTrend)))
            assertNotNull(result, "wzornik $sampleTrend powinien wygenerować komunikat")
        }
    }
}
