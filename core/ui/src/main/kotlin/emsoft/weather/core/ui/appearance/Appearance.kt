package emsoft.weather.core.ui.appearance

import emsoft.weather.core.domain.model.ThemeMode

/** Ciemny motyw aplikacji: wybór z ustawień, a przy „zgodnym z systemem" motyw systemu. */
fun ThemeMode.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Motyw ekranu lokalizacji. W ciemnym motywie aplikacji zawsze ciemny — także za dnia, bez jaskrawych
 * powierzchni. W jasnym ciemny tylko nocą w miejscu prognozy, jak niebo (tak jest na makiecie).
 *
 * @param isNight pora doby w miejscu prognozy; `null`, dopóki nie ma danych
 */
fun locationScreenIsDark(appDark: Boolean, isNight: Boolean?): Boolean = appDark || isNight == true
