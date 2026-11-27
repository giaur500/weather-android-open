package emsoft.weather.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Kolory aplikacji o rolach, których nie ma w Material 3 (kafelki, wykresy, karty na niebie).
 * Wartości odczytane z makiet; paleta jest stała — bez barw dynamicznych systemu.
 */
@Immutable
data class WeatherColors(
    val isDark: Boolean,
    /** Tło ekranów bez ilustracji nieba. */
    val background: Color,
    val onBackground: Color,
    /** Karty i kafelki. */
    val card: Color,
    val onCard: Color,
    /** Tekst pomocniczy: godziny, etykiety, opisy. */
    val textSecondary: Color,
    /** Karta lokalizacji na liście i koło pod jej ikoną. */
    val listCard: Color,
    val iconHolder: Color,
    /** Wypełnienia kafelków: strzałka wiatru, fala wilgotności, łuk słońca. */
    val accent: Color,
    /** Stonowane tło wewnątrz kafelka (pod horyzontem, tor łuku). */
    val accentMuted: Color,
    /** Łuk wskaźnika ciśnienia i jego tor. */
    val gauge: Color,
    val gaugeTrack: Color,
    /** Znaczniki wykresu godzinowego. */
    val marker: Color,
    val pillOutline: Color,
    val pillOutlineSelected: Color,
    /** Przycisk szukania. */
    val fab: Color,
    val onFab: Color,
    /** Przycisk działania w wierszu listy (dodanie miejscowości). */
    val action: Color,
    val onAction: Color,
    /** Kółko punktu rosy. */
    val dewPoint: Color,
    val onDewPoint: Color,
    val sunMarker: Color,
    /** Grafika drogi słońca: niebo nad horyzontem, ziemia pod nim i droga słońca pod horyzontem. */
    val sunSky: Color,
    val sunGround: Color,
    val sunPathBelow: Color,
    val horizon: Color,
    /** Wyróżnione etykiety na karcie (nazwy pór na ekranie słońca). */
    val highlightText: Color,
    val error: Color,
) {
    companion object {
        /** Kategorie indeksu UV: niski, średni, wysoki, bardzo wysoki, ekstremalny. */
        val uvScale = listOf(
            Color(0xFF6CD78D), Color(0xFFF3D54E), Color(0xFFF59E42), Color(0xFFEF5350), Color(0xFF9C5BD6),
        )

        /** Poziomy jakości powietrza w europejskiej skali EAQI, od dobrej do skrajnie złej — barwy EAQI. */
        val airQualityScale = listOf(
            Color(0xFF50F0E6), Color(0xFF50CCAA), Color(0xFFF0E641),
            Color(0xFFFF5050), Color(0xFF960032), Color(0xFF7D2181),
        )
    }
}

internal val LightWeatherColors = WeatherColors(
    isDark = false,
    background = Color(0xFFF8F5FE),
    onBackground = Color(0xFF1C1E44),
    card = Color(0xFFFFFFFF),
    onCard = Color(0xFF000024),
    textSecondary = Color(0xFF4D5071),
    listCard = Color(0xFFE0E1FF),
    iconHolder = Color(0xFFFFFFFF),
    accent = Color(0xFFCCCEFF),
    accentMuted = Color(0xFFEEF1FF),
    gauge = Color(0xFF4A4EB5),
    gaugeTrack = Color(0xFFD9DCF3),
    marker = Color(0xFF6F7BE0),
    pillOutline = Color(0xFFD9DAF6),
    pillOutlineSelected = Color(0xFF1C1E44),
    fab = Color(0xFFFF9DF4),
    onFab = Color(0xFF5F065A),
    action = Color(0xFF0050D5),
    onAction = Color(0xFFFFFFFF),
    dewPoint = Color(0xFFF79BF0),
    onDewPoint = Color(0xFF3A0438),
    sunMarker = Color(0xFFFFAE24),
    sunSky = Color(0xFFE7EAFF),
    sunGround = Color(0xFFF4F5FF),
    sunPathBelow = Color(0xFFDADDFB),
    horizon = Color(0xFFB4B8D2),
    highlightText = Color(0xFF4A4EB5),
    error = Color(0xFFB3261E),
)

internal val DarkWeatherColors = WeatherColors(
    isDark = true,
    background = Color(0xFF07092F),
    onBackground = Color(0xFFFEFDFF),
    card = Color(0xFF000000),
    onCard = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB4B3C3),
    listCard = Color(0xFF1B1F4B),
    iconHolder = Color(0xFF07092F),
    accent = Color(0xFF3239A1),
    accentMuted = Color(0xFF12182E),
    gauge = Color(0xFF8A94FF),
    gaugeTrack = Color(0xFF2F3594),
    marker = Color(0xFF91ABFF),
    pillOutline = Color(0xFF1E2252),
    pillOutlineSelected = Color(0xFFE8E8FF),
    fab = Color(0xFFFF9DF4),
    onFab = Color(0xFF5F065A),
    action = Color(0xFFA8C7FA),
    onAction = Color(0xFF062E6F),
    dewPoint = Color(0xFFF79BF0),
    onDewPoint = Color(0xFF3A0438),
    sunMarker = Color(0xFFFFAE24),
    sunSky = Color(0xFF101443),
    sunGround = Color(0xFF0C122C),
    sunPathBelow = Color(0xFF212761),
    horizon = Color(0xFF42474B),
    highlightText = Color(0xFFA6B1F3),
    error = Color(0xFFFFB4AB),
)

val LocalWeatherColors = staticCompositionLocalOf { LightWeatherColors }
