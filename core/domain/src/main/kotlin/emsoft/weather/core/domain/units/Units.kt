package emsoft.weather.core.domain.units

/** Przeliczenia z jednostek metrycznych, w których przechowywane są dane. */
object Units {
    /** Dolne granice kolejnych stopni skali Beauforta w km/h (1–12). */
    private val beaufortKmh = intArrayOf(1, 5, 11, 19, 28, 38, 49, 61, 74, 88, 102, 117)

    fun celsiusToFahrenheit(celsius: Double): Double = celsius * 9 / 5 + 32

    fun celsiusToKelvin(celsius: Double): Double = celsius + 273.15

    fun kmhToMph(kmh: Double): Double = kmh * 0.621371

    fun kmhToMetersPerSecond(kmh: Double): Double = kmh / 3.6

    fun kmhToKnots(kmh: Double): Double = kmh * 0.539957

    fun kmhToBeaufort(kmh: Double): Int = beaufortKmh.count { kmh >= it }

    fun millimetersToInches(millimeters: Double): Double = millimeters / 25.4

    fun kilometersToMiles(kilometers: Double): Double = kilometers * 0.621371

    fun hectopascalsToInchesOfMercury(hectopascals: Double): Double = hectopascals * 0.0295299830714
}
