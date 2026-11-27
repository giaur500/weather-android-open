package emsoft.weather.feature.sun.ui

import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.SunDetailsUi
import emsoft.weather.feature.sun.presentation.SunUiState

/** Przykładowe stany ekranu z makiety — wspólne dla podglądów i testów ekranu. */
internal object SunSampleStates {
    /** Noc: pory dnia bieżącego z południem słonecznym i długością dnia i nocy, słońce pod horyzontem. */
    val night = SunUiState.Content(
        isNight = true,
        date = null,
        sun = SunDetailsUi(
            dawn = "06:39",
            sunrise = "07:10",
            sunset = "16:47",
            dusk = "17:18",
            position = 0.87f,
            elevation = "-23°",
            belowHorizon = true,
            solarNoon = "11:58",
            solarNoonElevation = "16°",
            dayLength = "9 godz. 37 min",
            nightLength = "14 godz. 25 min",
        ),
        isRefreshing = false,
    )

    /** Dzień: słońce w drodze między wschodem a zachodem, z kątem nad horyzontem. */
    val day = night.copy(isNight = false, sun = night.sun?.copy(position = 0.425f, elevation = "13°", belowHorizon = false))

    /** Dzień blisko południa słonecznego — etykieta kąta maksimum znika, żeby nie kolidować ze znacznikiem. */
    val nearNoon = night.copy(isNight = false, sun = night.sun?.copy(position = 0.49f, elevation = "16°", belowHorizon = false))

    /** Inny dzień niż bieżący — nagłówek podaje datę, znacznika słońca nie ma, zostaje kąt zenitu. */
    val otherDay = night.copy(
        date = "20 listopada",
        sun = night.sun?.copy(position = null, elevation = null, belowHorizon = false),
    )

    /** Dane astronomiczne jeszcze się nie pobrały: znamy wschód i zachód (i wyliczone południe). */
    val withoutTwilight = night.copy(sun = night.sun?.copy(dawn = null, dusk = null))

    /** Noc polarna: słońce nie wschodzi, ale świt i zmierzch są. */
    val polarNight = night.copy(sun = SunDetailsUi(dawn = "09:25", sunrise = null, sunset = null, dusk = "13:55", position = null))

    val noData = night.copy(sun = null)

    val staleData = night.copy(refreshError = ErrorKind.NO_CONNECTION)

    val loading = SunUiState.Loading(isNight = true)

    val error = SunUiState.Error(ErrorKind.SERVER, isRefreshing = false)

    val missing = SunUiState.Missing()
}
