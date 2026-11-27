package emsoft.weather.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import emsoft.weather.core.data.device.DeviceFix
import emsoft.weather.core.data.device.DeviceLocationSource
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pozycja z platformowego [LocationManager]. Pytamy o bieżącą pozycję wszystkich włączonych
 * dostawców naraz i bierzemy pierwszą odpowiedź — który z nich ją ma, zależy od urządzenia
 * i miejsca (w budynku sieć, pod gołym niebem satelity). Gdy żaden nie odpowie w rozsądnym
 * czasie, bierzemy ostatnią znaną pozycję. Aplikacja prosi o pozycję dokładną i przybliżoną
 * naraz (Android 12+ pozwala użytkownikowi wybrać). Przybliżona jest przez system celowo
 * przesunięta o do ok. 2 km — to wystarcza, by trafić w inną komórkę siatki prognozy, dlatego
 * [DeviceFix.Position.precise] mówi, którą dostaliśmy.
 */
internal class AndroidDeviceLocationSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : DeviceLocationSource {

    override suspend fun currentPosition(force: Boolean): DeviceFix {
        if (!hasPermission()) return DeviceFix.PermissionMissing
        val manager = context.getSystemService(LocationManager::class.java) ?: return DeviceFix.Unavailable
        if (!LocationManagerCompat.isLocationEnabled(manager)) return DeviceFix.Unavailable

        val precise = hasPreciseLocation()
        val providers = enabledProviders(manager, precise)
        if (providers.isEmpty()) return DeviceFix.Unavailable
        val location = (if (!force) freshLastKnown(manager, providers, precise) else null)
            ?: firstFix(manager, providers)
            ?: lastKnown(manager, providers)
        return location?.let { DeviceFix.Position(it.latitude, it.longitude, precise) } ?: DeviceFix.Unavailable
    }

    /** Pierwsza bieżąca pozycja od któregokolwiek dostawcy; pozostałe zapytania są wtedy anulowane. */
    private suspend fun firstFix(manager: LocationManager, providers: List<String>): Location? {
        // Dostawca pasywny tylko podsłuchuje innych — sam niczego nie ustali.
        val active = providers - LocationManager.PASSIVE_PROVIDER
        if (active.isEmpty()) return null
        return withTimeoutOrNull(TIMEOUT) {
            channelFlow {
                active.forEach { provider ->
                    launch { requestCurrent(manager, provider)?.let { send(it) } }
                }
            }.firstOrNull()
        }
    }

    /** Wystarczy dowolna z pozycji: przybliżona albo dokładna. */
    override fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    /** Czy użytkownik przyznał pozycję dokładną (bez niej system podaje tylko przybliżoną). */
    fun hasPreciseLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Włączeni dostawcy od najbardziej do najmniej przydatnego: przy pozycji dokładnej satelity
     * przed siecią, przy przybliżonej — sieć przed satelitami (i tak dostaniemy pozycję rozmytą).
     */
    private fun enabledProviders(manager: LocationManager, precise: Boolean): List<String> {
        // Na Androidzie 8–11 dostawcy GPS i pasywny wymagają ACCESS_FINE_LOCATION i rzucają
        // SecurityException przy samej pozycji przybliżonej; od Androida 12 system sam rozmywa wynik.
        val allowFineProviders = precise || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val preferred = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            if (precise) {
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
            } else {
                add(LocationManager.NETWORK_PROVIDER)
                if (allowFineProviders) add(LocationManager.GPS_PROVIDER)
            }
            if (allowFineProviders) add(LocationManager.PASSIVE_PROVIDER)
        }
        val available = manager.allProviders
        return preferred.filter { it in available && manager.isProviderEnabled(it) }
    }

    @SuppressLint("MissingPermission") // sprawdzone w hasPermission()
    private suspend fun requestCurrent(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context),
                ) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (_: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            } catch (_: IllegalArgumentException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }

    /**
     * Świeża ostatnia znana pozycja (do [FRESH_LAST_KNOWN_AGE]) pozwala uniknąć wybudzania GPS
     * przy zwykłym otwarciu ekranu, gdy system ma niedawny i wystarczająco dokładny odczyt.
     */
    @SuppressLint("MissingPermission") // sprawdzone w hasPermission()
    private fun freshLastKnown(manager: LocationManager, providers: List<String>, precise: Boolean): Location? {
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val maxAgeNanos = FRESH_LAST_KNOWN_AGE.inWholeNanoseconds
        return providers
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .filter { loc ->
                val nanos = loc.elapsedRealtimeNanos
                if (nanos <= 0L) return@filter false
                val age = nowNanos - nanos
                if (age !in 0L..maxAgeNanos) return@filter false
                !precise || !loc.hasAccuracy() || loc.accuracy <= MAX_PRECISE_ACCURACY_METERS
            }
            .maxByOrNull { it.elapsedRealtimeNanos }
    }

    @SuppressLint("MissingPermission") // sprawdzone w hasPermission()
    private fun lastKnown(manager: LocationManager, providers: List<String>): Location? =
        providers
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }

    private companion object {
        val TIMEOUT = 8.seconds
        val FRESH_LAST_KNOWN_AGE = 2.minutes
        const val MAX_PRECISE_ACCURACY_METERS = 500f
    }
}

/**
 * Wiązanie portu pozycji urządzenia.
 * Publiczne, żeby testy dymne aplikacji mogły podmienić cały moduł przez `@TestInstallIn`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class LocationModule {
    @Binds
    internal abstract fun deviceLocationSource(impl: AndroidDeviceLocationSource): DeviceLocationSource
}
