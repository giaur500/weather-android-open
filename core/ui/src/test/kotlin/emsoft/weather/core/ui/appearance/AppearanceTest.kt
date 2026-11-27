package emsoft.weather.core.ui.appearance

import emsoft.weather.core.domain.model.ThemeMode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppearanceTest {
    @Test
    fun `theme of the app follows the setting and otherwise the system`() {
        assertTrue(ThemeMode.SYSTEM.isDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.isDark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.isDark(systemDark = true))
        assertTrue(ThemeMode.DARK.isDark(systemDark = false))
    }

    @Test
    fun `dark app theme makes location screens dark also during the day`() {
        assertTrue(locationScreenIsDark(appDark = true, isNight = false))
        assertTrue(locationScreenIsDark(appDark = true, isNight = null))
        assertTrue(locationScreenIsDark(appDark = true, isNight = true))
    }

    @Test
    fun `light app theme keeps the night of the place dark like the sky`() {
        assertTrue(locationScreenIsDark(appDark = false, isNight = true))
        assertFalse(locationScreenIsDark(appDark = false, isNight = false))
        assertFalse(locationScreenIsDark(appDark = false, isNight = null))
    }
}
