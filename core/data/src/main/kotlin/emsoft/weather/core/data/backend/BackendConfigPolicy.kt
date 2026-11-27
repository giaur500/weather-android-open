package emsoft.weather.core.data.backend

/**
 * Globalna polityka edycji konfiguracji wtyczek backendu na poziomie wariantu aplikacji.
 * Gdy [allowUserEdit] jest `false`, aplikacja ukrywa status konfiguracji oraz przycisk „Konfiguruj”
 * dla wszystkich wtyczek i ignoruje nadpisania użytkownika z magazynu konfiguracji.
 */
data class BackendConfigPolicy(
    val allowUserEdit: Boolean = true,
)
