package emsoft.weather.feature.forecast.ui

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.designsystem.theme.AlertLevel
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.TrendsUi
import emsoft.weather.core.ui.preview.SampleUi
import emsoft.weather.feature.forecast.presentation.ForecastUiState
import emsoft.weather.feature.forecast.presentation.MapPreviewUi
import emsoft.weather.feature.forecast.presentation.NowUi
import emsoft.weather.feature.forecast.presentation.SaveUi

/** Przykładowe stany ekranu z makiet — wspólne dla podglądów i testów ekranu. */
internal object ForecastSampleStates {
    /** Pochmurna noc w Augustowie. */
    val night = ForecastUiState.Content(
        locationName = "Augustów",
        asOf = "21:20",
        isNight = true,
        sky = SkyScene.CLOUDY,
        now = NowUi(
            condition = "Pochmurno",
            glyph = WeatherGlyph.CLOUDY,
            temperature = "6°",
            feelsLike = "3°",
            high = "6°",
            low = "0°",
        ),
        hours = SampleUi.nightHours,
        days = SampleUi.days,
        tiles = SampleUi.nightTiles,
        mapPreview = MapPreviewUi(geocode = Geocode(53.843, 22.982)),
        sourceName = "Demo",
        sourceUrl = "https://weather.example/today/53.843,22.982",
        isRefreshing = false,
    )

    /** Słoneczne popołudnie w San Antonio de los Cobres. */
    val day = ForecastUiState.Content(
        locationName = "San Antonio de los Cobres",
        asOf = "21:19",
        isNight = false,
        sky = SkyScene.PARTLY_CLOUDY,
        now = NowUi(
            condition = "Częściowe zachmurzenie",
            glyph = WeatherGlyph.PARTLY_CLOUDY_DAY,
            temperature = "17°",
            feelsLike = "16°",
            high = "19°",
            low = "4°",
        ),
        hours = SampleUi.dayHours,
        days = SampleUi.days,
        tiles = SampleUi.dayTiles,
        mapPreview = MapPreviewUi(geocode = Geocode(-24.220, -66.320)),
        sourceName = "Demo",
        sourceUrl = "https://weather.example/today/-24.220,-66.320",
        isRefreshing = false,
    )

    /** Deszczowy dzień: spadające krople i ikona z konturem w kolorze tekstu nagłówka. */
    val rainyDay = day.copy(
        locationName = "Kolnica",
        sky = SkyScene.RAIN,
        now = day.now.copy(
            condition = "Przelotny deszcz", glyph = WeatherGlyph.RAIN,
            temperature = "7°", feelsLike = "4°", high = "7°", low = "1°",
        ),
    )

    /** Śnieżna noc: opadające płatki. */
    val snowyNight = night.copy(
        locationName = "Wierchojańsk",
        sky = SkyScene.SNOW,
        now = night.now.copy(
            condition = "Śnieg", glyph = WeatherGlyph.SNOW,
            temperature = "-31°", feelsLike = "-38°", high = "-29°", low = "-34°",
        ),
    )

    /** Dane z listy już są, prognoza godzinowa jeszcze się pobiera. */
    val summaryOnly = night.copy(hours = emptyList(), isRefreshing = true)

    val staleData = night.copy(refreshError = ErrorKind.NO_CONNECTION)

    /** Wynik wyszukiwania otwarty bez zapisania — w pasku tytułu „Zapisz" (długa nazwa się skraca). */
    val saveOffered = day.copy(save = SaveUi.OFFERED)

    private val windAlert = AlertUi(
        id = "wiatr",
        level = AlertLevel.ORANGE,
        title = "Ostrzeżenie przed silnym wiatrem",
        from = "czw., 19 lis, 02:00",
        to = "czw., 19 lis, 23:59",
        description = "Strong winds expected along the coasts and on the islands, with gusts up to 90 km/h. " +
            "Rough seas and storm surges are possible on exposed shores.",
        instruction = "BE PREPARED. Take precautions and keep up to date with the latest weather forecast.",
        issuer = "Servizio Meteorologico - Italy",
        source = "EUMETNET - MeteoAlarm",
        sourceUrl = "https://meteoalarm.org",
    )

    /** Jak na makiecie San Giovanni Valdarno: trzy ostrzeżenia w jednej karcie i nadchodzące zmiany. */
    val alerts = night.copy(
        locationName = "San Giovanni Valdarno",
        alerts = listOf(
            windAlert,
            windAlert.copy(id = "burza", level = AlertLevel.YELLOW, title = "Ostrzeżenie przed umiarkowaną burzą z piorunami", to = "czw., 19 lis, 19:59"),
            windAlert.copy(id = "deszcz", level = AlertLevel.YELLOW, title = "Ostrzeżenie przed umiarkowanym deszczem", to = "czw., 19 lis, 19:59"),
        ),
        trends = TrendsUi(
            "W kolejnych 3 dniach wystąpią znaczne opady deszczu, a w kolejnych 7 dniach nastąpi ochłodzenie.",
            "2026-11-20",
        ),
    )

    /** Jedno ostrzeżenie — karta bez pagera, w dzień. */
    val oneAlert = day.copy(alerts = listOf(windAlert.copy(level = AlertLevel.RED)))

    /** Po naciśnięciu „Zapisz" — znaczek „✓ Zapisano". */
    val saved = saveOffered.copy(save = SaveUi.SAVED)

    val loading = ForecastUiState.Loading(isNight = true, locationName = "Augustów")

    val error = ForecastUiState.Error(
        locationName = "Augustów",
        error = ErrorKind.NO_CONNECTION,
        isRefreshing = false,
        isNight = true,
    )

    val missing = ForecastUiState.Missing()
}
