package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.backend.openmeteo.remote.dto.GeocodingResponseDto
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId

internal class OpenMeteoLocationMapper {

    fun map(dto: GeocodingResponseDto): List<Location> =
        dto.results.mapNotNull { item ->
            val lat = item.latitude ?: return@mapNotNull null
            val lon = item.longitude ?: return@mapNotNull null
            val name = item.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val geocode = Geocode(latitude = lat, longitude = lon)
            val id = item.id?.let { LocationId("om:$it") } ?: LocationId(geocode.asQuery())
            val addressParts = listOfNotNull(
                item.admin1?.trim()?.takeIf { it.isNotEmpty() },
                item.country?.trim()?.takeIf { it.isNotEmpty() },
            )
            Location(
                id = id,
                name = name,
                geocode = geocode,
                address = addressParts.takeIf { it.isNotEmpty() }?.joinToString(", "),
                adminDistrict = item.admin1?.trim()?.takeIf { it.isNotEmpty() },
                country = item.country?.trim()?.takeIf { it.isNotEmpty() },
                countryCode = item.countryCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                timeZone = item.timezone?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
}
