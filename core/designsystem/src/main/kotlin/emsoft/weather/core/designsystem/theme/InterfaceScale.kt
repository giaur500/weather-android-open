package emsoft.weather.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * Skaluje cały interfejs jak zmiana DPI w systemie: gęstość ekranu pomnożona przez [scale] obejmuje
 * każde dp i sp — rozmiary, odstępy, ikony, czcionki, pola dotyku. Szerokość ekranu w dp maleje
 * (przy 1,1 telefon 450 dp ma ok. 409 dp), więc przy większej skali mieści się mniej.
 */
@Composable
fun InterfaceScale(scale: Float, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = remember(base, scale) {
        if (scale == 1f) base else Density(base.density * scale, base.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}
