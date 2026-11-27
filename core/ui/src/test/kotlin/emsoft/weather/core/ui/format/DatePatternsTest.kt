package emsoft.weather.core.ui.format

import kotlin.test.Test
import kotlin.test.assertEquals

class DatePatternsTest {
    @Test
    fun `year at the end goes away with its separator`() {
        assertEquals("d.MM", DatePatterns.stripYear("d.MM.y"))
        assertEquals("M/d", DatePatterns.stripYear("M/d/yy"))
        assertEquals("MMMM d", DatePatterns.stripYear("MMMM d, y"))
        assertEquals("d. MMMM", DatePatterns.stripYear("d. MMMM y"))
    }

    @Test
    fun `quoted words around the year go away with it`() {
        assertEquals("d 'de' MMMM", DatePatterns.stripYear("d 'de' MMMM 'de' y"))
        assertEquals("d MMM", DatePatterns.stripYear("d MMM y 'r.'"))
    }

    @Test
    fun `year at the start goes away with what follows it`() {
        assertEquals("M月d日", DatePatterns.stripYear("y年M月d日"))
        assertEquals("MM. dd.", DatePatterns.stripYear("y. MM. dd."))
    }

    @Test
    fun `pattern without a year stays as it is`() {
        assertEquals("dd.MM", DatePatterns.stripYear("dd.MM"))
        assertEquals("d 'o''clock' MMM", DatePatterns.stripYear("d 'o''clock' MMM"))
    }
}
