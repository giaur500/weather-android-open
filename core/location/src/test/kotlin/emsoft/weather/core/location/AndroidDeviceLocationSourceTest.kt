package emsoft.weather.core.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.data.device.DeviceFix
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** Pozycja urządzenia pod Robolectrikiem: uprawnienie, wyłączona lokalizacja, ostatnia znana pozycja. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AndroidDeviceLocationSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(LocationManager::class.java)
    private val source = AndroidDeviceLocationSource(context)

    /** Tylko pozycja przybliżona — tak jak przy wyborze „Przybliżona" w dialogu Androida 12+. */
    private fun grantPermission() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    private fun grantPrecisePermission() {
        shadowOf(context as Application).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
    }

    private fun location(provider: String, latitude: Double, longitude: Double, time: Long) =
        Location(provider).apply {
            this.latitude = latitude
            this.longitude = longitude
            this.time = time
        }

    @Test
    fun `without permission the device is not asked`() = runTest {
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)

        assertEquals(DeviceFix.PermissionMissing, source.currentPosition())
    }

    @Test
    fun `location switched off is unavailable`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(false)

        assertEquals(DeviceFix.Unavailable, source.currentPosition())
    }

    @Test
    fun `no enabled provider is unavailable`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        manager.allProviders.forEach { shadowOf(manager).setProviderEnabled(it, false) }

        assertEquals(DeviceFix.Unavailable, source.currentPosition())
    }

    @Test
    fun `when the provider does not answer the newest last known position is used`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).simulateLocation(location(LocationManager.GPS_PROVIDER, 50.0, 20.0, time = 1_000))
        shadowOf(manager).simulateLocation(location(LocationManager.NETWORK_PROVIDER, 53.1325, 23.1688, time = 2_000))

        // Nikt nie dostarcza bieżącej pozycji, więc po upływie limitu (czas wirtualny) zostaje ostatnia znana.
        assertEquals(DeviceFix.Position(53.1325, 23.1688, precise = false), source.currentPosition())
    }

    @Test
    fun `position comes from whichever provider answers`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val fix = async { source.currentPosition() }
        runCurrent()

        // Sieć milczy, satelity odpowiadają — nie czekamy na limit czasu.
        shadowOf(manager).simulateLocation(location(LocationManager.GPS_PROVIDER, 53.843, 22.982, time = 5_000))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(DeviceFix.Position(53.843, 22.982, precise = false), fix.await())
        assertTrue(currentTime < 8_000)
    }

    @Test
    fun `precise permission is reported with the position`() = runTest {
        grantPrecisePermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).simulateLocation(location(LocationManager.GPS_PROVIDER, 53.142907, 23.074395, time = 1_000))

        assertTrue(source.hasPreciseLocation())
        assertEquals(DeviceFix.Position(53.142907, 23.074395, precise = true), source.currentPosition())
    }

    @Test
    fun `approximate permission alone is not precise`() {
        grantPermission()

        assertTrue(source.hasPermission())
        assertFalse(source.hasPreciseLocation())
    }

    @Test
    fun `enabled provider without any known position is unavailable`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)

        assertEquals(DeviceFix.Unavailable, source.currentPosition())
    }

    @Test
    @Config(sdk = [28])
    fun `coarse permission on android 9 skips gps provider without crashing`() = runTest {
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).simulateLocation(location(LocationManager.NETWORK_PROVIDER, 52.23, 21.01, time = 2_000))

        assertEquals(DeviceFix.Position(52.23, 21.01, precise = false), source.currentPosition())
    }

    @Test
    fun `last known location without elapsedRealtimeNanos does not preempt a live provider answer`() = runTest {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        // Starsza pozycja bez elapsedRealtimeNanos (= 0L) nie powinna blokować świeżego odczytu.
        shadowOf(manager).simulateLocation(location(LocationManager.NETWORK_PROVIDER, 50.0, 20.0, time = 1_000))

        val fix = async { source.currentPosition() }
        runCurrent()
        shadowOf(manager).simulateLocation(location(LocationManager.GPS_PROVIDER, 53.843, 22.982, time = 5_000))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(DeviceFix.Position(53.843, 22.982, precise = false), fix.await())
    }

    @Test
    fun `fresh last known position is returned immediately without waiting for active providers`() = runTest {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).simulateLocation(
            location(LocationManager.NETWORK_PROVIDER, 53.1325, 23.1688, time = 2_000).apply {
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - Duration.ofSeconds(30).toNanos()
            },
        )

        val result = source.currentPosition(force = false)

        assertEquals(DeviceFix.Position(53.1325, 23.1688, precise = false), result)
        assertEquals(0L, currentTime)
    }

    @Test
    fun `forced position bypasses fresh last known and asks active providers`() = runTest {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        grantPermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).simulateLocation(
            location(LocationManager.GPS_PROVIDER, 50.0, 20.0, time = 2_000).apply {
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - Duration.ofSeconds(45).toNanos()
            },
        )

        val fix = async { source.currentPosition(force = true) }
        runCurrent()
        shadowOf(manager).simulateLocation(
            location(LocationManager.GPS_PROVIDER, 53.843, 22.982, time = 5_000).apply {
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(DeviceFix.Position(53.843, 22.982, precise = false), fix.await())
    }

    @Test
    fun `inaccurate last known position is ignored when precise permission is granted`() = runTest {
        ShadowSystemClock.advanceBy(Duration.ofHours(1))
        grantPrecisePermission()
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).simulateLocation(
            location(LocationManager.NETWORK_PROVIDER, 50.0, 20.0, time = 2_000).apply {
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - Duration.ofSeconds(45).toNanos()
                accuracy = 1500f
            },
        )

        val fix = async { source.currentPosition(force = false) }
        runCurrent()
        shadowOf(manager).simulateLocation(
            location(LocationManager.GPS_PROVIDER, 53.843, 22.982, time = 5_000).apply {
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                accuracy = 12f
            },
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(DeviceFix.Position(53.843, 22.982, precise = true), fix.await())
    }
}
