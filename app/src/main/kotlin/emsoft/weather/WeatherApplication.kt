package emsoft.weather

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import emsoft.weather.shortcuts.LocationShortcuts
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Punkt startowy grafu zależności Hilt i zadań żyjących tak długo jak proces. */
@HiltAndroidApp
class WeatherApplication : Application() {
    @Inject
    lateinit var locationShortcuts: LocationShortcuts

    /** Zasięg zadań procesu — nie kończy się z żadnym ekranem (IPC skrótów poza pulą CPU). */
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Skróty ikony aplikacji idą za listą lokalizacji od startu procesu, niezależnie od ekranu.
        locationShortcuts.keepUpdated(processScope)
    }
}
