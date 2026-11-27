package emsoft.weather.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class UiScaleTest {
    @Test
    fun `scale stays in the range and on a five percent step`() {
        assertEquals(1.0f, UiScale.sanitize(1.0f))
        assertEquals(1.1f, UiScale.sanitize(1.1f))
        assertEquals(1.15f, UiScale.sanitize(1.13f))
        assertEquals(0.8f, UiScale.sanitize(0.3f))
        assertEquals(1.5f, UiScale.sanitize(9.5f))
        assertEquals(1.0f, UiScale.sanitize(Float.NaN))
    }

    @Test
    fun `default settings keep the automatic density and the system theme`() {
        assertEquals(1.0f, UserSettings().uiScale)
        assertEquals(ThemeMode.SYSTEM, UserSettings().themeMode)
    }
}
