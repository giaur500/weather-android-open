package emsoft.weather.backend.openmeteo.mapper

import emsoft.weather.core.domain.model.Twilight
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Lokalny kalkulator astronomiczny NOAA wyznaczający świt i zmierzch cywilny (zenit 96,0°, czyli
 * Słońce 6° pod horyzontem) oraz południe słoneczne dla dowolnych współrzędnych i przesunięcia
 * strefy [ZoneOffset] — bez dodatkowych zapytań HTTP.
 */
internal object SolarTwilightCalculator {

    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI
    private const val CIVIL_ZENITH_DEG = 96.0
    private const val MILLIS_PER_DAY = 86_400_000L
    private const val HALF_DAY_MILLIS = 43_200_000L

    fun compute(latitude: Double, longitude: Double, date: LocalDate, offset: ZoneOffset): Twilight {
        val localMidnightUtcMs = date.atStartOfDay().toInstant(offset).toEpochMilli()
        val localNoonUtcMs = localMidnightUtcMs + HALF_DAY_MILLIS
        val dayOfYear = date.dayOfYear
        val gamma = (2.0 * PI / 365.0) * (dayOfYear - 1)

        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )

        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val solarNoonUtcMin = 720.0 - 4.0 * longitude - eqTime
        val dayStartUtcMs = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        var solarNoonMs = dayStartUtcMs + (solarNoonUtcMin * 60_000.0).roundToLong()
        if (solarNoonMs - localNoonUtcMs > HALF_DAY_MILLIS) solarNoonMs -= MILLIS_PER_DAY
        if (solarNoonMs - localNoonUtcMs < -HALF_DAY_MILLIS) solarNoonMs += MILLIS_PER_DAY

        val latRad = latitude * DEG2RAD
        val cosHa = cos(CIVIL_ZENITH_DEG * DEG2RAD) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl)

        val dawn: OffsetDateTime?
        val dusk: OffsetDateTime?
        if (cosHa.isFinite() && cosHa in -1.0..1.0) {
            val halfSpanMs = (acos(cosHa) * RAD2DEG * 4.0 * 60_000.0).roundToLong()
            dawn = Instant.ofEpochMilli(solarNoonMs - halfSpanMs).atOffset(offset)
            dusk = Instant.ofEpochMilli(solarNoonMs + halfSpanMs).atOffset(offset)
        } else {
            dawn = null
            dusk = null
        }

        return Twilight(
            date = date,
            dawn = dawn,
            dusk = dusk,
            solarNoon = Instant.ofEpochMilli(solarNoonMs).atOffset(offset),
        )
    }
}
