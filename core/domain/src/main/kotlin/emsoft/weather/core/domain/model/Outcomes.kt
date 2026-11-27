package emsoft.weather.core.domain.model

/** Błąd źródła danych w postaci, którą UI może pokazać bez znajomości backendu. */
sealed interface WeatherError {
    /** Brak sieci, przekroczony czas, zerwane połączenie. */
    data object NoConnection : WeatherError

    data class Http(val code: Int) : WeatherError

    /** Klucz API odrzucony także po próbie odzyskania nowego. */
    data object ApiKeyRejected : WeatherError

    /** Wtyczka backendu wymaga konfiguracji (np. podania klucza API w Ustawieniach). */
    data object ConfigurationRequired : WeatherError

    /** Wybrany backend nie obsługuje tej lokalizacji (np. spoza jego katalogu miast lub regionu). */
    data object LocationNotSupported : WeatherError

    /** Odpowiedź w nieoczekiwanym formacie. */
    data class Malformed(val detail: String?) : WeatherError

    data class Unknown(val detail: String?) : WeatherError
}

enum class RefreshMode {
    /** Pobierz tylko to, co mogło się zmienić od poprzedniego razu. */
    AUTO,

    /** Pobierz komplet niezależnie od ważności cache. */
    FORCE,
}

/** Składnik prognozy pobierany osobnym żądaniem (informacja diagnostyczna). */
enum class ForecastPart { OBSERVATIONS, DAILY, HOURLY, QUARTER_HOURLY, AIR_QUALITY, ASTRONOMY, ALERTS }

sealed interface RefreshOutcome {
    /**
     * [fetched] puste i [fromNetwork] = `false` oznacza, że wszystko było aktualne i nie wykonano
     * żadnego żądania sieciowego.
     */
    data class Success(
        val fetched: Set<ForecastPart> = emptySet(),
        val fromNetwork: Boolean = fetched.isNotEmpty(),
    ) : RefreshOutcome

    /** [hasCachedData] — czy mimo błędu jest co pokazać z poprzedniego pobrania. */
    data class Failed(val error: WeatherError, val hasCachedData: Boolean) : RefreshOutcome

    /** Nie ma lokalizacji o podanym identyfikatorze (np. została usunięta). */
    data object NoLocation : RefreshOutcome
}

/** Wynik ustalania aktualnej lokalizacji z pozycji urządzenia. */
sealed interface CurrentLocationOutcome {
    /**
     * Pozycja ustalona. [approximate]: system podał tylko pozycję przybliżoną (użytkownik nie
     * przyznał dokładnej) — celowo przesuniętą o do ok. 2 km, więc prognoza może dotyczyć innego
     * punktu niż ten, w którym jest użytkownik.
     */
    data class Located(val location: Location, val approximate: Boolean = false) : CurrentLocationOutcome

    /** Użytkownik nie przyznał uprawnienia do lokalizacji. */
    data object PermissionMissing : CurrentLocationOutcome

    /** Lokalizacja w urządzeniu jest wyłączona albo nie udało się ustalić pozycji. */
    data object Unavailable : CurrentLocationOutcome

    /** Pozycja jest znana, ale nie udało się pobrać nazwy miejsca. */
    data class Failed(val error: WeatherError) : CurrentLocationOutcome
}

sealed interface SearchOutcome {
    data class Found(val locations: List<Location>) : SearchOutcome

    /** Aktywny backend nie udostępnia wyszukiwarki miejscowości. */
    data object Unsupported : SearchOutcome

    data class Failed(val error: WeatherError) : SearchOutcome
}
