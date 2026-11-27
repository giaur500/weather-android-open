package emsoft.weather.core.domain.model

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Które ostrzeżenia obowiązują i w jakim języku pokazać ich treść. */
class AlertsTest {
    private val now = Instant.parse("2026-11-19T09:00:00Z")

    private fun alert(
        id: String,
        severity: AlertSeverity = AlertSeverity.MODERATE,
        start: String? = "2026-11-19T02:00:00+01:00",
        end: String? = "2026-11-19T23:59:00+01:00",
        texts: List<AlertText> = emptyList(),
    ) = WeatherAlert(
        id = id,
        title = "Ostrzeżenie $id",
        severity = severity,
        start = start?.let(OffsetDateTime::parse),
        end = end?.let(OffsetDateTime::parse),
        issuer = null,
        source = null,
        area = null,
        texts = texts,
    )

    @Test
    fun `alert is active from its start until its end`() {
        assertTrue(alert("a").isActiveAt(now))
        assertTrue(alert("a", start = "2026-11-19T10:00:00+01:00").isActiveAt(now), "zaczęło się równo teraz")
        assertFalse(alert("a", end = "2026-11-19T10:00:00+01:00").isActiveAt(now), "kończy się równo teraz")
    }

    @Test
    fun `future and past alerts are not active`() {
        assertFalse(alert("jutro", start = "2026-11-20T06:00:00+01:00", end = "2026-11-20T18:00:00+01:00").isActiveAt(now))
        assertFalse(alert("wczoraj", start = "2026-11-18T06:00:00+01:00", end = "2026-11-18T18:00:00+01:00").isActiveAt(now))
    }

    @Test
    fun `alert without an end is active until it disappears`() {
        assertTrue(alert("a", end = null).isActiveAt(now))
        assertTrue(alert("a", start = null).isActiveAt(now))
    }

    @Test
    fun `active alerts go from the highest severity and then from the earliest start`() {
        val alerts = listOf(
            alert("żółte-późniejsze", AlertSeverity.MODERATE, start = "2026-11-19T06:00:00+01:00"),
            alert("czerwone", AlertSeverity.EXTREME),
            alert("minione", AlertSeverity.EXTREME, start = "2026-11-18T06:00:00+01:00", end = "2026-11-18T18:00:00+01:00"),
            alert("żółte-wcześniejsze", AlertSeverity.MODERATE, start = "2026-11-19T01:00:00+01:00"),
            alert("pomarańczowe", AlertSeverity.SEVERE),
        )

        assertEquals(
            listOf("czerwone", "pomarańczowe", "żółte-wcześniejsze", "żółte-późniejsze"),
            alerts.activeAt(now).map { it.id },
        )
    }

    private val polish = AlertText("pl-PL", "Wiatr z kierunków zachodnich", "Spodziewaj się utrudnień.")
    private val english = AlertText("en-GB", "Wind westerly force 5 to 6", "BE AWARE.")
    private val italian = AlertText("it-IT", "Sono previsti fenomeni intensi", "ESSERE PREPARATI.")

    @Test
    fun `text in the system language wins`() {
        assertEquals(polish, AlertTexts.pick(listOf(english, polish), "pl-PL"))
        // sam kod języka albo inny region też pasuje
        assertEquals(polish, AlertTexts.pick(listOf(english, polish), "pl"))
        assertEquals(english, AlertTexts.pick(listOf(italian, english), "en-US"))
    }

    @Test
    fun `without the system language english is used instead of the original`() {
        // telefon po polsku, ostrzeżenie włoskie po włosku i angielsku — pokazujemy angielski
        assertEquals(english, AlertTexts.pick(listOf(italian, english), "pl-PL"))
        assertEquals(english, alert("a", texts = listOf(italian, english)).textFor("pl-PL"))
    }

    @Test
    fun `without the system language and english the original is still better than nothing`() {
        assertEquals(italian, AlertTexts.pick(listOf(italian), "pl-PL"))
        assertNull(AlertTexts.pick(emptyList(), "pl-PL"))
    }
}
