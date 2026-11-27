package emsoft.weather.core.domain.astronomy

import java.time.Instant
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Wysokość słońca nad horyzontem w danej chwili i miejscu — algorytm NOAA Solar Calculator
 * (J. Meeus, „Astronomical Algorithms", wersja o niskiej precyzji). Błąd rzędu setnych części
 * stopnia dla lat 1800–2100; wartości zgodne z godzinowymi kątami z `v2/astro` serwisu
 * do ok. 0,1°. Serwis nie podaje kąta w dowolnej chwili, więc liczymy go sami.
 */
object SolarPosition {

    /**
     * Wysokość środka tarczy słońca w stopniach: dodatnia nad horyzontem, ujemna pod nim.
     *
     * @param refraction `true` — kąt pozorny, taki, pod jakim słońce widać (atmosfera unosi obraz
     *   przy horyzoncie o ok. pół stopnia); `false` — kąt geometryczny
     */
    fun elevation(at: Instant, latitude: Double, longitude: Double, refraction: Boolean = true): Double {
        val julianDay = at.epochSecond / SECONDS_PER_DAY + at.nano / NANOS_PER_DAY + UNIX_EPOCH_JULIAN_DAY
        val century = (julianDay - J2000) / DAYS_PER_CENTURY

        val meanLongitude = (280.46646 + century * (36000.76983 + century * 0.0003032)).mod(FULL_CIRCLE)
        val meanAnomaly = 357.52911 + century * (35999.05029 - 0.0001537 * century)
        val eccentricity = 0.016708634 - century * (0.000042037 + 0.0000001267 * century)
        val anomaly = Math.toRadians(meanAnomaly)
        val center = sin(anomaly) * (1.914602 - century * (0.004817 + 0.000014 * century)) +
            sin(2 * anomaly) * (0.019993 - 0.000101 * century) +
            sin(3 * anomaly) * 0.000289
        val node = Math.toRadians(125.04 - 1934.136 * century)
        val apparentLongitude = Math.toRadians(meanLongitude + center - 0.00569 - 0.00478 * sin(node))
        val meanObliquity = 23.0 + (26.0 + (21.448 - century * (46.815 + century * (0.00059 - century * 0.001813))) / 60.0) / 60.0
        val obliquity = Math.toRadians(meanObliquity + 0.00256 * cos(node))
        val declination = asin(sin(obliquity) * sin(apparentLongitude))

        // Równanie czasu (minuty): różnica między czasem słonecznym prawdziwym a średnim.
        val y = tan(obliquity / 2).let { it * it }
        val longitudeRad = Math.toRadians(meanLongitude)
        val equationOfTime = 4 * Math.toDegrees(
            y * sin(2 * longitudeRad) -
                2 * eccentricity * sin(anomaly) +
                4 * eccentricity * y * sin(anomaly) * cos(2 * longitudeRad) -
                0.5 * y * y * sin(4 * longitudeRad) -
                1.25 * eccentricity * eccentricity * sin(2 * anomaly),
        )

        val utcMinutes = (at.epochSecond.mod(SECONDS_PER_DAY.toLong()) + at.nano / NANOS_PER_SECOND) / SECONDS_PER_MINUTE
        val trueSolarMinutes = (utcMinutes + equationOfTime + MINUTES_PER_DEGREE * longitude).mod(MINUTES_PER_DAY)
        val hourAngle = Math.toRadians(trueSolarMinutes / MINUTES_PER_DEGREE - HALF_CIRCLE)

        val lat = Math.toRadians(latitude)
        val cosZenith = (sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle)).coerceIn(-1.0, 1.0)
        val geometric = RIGHT_ANGLE - Math.toDegrees(acos(cosZenith))
        return if (refraction) geometric + refractionDegrees(geometric) else geometric
    }

    /** Poprawka na refrakcję atmosferyczną w stopniach, przybliżenie NOAA dla wysokości [elevation]. */
    internal fun refractionDegrees(elevation: Double): Double {
        val arcSeconds = when {
            elevation > 85.0 -> 0.0
            elevation > 5.0 -> {
                val t = tan(Math.toRadians(elevation))
                58.1 / t - 0.07 / (t * t * t) + 0.000086 / (t * t * t * t * t)
            }
            elevation > -0.575 ->
                1735.0 + elevation * (-518.2 + elevation * (103.4 + elevation * (-12.79 + elevation * 0.711)))
            else -> -20.772 / tan(Math.toRadians(elevation))
        }
        return arcSeconds / ARC_SECONDS_PER_DEGREE
    }

    private const val SECONDS_PER_DAY = 86_400.0
    private const val NANOS_PER_DAY = 86_400e9
    private const val NANOS_PER_SECOND = 1e9
    private const val SECONDS_PER_MINUTE = 60.0
    private const val MINUTES_PER_DAY = 1_440.0
    private const val MINUTES_PER_DEGREE = 4.0
    private const val UNIX_EPOCH_JULIAN_DAY = 2_440_587.5
    private const val J2000 = 2_451_545.0
    private const val DAYS_PER_CENTURY = 36_525.0
    private const val FULL_CIRCLE = 360.0
    private const val HALF_CIRCLE = 180.0
    private const val RIGHT_ANGLE = 90.0
    private const val ARC_SECONDS_PER_DEGREE = 3_600.0
}
