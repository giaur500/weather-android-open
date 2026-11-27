package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.Accumulation
import emsoft.weather.core.domain.model.AirQuality
import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.AlertText
import emsoft.weather.core.domain.model.CurrentConditions
import emsoft.weather.core.domain.model.DailyForecast
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.DayPart
import emsoft.weather.core.domain.model.DetailSource
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.Granularity
import emsoft.weather.core.domain.model.HourlyEntry
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.Moon
import emsoft.weather.core.domain.model.SunTimes
import emsoft.weather.core.domain.model.TemperatureRange24h
import emsoft.weather.core.domain.model.Twilight
import emsoft.weather.core.domain.model.WeatherAlert
import emsoft.weather.core.domain.model.WeatherCondition
import emsoft.weather.core.domain.model.Wind
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Charakter pogody w danych przykładowych. */
data class SampleProfile(
    val temperature: Double,
    /** Dobowa amplituda temperatury (połowa różnicy dzień–noc). */
    val swing: Double,
    val dayCondition: WeatherCondition,
    val nightCondition: WeatherCondition,
    val condition: String,
    val precipChance: Int,
    val precipType: String,
    val dailyRain: Double,
    val dailySnow: Double,
    val humidity: Int,
    val dewPoint: Double,
    val windSpeed: Double,
    val windCardinal: String,
    val windDegrees: Int,
    val pressure: Double,
    val visibility: Double,
    val uvMax: Int,
    val airQuality: AirQuality,
    /** Stała pora obserwacji (wzorniki tła w demo); `null` — według godziny w miejscu. */
    val fixedDayOrNight: DayOrNight? = null,
    /** Ostrzeżenia obowiązujące w chwili obserwacji. */
    val alerts: List<SampleAlert> = emptyList(),
    /** Wyraźna zmiana pogody w kolejnych dniach (kafelek „Nadchodzące zmiany”). */
    val trend: SampleTrend? = null,
) {
    companion object {
        /** Łagodny dzień — profil domyślny, na nim opierają się testy. */
        val DEFAULT = SampleProfile(
            temperature = 18.0, swing = 4.0, dayCondition = WeatherCondition.PARTLY_CLOUDY_DAY, nightCondition = WeatherCondition.PARTLY_CLOUDY_NIGHT, condition = "Częściowe zachmurzenie",
            precipChance = 5, precipType = "rain", dailyRain = 0.0, dailySnow = 0.0, humidity = 69, dewPoint = 12.0,
            windSpeed = 5.0, windCardinal = "zach.", windDegrees = 260, pressure = 1020.4, visibility = 16.0, uvMax = 3,
            airQuality = AirQuality(
                index = 1, category = "Dobra", categoryIndex = 1, primaryPollutant = "O3",
                generalMessage = AIR_GOOD, sensitiveMessage = AIR_GOOD,
            ),
        )
        val CLOUDY = DEFAULT.copy(
            temperature = 5.0, swing = 2.0, dayCondition = WeatherCondition.CLOUDY, nightCondition = WeatherCondition.CLOUDY, condition = "Pochmurno", precipChance = 20,
            dailySnow = 0.05, precipType = "snow", humidity = 88, dewPoint = 4.0, windSpeed = 14.0, windCardinal = "płd.",
            windDegrees = 180, pressure = 1002.0, uvMax = 1,
            airQuality = AirQuality(
                index = 2, category = "Przeciętna", categoryIndex = 2, primaryPollutant = "PM2.5",
                generalMessage = AIR_FAIR, sensitiveMessage = AIR_FAIR,
            ),
        )
        val DRIZZLE = CLOUDY.copy(
            dayCondition = WeatherCondition.DRIZZLE, nightCondition = WeatherCondition.DRIZZLE, condition = "Mżawka", precipChance = 65, precipType = "rain",
            dailyRain = 3.9, dailySnow = 0.0, humidity = 93, windSpeed = 11.0,
        )
        val FROST = DEFAULT.copy(
            temperature = -43.0, swing = 2.0, dayCondition = WeatherCondition.MOSTLY_CLOUDY_DAY, nightCondition = WeatherCondition.MOSTLY_CLOUDY_NIGHT, condition = "Duże zachmurzenie",
            precipChance = 10, precipType = "snow", dailySnow = 0.2, humidity = 70, dewPoint = -47.0, windSpeed = 3.0,
            windCardinal = "płn.", windDegrees = 10, pressure = 1041.0, visibility = 9.0, uvMax = 0,
        )
        /** Mroźny dzień ze śniegiem — w wariancie demo widać spadające płatki. */
        val SNOW = FROST.copy(
            temperature = -31.0, dayCondition = WeatherCondition.SNOW, nightCondition = WeatherCondition.SNOW, condition = "Śnieg", precipChance = 85,
            dailySnow = 6.0, humidity = 88, dewPoint = -34.0, windSpeed = 7.0, windCardinal = "zach.",
            windDegrees = 270, visibility = 3.0,
        )
        val DESERT = DEFAULT.copy(
            temperature = 25.0, swing = 5.0, dayCondition = WeatherCondition.CLEAR_DAY, nightCondition = WeatherCondition.CLEAR_NIGHT, condition = "Bezchmurnie", precipChance = 0,
            humidity = 32, dewPoint = 6.0, windSpeed = 9.0, windCardinal = "płn.-wsch.", windDegrees = 45,
            pressure = 1012.0, uvMax = 8,
            airQuality = AirQuality(
                index = 4, category = "Zła", categoryIndex = 4, primaryPollutant = "PM2.5",
                generalMessage = "Postaraj się ograniczyć intensywną aktywność na wolnym powietrzu, jeżeli odczuwasz objawy, " +
                    "takie jak podrażnienie oczu, kaszel czy ból gardła.",
                sensitiveMessage = "Postaraj się ograniczyć aktywność fizyczną (szczególnie na wolnym powietrzu), " +
                    "zwłaszcza w razie wystąpienia objawów.",
            ),
        )
        val HIGHLAND = DEFAULT.copy(
            temperature = 11.0, swing = 7.5, humidity = 11, dewPoint = -13.0, windSpeed = 26.0, windDegrees = 270,
            pressure = 1007.0, dailyRain = 1.3, uvMax = 9,
        )
    }
}

/** Opisy jakości powietrza jak w serwisie (skala EAQI): poziom 1 i 2 — jednakowe dla obu grup. */
private const val AIR_GOOD = "Jakość powietrza jest dobra. Możesz się cieszyć swoimi ulubionymi zajęciami na wolnym powietrzu."
private const val AIR_FAIR = "Możesz się cieszyć swoimi ulubionymi zajęciami na wolnym powietrzu."

/**
 * Ostrzeżenie w danych przykładowych. Czasy liczone od obserwacji, więc w demo zawsze obowiązuje.
 *
 * @param texts treść w językach wystawcy — jak w prawdziwym serwisie (np. włoski i angielski)
 */
data class SampleAlert(
    val title: String,
    val severity: AlertSeverity,
    val issuer: String,
    val texts: List<AlertText>,
    val startHours: Long = -3,
    val endHours: Long = 18,
    val source: String = "EUMETNET - MeteoAlarm",
    val area: String? = null,
    val disclaimer: String? = SAMPLE_ALERT_DISCLAIMER,
) {
    fun toAlert(id: String, observedAt: OffsetDateTime) = WeatherAlert(
        id = id,
        title = title,
        severity = severity,
        start = observedAt.plusHours(startHours).truncatedTo(ChronoUnit.HOURS),
        end = observedAt.plusHours(endHours).truncatedTo(ChronoUnit.HOURS),
        issuer = issuer,
        source = source,
        area = area,
        texts = texts,
        disclaimer = disclaimer,
    )
}

/** Zastrzeżenie jak w serwisie, w danych przykładowych. */
const val SAMPLE_ALERT_DISCLAIMER =
    "Między tą aplikacją a serwisem meteoalarm.org mogą wystąpić opóźnienia. Najbardziej aktualne informacje " +
        "o ostrzeżeniach podaje meteoalarm.org."

/**
 * Wyraźna zmiana pogody w kolejnych dniach — do wzorników „Nadchodzące zmiany” w demo. Każda
 * metoda zwraca wartość dnia o numerze `index` (0 — dziś) albo `null`, gdy dzień zostaje bez zmian.
 */
enum class SampleTrend {
    COOLING,
    COOLING_WEEK,
    WARMING,
    HEAVY_RAIN,
    HEAVY_SNOW,
    FREEZING_RAIN,
    STORM,
    FOG,
    STRONG_WIND,

    /** Śnieg i wiatr w 3 dniach, a potem ochłodzenie w 7 dniach — zdanie z dwoma horyzontami. */
    SEVERAL,
    ;

    fun temperatureShift(index: Int): Double = when (this) {
        COOLING -> if (index >= 2) -9.0 else 0.0
        COOLING_WEEK, SEVERAL -> if (index >= 5) -10.0 else 0.0
        WARMING -> if (index >= 3) 9.0 else 0.0
        else -> 0.0
    }

    fun rain(index: Int): Double? = when {
        this == HEAVY_RAIN && index == 2 -> 24.0
        this == HEAVY_SNOW && index == 1 -> 12.0
        else -> null
    }

    fun snow(index: Int): Double? = when {
        this == HEAVY_SNOW && index == 1 -> 12.0
        this == SEVERAL && index == 3 -> 10.0
        else -> null
    }

    fun precipChance(index: Int): Int? = when {
        this == HEAVY_RAIN && index == 2 -> 85
        this == HEAVY_SNOW && index == 1 -> 85
        this == FREEZING_RAIN && index == 2 -> 80
        this == STORM && index == 2 -> 80
        this == SEVERAL && index == 3 -> 85
        else -> null
    }

    fun conditionKind(index: Int): WeatherCondition? = when {
        this == FREEZING_RAIN && index == 2 -> WeatherCondition.FREEZING_RAIN
        this == STORM && index == 2 -> WeatherCondition.THUNDERSTORM
        this == FOG && index == 2 -> WeatherCondition.FOG
        else -> null
    }

    fun thunderIndex(index: Int): Int? = if (this == STORM && index == 2) 2 else null

    fun visibility(index: Int): Double? = if (this == FOG && index == 2) 0.4 else null

    fun windSpeed(index: Int): Double? = when {
        this == STRONG_WIND && index == 2 -> 52.0
        this == SEVERAL && index == 2 -> 52.0
        else -> null
    }

    fun gust(index: Int): Double? = if (this == STRONG_WIND && index == 2) 78.0 else null
}

/**
 * Deterministyczna prognoza przykładowa o kształcie prawdziwej: obserwacja, 15 dni, 360 godzin,
 * 28 kwadransów, jakość powietrza oraz świt i zmierzch każdego dnia. Wartości zależą wyłącznie od [SampleProfile] i czasu obserwacji.
 */
object SampleForecasts {
    val DEFAULT_OBSERVED_AT: OffsetDateTime = OffsetDateTime.parse("2026-09-15T13:31:30+02:00")

    const val DAYS = 15
    const val HOURS = 360
    const val QUARTERS = 28
    private const val TWILIGHT_MINUTES = 31L

    fun forecast(
        observedAt: OffsetDateTime = DEFAULT_OBSERVED_AT,
        fetchedAt: Instant = observedAt.toInstant().plusSeconds(120),
        profile: SampleProfile = SampleProfile.DEFAULT,
    ): Forecast {
        val firstQuarter = nextQuarter(observedAt)
        val firstHour = observedAt.truncatedTo(ChronoUnit.HOURS).plusHours(1)
        val hours = List(HOURS) { hour(firstHour.plusHours(it.toLong()), profile, observedAt) }
        val quarters = List(QUARTERS) { index ->
            hour(firstQuarter.plusMinutes(15L * index), profile, observedAt).copy(
                granularity = Granularity.QUARTER,
                detailSource = if (index == 0) DetailSource.NEAREST_HOUR else DetailSource.HOUR,
                precipRate = 0.0,
                snowRate = 0.0,
            )
        }
        return Forecast(
            current = current(observedAt, profile),
            days = List(DAYS) { day(observedAt, it, profile) },
            hours = hours,
            quarters = quarters,
            freshness = Freshness(fetchedAt = fetchedAt, expiresAt = observedAt.toInstant().plusSeconds(600)),
            airQuality = profile.airQuality,
            twilights = List(DAYS) { twilight(observedAt.plusDays(it.toLong())) },
            alerts = profile.alerts.mapIndexed { index, alert -> alert.toAlert("sample-alert-$index", observedAt) },
        )
    }

    /** Prognoza „na teraz" dla miejsca z listy przykładowej — w jego strefie czasowej i z jego pogodą. */
    fun forLocation(location: Location, now: Instant): Forecast {
        val zone = location.timeZone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.of("Europe/Warsaw")
        val observedAt = now.atZone(zone).toOffsetDateTime().withNano(0)
        return forecast(observedAt = observedAt, fetchedAt = now, profile = profileFor(location))
    }

    fun profileFor(location: Location): SampleProfile = SampleScenes.profileFor(location.id) ?: when (location.id) {
        SampleLocations.augustow.id, SampleLocations.augustowLodzkie.id, SampleLocations.warszawa.id -> SampleProfile.CLOUDY
        SampleLocations.bialystok.id, SampleLocations.current.id, SampleLocations.bialaPodlaska.id -> SampleProfile.DRIZZLE
        SampleLocations.ojmiakon.id -> SampleProfile.FROST
        SampleLocations.wierchojansk.id -> SampleProfile.SNOW
        SampleLocations.alAin.id -> SampleProfile.DESERT
        SampleLocations.sanAntonio.id -> SampleProfile.HIGHLAND
        else -> SampleProfile.DEFAULT
    }

    private fun nextQuarter(time: OffsetDateTime): OffsetDateTime =
        time.truncatedTo(ChronoUnit.HOURS).plusMinutes(15L * (time.minute / 15 + 1))

    private fun isDay(time: OffsetDateTime) = time.hour in 6..17

    /** Temperatura z dobowym rytmem: najcieplej ok. 15:00, najchłodniej nad ranem. */
    private fun temperatureAt(time: OffsetDateTime, profile: SampleProfile): Double {
        val phase = (time.hour + time.minute / 60.0 - 9.0) / 24.0 * 2 * PI
        return (profile.temperature + profile.swing * sin(phase)).roundToInt().toDouble()
    }

    private fun sun(day: OffsetDateTime) = SunTimes(
        sunrise = day.truncatedTo(ChronoUnit.DAYS).plusHours(6).plusMinutes(57),
        sunset = day.truncatedTo(ChronoUnit.DAYS).plusHours(17).plusMinutes(28),
    )

    /** Świt pół godziny przed wschodem, zmierzch pół godziny po zachodzie. */
    private fun twilight(day: OffsetDateTime): Twilight {
        val sun = sun(day)
        return Twilight(
            date = day.toLocalDate(),
            dawn = sun.sunrise?.minusMinutes(TWILIGHT_MINUTES),
            dusk = sun.sunset?.plusMinutes(TWILIGHT_MINUTES),
        )
    }

    private fun wind(profile: SampleProfile, speed: Double = profile.windSpeed, gust: Double? = null) = Wind(
        speed = speed,
        gust = gust,
        directionCardinal = profile.windCardinal,
        directionDegrees = profile.windDegrees,
    )

    private fun current(observedAt: OffsetDateTime, profile: SampleProfile): CurrentConditions {
        val temperature = temperatureAt(observedAt, profile)
        val day = profile.fixedDayOrNight?.let { it == DayOrNight.DAY } ?: isDay(observedAt)
        return CurrentConditions(
            observedAt = observedAt,
            temperature = temperature,
            feelsLike = temperature - if (profile.windSpeed >= 10) 3 else 0,
            condition = profile.condition,
            conditionKind = if (day) profile.dayCondition else profile.nightCondition,
            dayOrNight = if (day) DayOrNight.DAY else DayOrNight.NIGHT,
            cloudCover = 48,
            cloudCoverPhrase = profile.condition,
            cloudCeiling = null,
            humidity = profile.humidity,
            dewPoint = profile.dewPoint,
            pressure = profile.pressure,
            pressureAltimeter = profile.pressure,
            pressureTrend = "Spada",
            pressureChange = -1.02,
            visibility = profile.visibility,
            uvIndex = if (day) profile.uvMax else 0,
            uvDescription = uvDescription(if (day) profile.uvMax else 0),
            wind = wind(profile),
            precip = Accumulation(0.0, 0.0, profile.dailyRain),
            snow = Accumulation(0.0, 0.0, profile.dailySnow),
            temperature24h = TemperatureRange24h(
                max = profile.temperature + profile.swing,
                min = profile.temperature - profile.swing,
                change = 0.0,
                maxSince7am = profile.temperature + profile.swing,
            ),
            heatIndex = temperature,
            windChill = temperature,
            qualifier = null,
            sun = sun(observedAt),
        )
    }

    private fun day(observedAt: OffsetDateTime, index: Int, profile: SampleProfile): DailyForecast {
        val date = observedAt.plusDays(index.toLong())
        val drift = (index % 5) - 1.0
        val shift = profile.trend?.temperatureShift(index) ?: 0.0
        val max = profile.temperature + profile.swing + drift + shift
        val min = profile.temperature - profile.swing + drift * 0.5 + shift
        // Po południu API nie podaje już pory dziennej ani prognozowanego maksimum bieżącej doby.
        val dayPartGone = index == 0 && observedAt.hour >= 15
        val partWind = wind(profile, speed = profile.trend?.windSpeed(index) ?: (profile.windSpeed + index % 4))
        val partChance = profile.trend?.precipChance(index)
        val trendCondition = profile.trend?.conditionKind(index)
        val thunderIndex = profile.trend?.thunderIndex(index)
        return DailyForecast(
            date = date.toLocalDate(),
            tempMax = if (dayPartGone) null else max,
            tempMin = min,
            calendarDayTempMax = max,
            calendarDayTempMin = min,
            precipChance = partChance ?: ((profile.precipChance + index * 5) % 100),
            precipAmount = profile.trend?.rain(index) ?: if (index % 3 == 1) profile.dailyRain + 1.4 else profile.dailyRain,
            snowAmount = profile.trend?.snow(index) ?: profile.dailySnow,
            wind = partWind,
            narrative = "${profile.condition}. Maks. temp. ${max.roundToInt()} °C, min. temp. ${min.roundToInt()} °C.",
            sun = sun(date),
            moon = Moon(
                moonrise = date.truncatedTo(ChronoUnit.DAYS).plusHours(11).plusMinutes(37),
                moonset = date.truncatedTo(ChronoUnit.DAYS).plusHours(19).plusMinutes(29),
                phase = "Księżyc w kształcie sierpu",
                phaseCode = "WXC",
                phaseDay = 4 + index,
            ),
            day = if (dayPartGone) {
                null
            } else {
                dayPart(
                    name = if (index == 0) "Dzisiaj" else "Dzień ${index + 1}",
                    kind = DayOrNight.DAY,
                    temperature = max,
                    profile = profile,
                    wind = partWind,
                    conditionKind = trendCondition,
                    precipChance = partChance,
                    thunderIndex = thunderIndex,
                )
            },
            night = dayPart(
                name = if (index == 0) "Dziś w nocy" else "Noc ${index + 1}",
                kind = DayOrNight.NIGHT,
                temperature = min,
                profile = profile,
                wind = partWind,
                conditionKind = trendCondition,
                precipChance = partChance,
                thunderIndex = thunderIndex,
            ),
        )
    }

    private fun dayPart(
        name: String,
        kind: DayOrNight,
        temperature: Double,
        profile: SampleProfile,
        wind: Wind,
        conditionKind: WeatherCondition? = null,
        precipChance: Int? = null,
        thunderIndex: Int? = null,
    ): DayPart {
        val day = kind == DayOrNight.DAY
        return DayPart(
            name = name,
            dayOrNight = kind,
            temperature = temperature,
            condition = profile.condition,
            conditionKind = conditionKind ?: if (day) profile.dayCondition else profile.nightCondition,
            narrative = "${profile.condition}. Wiatr ${profile.windCardinal} ${profile.windSpeed.roundToInt()} km/h.",
            precipChance = precipChance ?: profile.precipChance,
            precipType = profile.precipType,
            precipAmount = profile.dailyRain,
            snowAmount = profile.dailySnow,
            snowRange = "",
            humidity = if (day) profile.humidity else minOf(100, profile.humidity + 8),
            uvIndex = if (day) profile.uvMax else 0,
            uvDescription = uvDescription(if (day) profile.uvMax else 0),
            cloudCover = 40,
            thunderCategory = null,
            qualifier = null,
            wind = wind.copy(phrase = "Wiatr ${profile.windCardinal}."),
            heatIndex = temperature,
            windChill = temperature - 1,
            thunderIndex = thunderIndex,
        )
    }

    private fun hour(time: OffsetDateTime, profile: SampleProfile, observedAt: OffsetDateTime): HourlyEntry {
        val dayIndex = ChronoUnit.DAYS.between(observedAt.toLocalDate(), time.toLocalDate()).toInt()
        val day = isDay(time)
        val temperature = temperatureAt(time, profile)
        // Wiatr i opad falują w ciągu doby, żeby wykresy godzinowe nie były płaskie.
        val wave = sin((time.hour - 3) / 24.0 * 2 * PI)
        val speed = (profile.windSpeed + 3 * wave).coerceAtLeast(0.0).roundToInt().toDouble()
        val chance = (profile.precipChance + (15 * wave).roundToInt()).coerceIn(0, 100)
        val uv = if (day) (profile.uvMax * sin((time.hour - 6) / 12.0 * PI)).roundToInt().coerceAtLeast(0) else 0
        return HourlyEntry(
            time = time,
            granularity = Granularity.HOUR,
            detailSource = DetailSource.SELF,
            dayOrNight = if (day) DayOrNight.DAY else DayOrNight.NIGHT,
            temperature = temperature,
            feelsLike = temperature - if (speed >= 10) 3 else 0,
            condition = profile.condition,
            conditionKind = profile.trend?.conditionKind(dayIndex) ?: if (day) profile.dayCondition else profile.nightCondition,
            precipChance = profile.trend?.precipChance(dayIndex) ?: chance,
            precipType = profile.precipType,
            precipAmount = if (chance >= 50) 0.4 else 0.0,
            precipRate = null,
            snowAmount = if (profile.precipType == "snow" && chance >= 30) 0.1 else 0.0,
            snowRate = null,
            humidity = (profile.humidity - (6 * wave).roundToInt()).coerceIn(0, 100),
            dewPoint = profile.dewPoint,
            cloudCover = 42,
            pressure = profile.pressure + (2 * wave).roundToInt(),
            uvIndex = uv,
            uvDescription = uvDescription(uv),
            visibility = profile.trend?.visibility(dayIndex) ?: profile.visibility,
            wind = wind(profile, speed = speed, gust = profile.trend?.gust(dayIndex) ?: if (speed >= 26) speed + 12 else null),
        )
    }

    private fun uvDescription(index: Int): String = when {
        index <= 2 -> "Niski"
        index <= 5 -> "Średni"
        index <= 7 -> "Wysoki"
        index <= 10 -> "Bardzo wysoki"
        else -> "Ekstremalny"
    }
}
