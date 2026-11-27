package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId

/** Miejscowości do wyszukiwarki i listy w wariancie demo oraz w testach. */
object SampleLocations {
    val augustow = poland("sample-augustow", "Augustów", 53.843, 22.982, "Powiat Augustowski", "podlaskie")
    val augustowLodzkie = poland("sample-augustow-lodzkie", "Augustów", 51.9, 19.5, "Powiat Zgierski", "łódzkie")
    val warszawa = poland("sample-warszawa", "Warszawa", 52.23, 21.01, null, "mazowieckie")
    val zakopane = poland("sample-zakopane", "Zakopane", 49.299, 19.949, "Powiat Tatrzański", "małopolskie")
    val bialystok = poland("sample-bialystok", "Białystok", 53.132, 23.169, null, "podlaskie")
    val bialaPodlaska = poland("sample-biala-podlaska", "Biała Podlaska", 52.032, 23.116, null, "lubelskie")

    val ojmiakon = Location(
        id = LocationId("sample-ojmiakon"),
        name = "Ojmiakon",
        geocode = Geocode(63.46, 142.79),
        address = "Ojmiakon, Jakucja, Rosja",
        adminDistrict = "Jakucja",
        country = "Rosja",
        countryCode = "RU",
        timeZone = "Asia/Ust-Nera",
    )

    val wierchojansk = Location(
        id = LocationId("sample-wierchojansk"),
        name = "Wierchojańsk",
        geocode = Geocode(67.55, 133.39),
        address = "Wierchojańsk, Jakucja, Rosja",
        adminDistrict = "Jakucja",
        country = "Rosja",
        countryCode = "RU",
        timeZone = "Asia/Vladivostok",
    )

    val alAin = Location(
        id = LocationId("sample-al-ain"),
        name = "Al Ain",
        geocode = Geocode(24.21, 55.76),
        address = "Al Ain, Abu Zabi, Zjednoczone Emiraty Arabskie",
        adminDistrict = "Abu Zabi",
        country = "Zjednoczone Emiraty Arabskie",
        countryCode = "AE",
        timeZone = "Asia/Dubai",
    )

    val sanAntonio = Location(
        id = LocationId("sample-san-antonio"),
        name = "San Antonio de los Cobres",
        geocode = Geocode(-24.22, -66.32),
        address = "San Antonio de los Cobres, Salta, Argentyna",
        adminDistrict = "Salta",
        country = "Argentyna",
        countryCode = "AR",
        timeZone = "America/Argentina/Salta",
    )

    /** Lokalizacja „z urządzenia" w wariancie demo. */
    val current = bialystok.copy(id = LocationId.CURRENT)

    /**
     * Zapisane lokalizacje wariantu demo — różne strefy i pogody, żeby było widać dzień i noc,
     * a za nimi wzorniki wszystkich scen nieba ([SampleScenes]).
     */
    val demoSaved = listOf(augustow, bialaPodlaska, ojmiakon, alAin, wierchojansk, sanAntonio) + SampleScenes.locations

    /** Wszystko, co znajduje wyszukiwarka. */
    val all = listOf(
        augustow, augustowLodzkie, warszawa, zakopane, bialystok, bialaPodlaska,
        ojmiakon, wierchojansk, alAin, sanAntonio,
    )

    private fun poland(id: String, name: String, lat: Double, lon: Double, county: String?, province: String) =
        Location(
            id = LocationId(id),
            name = name,
            geocode = Geocode(lat, lon),
            address = listOfNotNull(name, county, "województwo $province", "Polska").joinToString(),
            adminDistrict = "województwo $province",
            country = "Polska",
            countryCode = "PL",
            timeZone = "Europe/Warsaw",
        )
}
