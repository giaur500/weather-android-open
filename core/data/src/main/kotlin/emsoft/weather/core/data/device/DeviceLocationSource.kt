package emsoft.weather.core.data.device

/** Wynik odczytu pozycji z urządzenia. */
sealed interface DeviceFix {
    /**
     * Pozycja urządzenia. [precise] = `false`, gdy aplikacja ma tylko uprawnienie do pozycji
     * przybliżonej: system przesuwa ją wtedy celowo o do ok. 2 km (siatka z losowym przesunięciem).
     */
    data class Position(val latitude: Double, val longitude: Double, val precise: Boolean = true) : DeviceFix

    /** Aplikacja nie ma uprawnienia do lokalizacji. */
    data object PermissionMissing : DeviceFix

    /** Lokalizacja jest wyłączona albo urządzenie nie zna swojej pozycji. */
    data object Unavailable : DeviceFix
}

/**
 * Port na pozycję urządzenia. Moduł danych jest czystym Kotlinem — implementację na Androidzie
 * dostarcza :core:location, a testy i wariant demo używają atrap.
 */
interface DeviceLocationSource {
    suspend fun currentPosition(force: Boolean = false): DeviceFix

    /** Czy aplikacja ma uprawnienie do pozycji — bez jej ustalania. */
    fun hasPermission(): Boolean
}
