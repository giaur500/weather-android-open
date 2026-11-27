package emsoft.weather.core.data.fake

import emsoft.weather.core.domain.model.AlertSeverity
import emsoft.weather.core.domain.model.AlertText
import emsoft.weather.core.domain.model.DayOrNight
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.WeatherCondition

/**
 * Wzorniki tła nieba w wariancie demo: każda scena (bezchmurnie, częściowe zachmurzenie,
 * pochmurno, mgła, deszcz, śnieg, burza) w dzień i w nocy — o stałej porze, niezależnie od
 * godziny. Na liście leżą za zwykłymi miejscami, żeby całość animacji ocenić naraz.
 *
 * Miejsca mają współrzędne i strefę Augustowa (ekrany słońca i miar mają sensowne dane), ale
 * nie odwołują się do [SampleLocations] — ta lista sięga tutaj, więc odwrotne odwołanie
 * zapętliłoby inicjalizację obiektów.
 */
object SampleScenes {

    /** Jeden przypadek: miejsce na liście i pogoda, którą pokazuje. */
    class Pattern(val location: Location, val profile: SampleProfile)

    /** W kolejności scen, dla każdej najpierw dzień, potem noc. */
    val all: List<Pattern> = listOf(
        scene("clear", "Bezchmurnie", SampleProfile.DESERT, WeatherCondition.CLEAR_DAY, WeatherCondition.CLEAR_NIGHT),
        scene("partly", "Częściowe zachmurzenie", SampleProfile.DEFAULT, WeatherCondition.PARTLY_CLOUDY_DAY, WeatherCondition.PARTLY_CLOUDY_NIGHT),
        scene("cloudy", "Pochmurno", SampleProfile.CLOUDY, WeatherCondition.CLOUDY, WeatherCondition.CLOUDY),
        scene(
            "fog", "Mgła", SampleProfile.CLOUDY.copy(humidity = 98, visibility = 0.4, windSpeed = 3.0),
            WeatherCondition.FOG, WeatherCondition.FOG,
        ),
        scene(
            "rain", "Deszcz", SampleProfile.DRIZZLE.copy(precipChance = 90, dailyRain = 8.0),
            WeatherCondition.RAIN, WeatherCondition.RAIN,
        ),
        scene("snow", "Śnieg", SampleProfile.SNOW, WeatherCondition.SNOW, WeatherCondition.SNOW),
        scene(
            "storm", "Burza", SampleProfile.DRIZZLE.copy(precipChance = 95, dailyRain = 18.0, windSpeed = 30.0),
            WeatherCondition.THUNDERSTORM_DAY, WeatherCondition.THUNDERSTORM_NIGHT,
        ),
    ).flatten()

    /**
     * Wzorniki ostrzeżeń (każdy stopień, kilka naraz w dzień i w nocy, treść tylko po włosku
     * i angielsku) i nadchodzących zmian (każdy rodzaj osobno i kilka naraz). Leżą za scenami nieba.
     */
    val extras: List<Pattern> = listOf(
        extra("alert-yellow", "Ostrzeżenie — żółte", SampleProfile.CLOUDY.copy(alerts = listOf(SampleAlerts.yellowWind))),
        extra("alert-orange", "Ostrzeżenie — pomarańczowe", SampleProfile.DEFAULT.copy(alerts = listOf(SampleAlerts.orangeWind))),
        extra("alert-red", "Ostrzeżenie — czerwone", SampleProfile.DRIZZLE.copy(alerts = listOf(SampleAlerts.redRain))),
        extra("alerts-three", "Trzy ostrzeżenia", SampleProfile.DEFAULT.copy(alerts = SampleAlerts.tuscany)),
        extra("alerts-three-night", "Trzy ostrzeżenia — noc", SampleProfile.DEFAULT.copy(alerts = SampleAlerts.tuscany), DayOrNight.NIGHT),
        extra("trend-cooling", "Zmiana — ochłodzenie (3 dni)", SampleProfile.DEFAULT.copy(trend = SampleTrend.COOLING)),
        extra("trend-cooling-week", "Zmiana — ochłodzenie (7 dni)", SampleProfile.DEFAULT.copy(trend = SampleTrend.COOLING_WEEK)),
        extra("trend-warming", "Zmiana — ocieplenie", SampleProfile.DEFAULT.copy(trend = SampleTrend.WARMING)),
        extra("trend-rain", "Zmiana — ulewa", SampleProfile.DEFAULT.copy(trend = SampleTrend.HEAVY_RAIN)),
        extra("trend-snow", "Zmiana — śnieg", SampleProfile.CLOUDY.copy(trend = SampleTrend.HEAVY_SNOW, dailySnow = 0.0)),
        extra("trend-freezing-rain", "Zmiana — marznący deszcz", SampleProfile.CLOUDY.copy(trend = SampleTrend.FREEZING_RAIN, dailySnow = 0.0)),
        extra("trend-storm", "Zmiana — burze", SampleProfile.DEFAULT.copy(trend = SampleTrend.STORM)),
        extra("trend-fog", "Zmiana — mgły", SampleProfile.CLOUDY.copy(trend = SampleTrend.FOG, dailySnow = 0.0)),
        extra("trend-wind", "Zmiana — wiatr", SampleProfile.DEFAULT.copy(trend = SampleTrend.STRONG_WIND)),
        extra("trend-several", "Zmiana — kilka naraz", SampleProfile.CLOUDY.copy(trend = SampleTrend.SEVERAL, dailySnow = 0.0)),
    )

    val locations: List<Location> = (all + extras).map { it.location }

    private val profiles: Map<LocationId, SampleProfile> = (all + extras).associate { it.location.id to it.profile }

    /** Pogoda wzornika; `null`, gdy to zwykłe miejsce. */
    fun profileFor(id: LocationId): SampleProfile? = profiles[id]

    private fun scene(
        key: String,
        label: String,
        base: SampleProfile,
        dayCondition: WeatherCondition,
        nightCondition: WeatherCondition,
    ): List<Pattern> =
        listOf(DayOrNight.DAY to "dzień", DayOrNight.NIGHT to "noc").map { (part, partLabel) ->
            val partKey = if (part == DayOrNight.DAY) "dzien" else "noc"
            Pattern(
                location = location("demo-scene-$key-$partKey", "$label — $partLabel", "Wzornik tła nieba"),
                profile = base.copy(
                    dayCondition = dayCondition,
                    nightCondition = nightCondition,
                    condition = label,
                    fixedDayOrNight = part,
                ),
            )
        }

    private fun extra(key: String, name: String, profile: SampleProfile, part: DayOrNight = DayOrNight.DAY) =
        Pattern(location("demo-$key", name, "Wzornik ostrzeżeń i zmian"), profile.copy(fixedDayOrNight = part))

    /** Miejsce wzornika — ze współrzędnymi i strefą Augustowa. */
    private fun location(id: String, name: String, kind: String) = Location(
        id = LocationId(id),
        name = name,
        geocode = Geocode(53.843, 22.982),
        address = "$kind · Augustów, województwo podlaskie, Polska",
        adminDistrict = "województwo podlaskie",
        country = "Polska",
        countryCode = "PL",
        timeZone = "Europe/Warsaw",
    )
}

/** Ostrzeżenia wzorników testowych — na wzór komunikatów MeteoAlarm. */
object SampleAlerts {
    private const val POLAND_MET = "National Meteorological Service - Poland"
    private const val ITALY = "Servizio Meteorologico - Italy"

    /** Żółte, treść po polsku i angielsku — telefon po polsku pokaże polską. */
    val yellowWind = SampleAlert(
        title = "Ostrzeżenie przed umiarkowanym wiatrem",
        severity = AlertSeverity.MODERATE,
        issuer = POLAND_MET,
        area = "województwo podlaskie",
        texts = listOf(
            AlertText(
                "pl-PL",
                "Prognozowany jest wiatr o średniej prędkości od 30 km/h do 40 km/h, w porywach do 75 km/h, " +
                    "z kierunków zachodnich.",
                "Zabezpiecz luźne przedmioty na zewnątrz i unikaj przebywania pod drzewami.",
            ),
            AlertText("en-GB", "Westerly wind 30 to 40 km/h, gusts up to 75 km/h.", "Secure loose objects outdoors and keep away from trees."),
        ),
    )

    /** Pomarańczowe, treść tylko po angielsku i włosku — telefon po polsku pokaże angielską. */
    val orangeWind = SampleAlert(
        title = "Ostrzeżenie przed silnym wiatrem",
        severity = AlertSeverity.SEVERE,
        issuer = ITALY,
        area = "Toscana",
        texts = listOf(
            AlertText(
                "en-GB",
                "Strong winds expected along the coasts and on the islands, with gusts up to 90 km/h. Rough seas " +
                    "and storm surges are possible on exposed shores. Ferry connections may be delayed or cancelled.",
                "BE PREPARED. Take precautions and keep up to date with the latest weather forecast.",
            ),
            AlertText(
                "it-IT",
                "Previsti venti forti lungo le coste e sulle isole, con raffiche fino a 90 km/h. Possibili mareggiate " +
                    "sui litorali esposti.",
                "ESSERE PREPARATI. Prendere le dovute precauzioni e tenersi aggiornati sulle previsioni.",
            ),
        ),
    )

    /** Czerwone — najwyższy stopień. */
    val redRain = SampleAlert(
        title = "Ostrzeżenie przed ekstremalnymi opadami deszczu",
        severity = AlertSeverity.EXTREME,
        issuer = POLAND_MET,
        area = "województwo małopolskie",
        startHours = -6,
        endHours = 30,
        texts = listOf(
            AlertText(
                "pl-PL",
                "Prognozowane są opady deszczu o natężeniu silnym, miejscami do 100 mm w ciągu doby. " +
                    "Możliwe podtopienia i gwałtowne wezbrania rzek.",
                "Nie zbliżaj się do brzegów rzek i nie wjeżdżaj na zalane drogi. Śledź komunikaty służb.",
            ),
            AlertText("en-GB", "Heavy rain, locally up to 100 mm within 24 hours.", "Keep away from river banks."),
        ),
    )

    /** Trzy naraz, jak w Toskanii 19.11.2026: wiatr (pomarańczowe), burza i deszcz (żółte). */
    val tuscany = listOf(
        orangeWind,
        SampleAlert(
            title = "Ostrzeżenie przed umiarkowaną burzą z piorunami",
            severity = AlertSeverity.MODERATE,
            issuer = ITALY,
            area = "Toscana",
            endHours = 10,
            texts = listOf(
                AlertText("en-GB", "Moderate thunderstorms expected, locally with hail.", "BE AWARE. Stay informed."),
                AlertText("it-IT", "Previsti temporali moderati, localmente con grandine.", "ESSERE CONSAPEVOLI."),
            ),
        ),
        SampleAlert(
            title = "Ostrzeżenie przed umiarkowanym deszczem",
            severity = AlertSeverity.MODERATE,
            issuer = ITALY,
            area = "Toscana",
            endHours = 10,
            texts = listOf(
                AlertText("en-GB", "Moderate rain expected, locally persistent.", "BE AWARE. Stay informed."),
                AlertText("it-IT", "Previste piogge moderate, localmente persistenti.", "ESSERE CONSAPEVOLI."),
            ),
        ),
    )
}
