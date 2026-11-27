package emsoft.weather.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LocationOrderTest {
    private fun location(id: String) = Location(LocationId(id), id, Geocode(0.0, 0.0))
    private fun ids(vararg values: String) = values.map(::LocationId)

    private val a = location("a")
    private val b = location("b")
    private val c = location("c")

    @Test
    fun `locations follow the given order`() {
        assertEquals(listOf(c, a, b), listOf(a, b, c).orderedBy(ids("c", "a", "b")))
    }

    @Test
    fun `locations missing from the order stay at the end in their previous order`() {
        // np. dodana w trakcie przestawiania listy
        assertEquals(listOf(c, a, b), listOf(a, b, c).orderedBy(ids("c")))
    }

    @Test
    fun `unknown and repeated ids are ignored`() {
        assertEquals(listOf(b, a, c), listOf(a, b, c).orderedBy(ids("x", "b", "b", "a", "y")))
    }

    @Test
    fun `empty order keeps the list as it is`() {
        assertEquals(listOf(a, b, c), listOf(a, b, c).orderedBy(emptyList()))
    }
}
