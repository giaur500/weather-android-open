package emsoft.weather.shortcuts

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.MainActivity
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.Location
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Skróty ikony aplikacji: zapisane lokalizacje w kolejności listy, do limitu systemu, i od razu za
 * każdą zmianą listy. Zwykła aplikacja zamiast `WeatherApplication` — test sam steruje skrótami.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "pl")
class LocationShortcutsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val augustow = SampleLocations.augustow
    private val augustowLodzkie = SampleLocations.augustowLodzkie
    private val warszawa = SampleLocations.warszawa
    private val bialystok = SampleLocations.bialystok

    @Before
    fun limit() {
        shadowOf(context.getSystemService(ShortcutManager::class.java)).setMaxShortcutCountPerActivity(LIMIT)
    }

    private fun published() = ShortcutManagerCompat.getDynamicShortcuts(context).sortedBy { it.rank }

    private fun publishedIds() = published().map { it.id }

    private fun ids(vararg locations: Location) = locations.map { "location:" + it.id.value }

    @Test
    fun `shortcuts are the saved places in list order up to the system limit`() {
        val saved = listOf(augustow, warszawa, bialystok, augustowLodzkie, SampleLocations.alAin, SampleLocations.ojmiakon)

        LocationShortcuts(context, FakeLocationRepository(saved)).sync(saved)

        assertEquals(ids(augustow, warszawa, bialystok, augustowLodzkie), publishedIds())
        assertEquals(listOf(0, 1, 2, 3), published().map { it.rank })
        assertEquals(listOf("Augustów", "Warszawa", "Białystok", "Augustów"), published().map { it.shortLabel.toString() })
        // Te same podpisy co na liście: powtarzająca się nazwa z regionem.
        assertEquals(
            listOf("Augustów, województwo podlaskie", "Warszawa", "Białystok", "Augustów, województwo łódzkie"),
            published().map { it.longLabel.toString() },
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `every change of the list changes the shortcuts at once`() = runTest(UnconfinedTestDispatcher()) {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa, bialystok))
        LocationShortcuts(context, locations).keepUpdated(backgroundScope)
        assertEquals(ids(augustow, warszawa, bialystok), publishedIds())

        locations.remove(warszawa.id)
        assertEquals(ids(augustow, bialystok), publishedIds(), "usunięta lokalizacja od razu znika ze skrótów")

        locations.save(warszawa, position = 1)
        assertEquals(ids(augustow, warszawa, bialystok), publishedIds(), "cofnięte usunięcie od razu wraca na swoje miejsce")

        locations.reorder(listOf(bialystok.id, augustow.id, warszawa.id))
        assertEquals(ids(bialystok, augustow, warszawa), publishedIds(), "przestawiona lista od razu przestawia skróty")
        assertEquals(listOf(0, 1, 2), published().map { it.rank })

        locations.save(augustowLodzkie)
        assertEquals(ids(bialystok, augustow, warszawa, augustowLodzkie), publishedIds())
        assertEquals("Augustów, województwo podlaskie", published()[1].longLabel.toString(), "dodana o tej samej nazwie dostaje region")

        listOf(bialystok, augustow, warszawa, augustowLodzkie).forEach { locations.remove(it.id) }
        assertEquals(emptyList(), publishedIds(), "pusta lista — bez skrótów")
    }

    @Test
    fun `the shortcut of a place no longer on the list is withdrawn`() {
        val shortcuts = LocationShortcuts(context, FakeLocationRepository())
        shortcuts.sync(listOf(augustow, warszawa))

        shortcuts.withdraw(warszawa.id)

        assertEquals(ids(augustow), publishedIds())
    }

    @Test
    fun `pinned shortcuts of removed places are disabled and come back with the place`() {
        val changes = LocationShortcuts.pinnedChanges(
            savedIds = setOf("location:a", "location:c"),
            pinnedEnabled = mapOf("location:a" to true, "location:b" to true, "location:c" to false, "location:d" to false),
        )

        assertEquals(listOf("location:b"), changes.disable, "przypięty skrót usuniętej lokalizacji — wyłączony")
        assertEquals(listOf("location:c"), changes.enable, "lokalizacja wróciła — skrót znów działa")
    }

    @Test
    fun `the shortcut intent opens the place in the running app`() {
        val intent = LocationShortcuts.intentFor(context, augustow.id)

        assertEquals(augustow.id, LocationShortcuts.locationIdFrom(intent))
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0, "działająca aktywność dostaje skrót w onNewIntent")
    }

    @Test
    fun `a normal launch or reopening from recents is not a shortcut`() {
        assertNull(LocationShortcuts.locationIdFrom(null))
        assertNull(LocationShortcuts.locationIdFrom(Intent(Intent.ACTION_MAIN)))
        val fromRecents = LocationShortcuts.intentFor(context, augustow.id).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(LocationShortcuts.locationIdFrom(fromRecents))
    }

    private companion object {
        const val LIMIT = 4
    }
}
