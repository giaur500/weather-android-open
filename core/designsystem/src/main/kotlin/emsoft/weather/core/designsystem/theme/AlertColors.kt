package emsoft.weather.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** Poziom ostrzeżenia jak w MeteoAlarm: od żółtego do czerwonego, najwyższego. */
enum class AlertLevel { YELLOW, ORANGE, RED }

/** Kolory karty ostrzeżenia: tło i wszystko, co na nim (tekst, ikony). Kontrast co najmniej 4,5 : 1. */
@Immutable
data class AlertColors(val container: Color, val content: Color)

/**
 * Barwy poziomów w jasnym motywie (karta listy jak na makiecie: jasna czerwień z ciemnoczerwonym
 * tekstem) i w ciemnym (głębokie tło z jasnym tekstem, jak karta w szczegółach nocą).
 */
fun AlertLevel.colors(dark: Boolean): AlertColors = when (this) {
    AlertLevel.RED -> if (dark) AlertColors(Color(0xFFA30016), Color(0xFFFFDAD6)) else AlertColors(Color(0xFFFF5449), Color(0xFF410002))
    AlertLevel.ORANGE -> if (dark) AlertColors(Color(0xFF8F4300), Color(0xFFFFDCC2)) else AlertColors(Color(0xFFFFA65C), Color(0xFF331600))
    AlertLevel.YELLOW -> if (dark) AlertColors(Color(0xFF6E5900), Color(0xFFFFF1C2)) else AlertColors(Color(0xFFFFDB5C), Color(0xFF2A2000))
}

/** Barwy poziomu w bieżącym motywie. */
val AlertLevel.colors: AlertColors
    @Composable
    @ReadOnlyComposable
    get() = colors(WeatherThemeTokens.colors.isDark)
