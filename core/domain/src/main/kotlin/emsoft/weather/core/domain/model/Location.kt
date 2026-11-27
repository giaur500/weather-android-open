package emsoft.weather.core.domain.model

/** Trwały identyfikator lokalizacji: `placeId` z wyszukiwarki, a gdy go brak — geokod. */
@JvmInline
value class LocationId(val value: String) {
    companion object {
        /** Identyfikator lokalizacji ustalanej z pozycji urządzenia (nie należy do zapisanych). */
        val CURRENT = LocationId("@current")
    }
}

/** Współrzędne punktu, dla którego pobierana jest prognoza. */
data class Geocode(val latitude: Double, val longitude: Double) {
    /** Postać używana w zapytaniach do API i jako klucz cache, np. `53.843,22.982`. */
    fun asQuery(): String = "$latitude,$longitude"
}

/** Miejscowość wybrana przez użytkownika (wynik wyszukiwarki). */
data class Location(
    val id: LocationId,
    val name: String,
    val geocode: Geocode,
    val address: String? = null,
    val adminDistrict: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    /** Strefa czasowa IANA, np. `Europe/Warsaw`. */
    val timeZone: String? = null,
    /**
     * Opcjonalne natywne identyfikatory tej miejscowości w poszczególnych wtyczkach backendu
     * (mapa `backendId -> nativeId`), np. klucz stacji lub miasta dla dostawców bez GPS.
     */
    val providerKeys: Map<String, String> = emptyMap(),
)

/**
 * Lokalizacje ułożone według [order]: najpierw wskazane, w podanej kolejności, a za nimi pozostałe
 * w dotychczasowej kolejności (np. dodane, gdy użytkownik przestawiał listę). Identyfikatory,
 * których nie ma wśród lokalizacji, są pomijane.
 */
fun List<Location>.orderedBy(order: List<LocationId>): List<Location> {
    val byId = associateBy { it.id }
    val placed = order.distinct().mapNotNull(byId::get)
    val placedIds = placed.mapTo(HashSet()) { it.id }
    return placed + filterNot { it.id in placedIds }
}

/**
 * Podpisy lokalizacji takie jak na liście, w tej samej kolejności: nazwa, a gdy ta sama nazwa
 * powtarza się na liście — nazwa z regionem (np. „Augustów, województwo łódzkie"), żeby dało się
 * je odróżnić. Tak samo podpisane są skróty ikony aplikacji.
 */
fun List<Location>.listLabels(): List<String> {
    val repeated = groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    return map { location ->
        if (location.name in repeated) {
            listOfNotNull(location.name, location.adminDistrict?.takeIf { it.isNotBlank() }).joinToString()
        } else {
            location.name
        }
    }
}
