package emsoft.weather.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Ciemny albo jasny motyw całej aplikacji — wybór z ustawień, a przy „zgodnym z systemem" motyw
 * systemu. Podaje go korzeń aplikacji; `null` (podglądy, testy) oznacza motyw systemu.
 */
val LocalAppDarkTheme = staticCompositionLocalOf<Boolean?> { null }

/** Czy aplikacja ma ciemny motyw — zamiennik [isSystemInDarkTheme] uwzględniający ustawienia. */
@Composable
@ReadOnlyComposable
fun isAppInDarkTheme(): Boolean = LocalAppDarkTheme.current ?: isSystemInDarkTheme()
