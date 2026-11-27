package emsoft.weather.feature.daily.ui

import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.ui.model.ErrorKind
import emsoft.weather.core.ui.model.HourUi
import emsoft.weather.core.ui.preview.SampleUi
import emsoft.weather.feature.daily.presentation.DailyUiState
import emsoft.weather.feature.daily.presentation.SelectedDayUi

/** Przykładowe stany ekranu z makiety — wspólne dla podglądów i testów ekranu. */
internal object DailySampleStates {
    /** Godziny piątku 20 listopada, od północy. */
    private val fridayHours: List<HourUi> = List(24) { hour ->
        HourUi(
            id = "f$hour",
            time = "%02d:00".format(hour),
            temperature = if (hour in 11..13) "6°" else "5°",
            glyph = if (hour in 12..15) WeatherGlyph.MOSTLY_CLOUDY_DAY else WeatherGlyph.CLOUDY,
            condition = if (hour in 12..15) "Duże zachmurzenie" else "Pochmurno",
            precipChance = if (hour >= 14) "10%" else "15%",
        )
    }

    /** Augustów nocą, zaznaczony piątek 20 listopada. */
    val friday = DailyUiState.Content(
        locationName = "Augustów",
        asOf = "21:20",
        isNight = true,
        days = SampleUi.days,
        selected = SelectedDayUi(
            id = "2026-11-20",
            date = "20 listopada",
            high = "6°",
            low = "2°",
            glyph = WeatherGlyph.MOSTLY_CLOUDY_DAY,
            condition = "Duże zachmurzenie",
            hours = fridayHours,
            hoursStartIndex = 6,
            tiles = SampleUi.selectedDayTiles,
        ),
        isRefreshing = false,
    )

    /** Ten sam ekran w dzień, zaznaczony dzień bieżący. */
    val today = friday.copy(
        isNight = false,
        selected = friday.selected.copy(
            id = "2026-11-16",
            date = "16 listopada",
            high = "6°",
            low = "0°",
            glyph = WeatherGlyph.CLOUDY,
            condition = "Pochmurno",
            hours = SampleUi.nightHours,
            hoursStartIndex = 0,
        ),
    )

    /** Dzień, do którego prognoza godzinowa nie sięga: zostaje to, co podaje prognoza dzienna. */
    val withoutHours = friday.copy(
        selected = friday.selected.copy(
            id = "2026-11-30",
            date = "30 listopada",
            high = "2°",
            low = "-2°",
            glyph = WeatherGlyph.CLOUDY,
            condition = "Pochmurno",
            hours = emptyList(),
            hoursStartIndex = 0,
        ),
    )

    val staleData = friday.copy(refreshError = ErrorKind.SERVER)

    val loading = DailyUiState.Loading(isNight = true)

    val error = DailyUiState.Error(ErrorKind.NO_CONNECTION, isRefreshing = false, isNight = true)

    val missing = DailyUiState.Missing()
}
