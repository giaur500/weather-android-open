package emsoft.weather.feature.airquality.ui

import emsoft.weather.core.ui.model.AirQualityDetailsUi
import emsoft.weather.core.ui.model.AirQualityGroup
import emsoft.weather.core.ui.model.AirQualityMessageUi
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.feature.airquality.presentation.AirQualityUiState

/** Przykładowe stany ekranu jakości powietrza — wspólne dla podglądów i testów. */
internal object AirQualitySampleStates {
    /** Jak Al Ain 19.11.2026: poziom 4 z 6, różne opisy dla obu grup. */
    val poor = AirQualityUiState.Content(
        isNight = false,
        details = AirQualityDetailsUi(
            headline = "Zła jakość powietrza",
            position = 3.5f / 6,
            primaryPollutant = "PM2,5",
            messages = listOf(
                AirQualityMessageUi(
                    AirQualityGroup.GENERAL,
                    "postaraj się ograniczyć intensywną aktywność na wolnym powietrzu, jeżeli odczuwasz objawy, " +
                        "takie jak podrażnienie oczu, kaszel czy ból gardła.",
                ),
                AirQualityMessageUi(
                    AirQualityGroup.SENSITIVE,
                    "postaraj się ograniczyć aktywność fizyczną (szczególnie na wolnym powietrzu), zwłaszcza w razie " +
                        "wystąpienia objawów.",
                ),
            ),
        ),
        isRefreshing = false,
    )

    /** Dobra jakość — jeden opis dla wszystkich, nocą. */
    val good = AirQualityUiState.Content(
        isNight = true,
        details = AirQualityDetailsUi(
            headline = "Dobra jakość powietrza",
            position = 0.5f / 6,
            primaryPollutant = "O3",
            messages = listOf(
                AirQualityMessageUi(null, "Jakość powietrza jest dobra. Możesz się cieszyć swoimi ulubionymi zajęciami na wolnym powietrzu."),
            ),
        ),
        isRefreshing = false,
    )

    val noData = AirQualityUiState.Content(isNight = false, details = null, isRefreshing = false)
    val loading = AirQualityUiState.Loading(isNight = false)
    val missing = AirQualityUiState.Missing()
    val error = AirQualityUiState.Error(ErrorKind.NO_CONNECTION, isRefreshing = false)
}
