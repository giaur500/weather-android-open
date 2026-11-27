package emsoft.weather.core.ui.model

import emsoft.weather.core.domain.model.WeatherError

/** Rodzaj błędu źródła danych w postaci wystarczającej do wyboru komunikatu. */
enum class ErrorKind {
    NO_CONNECTION,
    SERVER,
    API_KEY_REJECTED,
    CONFIGURATION_REQUIRED,
    LOCATION_NOT_SUPPORTED,
    MALFORMED,
    UNKNOWN,
}

fun WeatherError.toErrorKind(): ErrorKind = when (this) {
    WeatherError.NoConnection -> ErrorKind.NO_CONNECTION
    is WeatherError.Http -> ErrorKind.SERVER
    WeatherError.ApiKeyRejected -> ErrorKind.API_KEY_REJECTED
    WeatherError.ConfigurationRequired -> ErrorKind.CONFIGURATION_REQUIRED
    WeatherError.LocationNotSupported -> ErrorKind.LOCATION_NOT_SUPPORTED
    is WeatherError.Malformed -> ErrorKind.MALFORMED
    is WeatherError.Unknown -> ErrorKind.UNKNOWN
}
