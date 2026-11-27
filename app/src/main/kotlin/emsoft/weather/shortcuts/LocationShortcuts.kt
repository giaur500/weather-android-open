package emsoft.weather.shortcuts

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import emsoft.weather.MainActivity
import emsoft.weather.R
import emsoft.weather.core.domain.model.Location
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.listLabels
import emsoft.weather.core.domain.repository.LocationRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import emsoft.weather.core.designsystem.R as DesignR

/**
 * Skróty ikony aplikacji (przytrzymanie ikony w launcherze): zapisane lokalizacje w kolejności listy,
 * najwyżej tyle, ile pozwala system. Stuknięcie skrótu otwiera szczegóły prognozy tej lokalizacji.
 *
 * Skróty idą za listą od razu: każda zmiana (dodanie, usunięcie, cofnięcie usunięcia, przestawienie)
 * zmienia je kilka milisekund po zapisie, a przypięte na ekranie głównym skróty usuniętych lokalizacji
 * są wyłączane. Skrót nie prowadzi więc do lokalizacji, której nie ma na liście.
 */
@Singleton
class LocationShortcuts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val locationRepository: LocationRepository,
) {
    /**
     * Utrzymuje skróty zgodne z listą, dopóki działa [scope]. Pierwsza emisja wyrównuje skróty z zapisem
     * po każdym starcie aplikacji (także po aktualizacji albo przerwanym procesie).
     */
    fun keepUpdated(scope: CoroutineScope): Job = scope.launch {
        locationRepository.observeSavedLocations().collectLatest { saved ->
            // Kłopot z usługą skrótów (np. użytkownik jeszcze zablokowany) nie może zatrzymać aplikacji;
            // następna zmiana listy albo następny start spróbują znowu.
            runCatching { sync(saved) }.onFailure { Log.w(TAG, "Nie udało się odświeżyć skrótów", it) }
        }
    }

    /** Ustawia skróty dokładnie według listy [saved]. */
    fun sync(saved: List<Location>) {
        val labels = saved.listLabels()
        val all = saved.mapIndexed { index, location -> shortcut(location, labels[index], rank = index) }
        val savedIds = all.mapTo(HashSet()) { it.id }
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            .filter { it.id.startsWith(ID_PREFIX) }
            .associateBy { it.id }

        val changes = pinnedChanges(savedIds, pinned.mapValues { it.value.isEnabled })
        if (changes.disable.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(context, changes.disable, removedMessage())
        // Wyłączonego skrótu nie da się opublikować — najpierw znów go włączamy.
        val returning = all.filter { it.id in changes.enable }
        if (returning.isNotEmpty()) ShortcutManagerCompat.enableShortcuts(context, returning)

        val dynamic = all.take(ShortcutManagerCompat.getMaxShortcutCountPerActivity(context))
        if (!isPublished(dynamic) && !ShortcutManagerCompat.setDynamicShortcuts(context, dynamic)) {
            Log.w(TAG, "System ograniczył częstość zmian skrótów — odświeżą się przy następnej zmianie listy")
        }
        // Przypięte skróty spoza limitu też mają aktualny podpis.
        val pinnedBeyond = all.drop(dynamic.size).filter { it.id in pinned }
        if (pinnedBeyond.isNotEmpty()) ShortcutManagerCompat.updateShortcuts(context, pinnedBeyond)
    }

    /**
     * Ostatnia zapora: skrót do lokalizacji spoza listy (np. stuknięty z ekranu głównego, zanim
     * zdążył się wyłączyć) znika z dymku, a przypięty zostaje wyłączony.
     */
    fun withdraw(id: LocationId) {
        val shortcutId = shortcutId(id)
        runCatching {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(shortcutId))
            ShortcutManagerCompat.disableShortcuts(context, listOf(shortcutId), removedMessage())
        }.onFailure { Log.w(TAG, "Nie udało się wycofać skrótu", it) }
    }

    /** Czy w systemie są już dokładnie te skróty (te same lokalizacje, podpisy i kolejność). */
    private fun isPublished(shortcuts: List<ShortcutInfoCompat>): Boolean {
        val published = ShortcutManagerCompat.getDynamicShortcuts(context).sortedBy { it.rank }.map(::signature)
        return published == shortcuts.map(::signature)
    }

    private fun signature(shortcut: ShortcutInfoCompat) =
        listOf(shortcut.id, shortcut.shortLabel.toString(), shortcut.longLabel?.toString(), shortcut.rank)

    private fun shortcut(location: Location, label: String, rank: Int): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, shortcutId(location.id))
            .setShortLabel(location.name)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, DesignR.drawable.ic_shortcut_location))
            .setIntent(intentFor(context, location.id))
            .setRank(rank)
            .build()

    private fun removedMessage(): String = context.getString(R.string.shortcut_location_removed)

    /** Przypięte skróty do wyłączenia i do ponownego włączenia (identyfikatory skrótów). */
    internal data class PinnedChanges(val disable: List<String>, val enable: List<String>)

    companion object {
        /**
         * Przypięte skróty lokalizacji, których już nie ma na liście, zostają na ekranie głównym, ale
         * wyłączone; gdy lokalizacja wraca (cofnięte usunięcie, ponowne dodanie), jej skrót znów działa.
         *
         * @param pinnedEnabled przypięte skróty lokalizacji: identyfikator → czy włączony
         */
        internal fun pinnedChanges(savedIds: Set<String>, pinnedEnabled: Map<String, Boolean>) = PinnedChanges(
            disable = pinnedEnabled.filter { (id, enabled) -> enabled && id !in savedIds }.keys.toList(),
            enable = pinnedEnabled.filter { (id, enabled) -> !enabled && id in savedIds }.keys.toList(),
        )

        /** Akcja intencji skrótu; identyfikator lokalizacji niesie [EXTRA_LOCATION_ID]. */
        const val ACTION_OPEN_LOCATION = "emsoft.weather.action.OPEN_LOCATION"
        const val EXTRA_LOCATION_ID = "emsoft.weather.extra.LOCATION_ID"
        private const val ID_PREFIX = "location:"
        private const val TAG = "LocationShortcuts"

        private fun shortcutId(id: LocationId) = ID_PREFIX + id.value

        /**
         * Intencja skrótu. Gdy aplikacja działa, `CLEAR_TOP` przy `launchMode="singleTop"` oddaje ją tej
         * samej aktywności (`onNewIntent`) — bez nowej instancji i bez nowego zadania.
         */
        fun intentFor(context: Context, id: LocationId): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_LOCATION)
                .putExtra(EXTRA_LOCATION_ID, id.value)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        /**
         * Lokalizacja ze skrótu albo `null`: zwykłe uruchomienie, a także ponowne otwarcie zadania
         * z ekranu ostatnich aplikacji, które system zgłasza starą intencją skrótu.
         */
        fun locationIdFrom(intent: Intent?): LocationId? {
            if (intent?.action != ACTION_OPEN_LOCATION) return null
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
            return intent.getStringExtra(EXTRA_LOCATION_ID)?.takeIf { it.isNotBlank() }?.let(::LocationId)
        }
    }
}
