package emsoft.weather.feature.locations

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import emsoft.weather.feature.locations.ui.LocationsRoute
import emsoft.weather.feature.locations.ui.SearchRoute
import kotlinx.serialization.Serializable

/** Klucz nawigacji listy lokalizacji — ekranu startowego. */
@Serializable
data object LocationsKey : NavKey

/** Klucz nawigacji wyszukiwarki miejscowości. */
@Serializable
data object SearchKey : NavKey

/** Rejestruje listę lokalizacji; przejścia dalej dostarcza aplikacja (ekrany nie znają się nawzajem). */
fun EntryProviderScope<NavKey>.locationsEntry(
    onOpenLocation: (locationId: String, night: Boolean?) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    entry<LocationsKey> {
        LocationsRoute(onOpenLocation = onOpenLocation, onOpenSearch = onOpenSearch, onOpenSettings = onOpenSettings)
    }
}

/** Rejestruje wyszukiwarkę; [onOpenLocation] dostaje identyfikator miejscowości, której prognozę trzeba pokazać. */
fun EntryProviderScope<NavKey>.searchEntry(onBack: () -> Unit, onOpenLocation: (locationId: String) -> Unit) {
    entry<SearchKey> {
        SearchRoute(onBack = onBack, onOpenLocation = onOpenLocation)
    }
}
