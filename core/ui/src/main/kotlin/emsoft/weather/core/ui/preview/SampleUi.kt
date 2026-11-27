package emsoft.weather.core.ui.preview

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.ui.format.Measure
import emsoft.weather.core.ui.model.AirQualityTileUi
import emsoft.weather.core.ui.model.DayUi
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.model.HumidityTileUi
import emsoft.weather.core.ui.model.MetricCaption
import emsoft.weather.core.ui.model.MetricDetailsUi
import emsoft.weather.core.ui.model.MetricExtraKind
import emsoft.weather.core.ui.model.MetricExtraUi
import emsoft.weather.core.ui.model.MetricHourUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.MetricSummaryUi
import emsoft.weather.core.ui.model.PrecipKind
import emsoft.weather.core.ui.model.PrecipTileUi
import emsoft.weather.core.ui.model.PressureTileUi
import emsoft.weather.core.ui.model.SunTileUi
import emsoft.weather.core.ui.model.TilesUi
import emsoft.weather.core.ui.model.UvTileUi
import emsoft.weather.core.ui.model.VisibilityTileUi
import emsoft.weather.core.ui.model.WindTileUi

/**
 * Gotowe modele prezentacji o treści z makiet — dla podglądów i testów ekranów, które nie
 * potrzebują do tego ani domeny, ani mapowania.
 */
object SampleUi {

    /** Pochmurna noc w Augustowie: `Teraz` i kolejne 24 godziny. */
    val nightHours: List<HourUi> = buildList {
        add(HourUi("now", "Teraz", "6°", WeatherGlyph.CLOUDY, "Pochmurno", "10%"))
        val chances = listOf(10, 10, 25, 35, 35, 35, 35, 45, 45, 40, 30, 20, 15, 15, 15, 10, 10, 10, 15, 15, 20, 20, 15, 10)
        chances.forEachIndexed { index, chance ->
            val hour = (22 + index) % 24
            add(
                HourUi(
                    id = "h$index",
                    time = "%02d:00".format(hour),
                    temperature = if (index in 9..16) "5°" else "6°",
                    glyph = if (chance >= 25) WeatherGlyph.DRIZZLE else WeatherGlyph.CLOUDY,
                    condition = if (chance >= 25) "Mżawka" else "Pochmurno",
                    precipChance = "$chance%",
                ),
            )
        }
    }

    /** Słoneczne popołudnie i bezchmurna noc w San Antonio de los Cobres. */
    val dayHours: List<HourUi> = buildList {
        add(HourUi("now", "Teraz", "17°", WeatherGlyph.PARTLY_CLOUDY_DAY, "Częściowe zachmurzenie", "5%"))
        val temperatures = listOf(17, 15, 13, 12, 9, 8, 7, 6, 6, 5, 5, 4, 4, 5, 8, 11, 14, 16, 18, 19, 19, 18, 17, 15)
        temperatures.forEachIndexed { index, temperature ->
            val hour = (18 + index) % 24
            val night = hour >= 20 || hour < 7
            add(
                HourUi(
                    id = "h$index",
                    time = "%02d:00".format(hour),
                    temperature = "$temperature°",
                    glyph = when {
                        !night -> WeatherGlyph.PARTLY_CLOUDY_DAY
                        index % 3 == 0 -> WeatherGlyph.PARTLY_CLOUDY_NIGHT
                        else -> WeatherGlyph.CLEAR_NIGHT
                    },
                    condition = if (night) "Bezchmurnie" else "Częściowe zachmurzenie",
                    precipChance = if (index == 0 || index == 3) "5%" else null,
                ),
            )
        }
    }

    /** Piętnaście dni od poniedziałku 16 listopada — tyle podaje serwis. */
    val days: List<DayUi> = listOf(
        day("2026-11-16", "6°", "0°", WeatherGlyph.CLOUDY, "Pochmurno", "10%", "Dziś", "16.11"),
        day("2026-11-17", "7°", "2°", WeatherGlyph.CLOUDY, "Pochmurno", "20%", "Wt.", "17.11"),
        day("2026-11-18", "8°", "4°", WeatherGlyph.CLOUDY, "Pochmurno", "45%", "Śr.", "18.11"),
        day("2026-11-19", "8°", "6°", WeatherGlyph.DRIZZLE, "Mżawka", "15%", "Czw.", "19.11"),
        day("2026-11-20", "6°", "2°", WeatherGlyph.MOSTLY_CLOUDY_DAY, "Duże zachmurzenie", "15%", "Pt.", "20.11"),
        day("2026-11-21", "4°", "2°", WeatherGlyph.CLOUDY, "Pochmurno", "15%", "Sob.", "21.11"),
        day("2026-11-22", "3°", "1°", WeatherGlyph.MOSTLY_CLOUDY_DAY, "Duże zachmurzenie", "15%", "Niedz.", "22.11"),
        day("2026-11-23", "3°", "0°", WeatherGlyph.MOSTLY_CLOUDY_DAY, "Duże zachmurzenie", "15%", "Pon.", "23.11"),
        day("2026-11-24", "2°", "-1°", WeatherGlyph.MOSTLY_CLOUDY_DAY, "Duże zachmurzenie", null, "Wt.", "24.11"),
        day("2026-11-25", "1°", "-2°", WeatherGlyph.CLOUDY, "Pochmurno", "10%", "Śr.", "25.11"),
        day("2026-11-26", "0°", "-3°", WeatherGlyph.SNOW, "Śnieg", "40%", "Czw.", "26.11"),
        day("2026-11-27", "-1°", "-4°", WeatherGlyph.SNOW, "Śnieg", "35%", "Pt.", "27.11"),
        day("2026-11-28", "0°", "-4°", WeatherGlyph.MOSTLY_CLOUDY_DAY, "Duże zachmurzenie", "20%", "Sob.", "28.11"),
        day("2026-11-29", "1°", "-3°", WeatherGlyph.PARTLY_CLOUDY_DAY, "Częściowe zachmurzenie", "10%", "Niedz.", "29.11"),
        day("2026-11-30", "2°", "-2°", WeatherGlyph.CLOUDY, "Pochmurno", "15%", "Pon.", "30.11"),
    )

    /** Kafelki nocnego ekranu szczegółów (Augustów na makiecie). */
    val nightTiles = TilesUi(
        precipitation = PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW),
        wind = WindTileUi(Measure("14", "km/godz."), from = "płd.", arrowRotation = 0f),
        sun = SunTileUi(sunrise = "06:57", sunset = "15:28", progress = null),
        uv = UvTileUi(index = "0", description = "Niski", level = 0),
        airQuality = AirQualityTileUi(caption = "Przeciętna", position = 1.5f / 6),
        visibility = VisibilityTileUi(Measure("16", "km")),
        humidity = HumidityTileUi(percent = "88%", fraction = 0.88f, dewPoint = "4°"),
        pressure = PressureTileUi(Measure("1002", "hPa"), fraction = 0.52f),
    )

    /** Kafelki dziennego ekranu szczegółów (San Antonio de los Cobres na makiecie). */
    val dayTiles = TilesUi(
        precipitation = PrecipTileUi(Measure("1,3", "mm"), PrecipKind.RAIN),
        wind = WindTileUi(Measure("26", "km/godz."), from = "zach.", arrowRotation = 90f),
        sun = SunTileUi(sunrise = "06:31", sunset = "19:49", progress = 0.82f),
        uv = UvTileUi(index = "2", description = "Niski", level = 0),
        visibility = VisibilityTileUi(Measure("16", "km")),
        humidity = HumidityTileUi(percent = "11%", fraction = 0.11f, dewPoint = "-13°"),
        pressure = PressureTileUi(Measure("1007", "hPa"), fraction = 0.57f),
    )

    /** Kafelki wybranego dnia na ekranie prognozy wielodniowej. */
    val selectedDayTiles = TilesUi(
        precipitation = PrecipTileUi(Measure("<0,1", "cm"), PrecipKind.SNOW),
        wind = WindTileUi(Measure("16", "km/godz."), from = "zach.", arrowRotation = 90f),
        sun = SunTileUi(sunrise = "07:04", sunset = "15:23", progress = null),
        uv = UvTileUi(index = "0", description = "Niski", level = 0),
        humidity = HumidityTileUi(percent = "85%", fraction = 0.85f, dewPoint = null),
    )

    /** Wiatr dziś, jak na makiecie: `Teraz` i godziny, strzałka przy najsilniejszym wietrze, poryw. */
    val windDetails: MetricDetailsUi = run {
        val speeds = listOf(11, 11, 11, 11, 13, 13, 13, 13, 13, 16, 14, 12)
        val directions = listOf("płd.-wsch.", "płd.", "płd.", "płd.-wsch.", "płd.", "płd.", "płd.", "płd.", "płd.-zach.", "płd.-zach.")
        MetricDetailsUi(
            kind = MetricKind.WIND,
            summary = MetricSummaryUi(
                caption = MetricCaption.TODAY_HIGHEST,
                date = null,
                value = Measure("16", "km/godz."),
                extras = listOf(MetricExtraUi(MetricExtraKind.GUSTS_UP_TO, "29 km/godz.")),
            ),
            hours = speeds.mapIndexed { index, speed ->
                MetricHourUi(
                    id = "w$index",
                    time = if (index == 0) "Teraz" else "%02d:00".format(8 + index),
                    value = speed.toString(),
                    label = directions.getOrElse(index) { "zach." },
                    level = (speed - 11) / 5f,
                    arrowRotation = if (speed == 16) 45f else null,
                    secondary = if (speed == 16) "29" else null,
                )
            },
        )
    }

    /** Opady dziś: suma doby, opad z ostatniej doby, kolumny z ikoną i szansą. */
    val precipitationDetails: MetricDetailsUi = run {
        val chances = listOf(10, 10, 20, 10, 35, 20, 35, 35, 35, 25, 20, 10)
        MetricDetailsUi(
            kind = MetricKind.PRECIPITATION,
            summary = MetricSummaryUi(
                caption = MetricCaption.TODAY_TOTAL,
                date = null,
                value = Measure("<0,1", "cm"),
                extras = listOf(MetricExtraUi(MetricExtraKind.PRECIP_LAST_24H, "0,3 mm")),
            ),
            hours = chances.mapIndexed { index, chance ->
                MetricHourUi(
                    id = "p$index",
                    time = if (index == 0) "Teraz" else "%02d:00".format(8 + index),
                    value = if (chance >= 35) "0,2" else "<0,1",
                    label = "$chance%",
                    level = if (chance >= 35) 1f else 0.2f,
                    glyph = if (chance >= 20) WeatherGlyph.RAIN else WeatherGlyph.CLOUDY,
                )
            },
        )
    }

    /** Widoczność: warunki bieżące, godziny w osobnej karcie. */
    val visibilityDetails: MetricDetailsUi = MetricDetailsUi(
        kind = MetricKind.VISIBILITY,
        summary = MetricSummaryUi(MetricCaption.CURRENT, date = null, value = Measure("8", "km"), fraction = 0.5f),
        hours = listOf(8, 9, 12, 16, 16, 16).mapIndexed { index, km ->
            MetricHourUi(
                id = "v$index",
                time = if (index == 0) "Teraz" else "%02d:00".format(8 + index),
                value = km.toString(),
                level = (km - 8) / 8f,
            )
        },
    )

    private fun day(
        id: String,
        high: String,
        low: String,
        glyph: WeatherGlyph,
        condition: String,
        chance: String?,
        name: String,
        date: String,
    ) = DayUi(id, high, low, glyph, condition, chance, name, date)
}
