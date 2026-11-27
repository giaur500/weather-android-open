package emsoft.weather.core.domain.usecase

import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import emsoft.weather.core.domain.repository.LanguageProvider
import javax.inject.Inject

/** Jedno miejsce, w którym ustawienia użytkownika zamieniają się w zapytanie o prognozę. */
class ForecastQueryFactory @Inject constructor(
    private val languageProvider: LanguageProvider,
) {
    fun create(
        location: Location,
        settings: UserSettings,
        scope: ForecastScope = ForecastScope.FULL,
    ): ForecastQuery = create(location, settings.hourlyRange, scope)

    fun create(
        location: Location,
        hourlyRange: HourlyRange,
        scope: ForecastScope = ForecastScope.FULL,
    ): ForecastQuery = ForecastQuery(
        location = location,
        languageTag = languageTag(),
        hourlyRange = hourlyRange,
        // Kwadranse zasilają kartę godzinową szczegółów; skrótowi listy nie są potrzebne.
        includeQuarters = scope == ForecastScope.FULL,
        scope = scope,
    )

    /** Język danych z API: zawsze język systemu (sprowadzony do obsługiwanego przez serwis). */
    fun languageTag(): String = languageProvider.systemLanguageTag()
}
