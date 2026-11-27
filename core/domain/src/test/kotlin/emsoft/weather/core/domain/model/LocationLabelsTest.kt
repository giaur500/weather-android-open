package emsoft.weather.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LocationLabelsTest {
    private fun location(id: String, name: String, region: String? = null) =
        Location(LocationId(id), name, Geocode(0.0, 0.0), adminDistrict = region)

    @Test
    fun `different names are labelled with the name alone`() {
        val list = listOf(location("a", "Augustów", "podlaskie"), location("b", "Warszawa", "mazowieckie"))

        assertEquals(listOf("Augustów", "Warszawa"), list.listLabels())
    }

    @Test
    fun `a repeated name gets its region, in list order`() {
        val list = listOf(
            location("a", "Augustów", "województwo podlaskie"),
            location("w", "Warszawa"),
            location("l", "Augustów", "województwo łódzkie"),
        )

        assertEquals(
            listOf("Augustów, województwo podlaskie", "Warszawa", "Augustów, województwo łódzkie"),
            list.listLabels(),
        )
    }

    @Test
    fun `a repeated name without a region stays the name`() {
        val list = listOf(location("a", "Augustów", "  "), location("l", "Augustów", "województwo łódzkie"))

        assertEquals(listOf("Augustów", "Augustów, województwo łódzkie"), list.listLabels())
    }
}
