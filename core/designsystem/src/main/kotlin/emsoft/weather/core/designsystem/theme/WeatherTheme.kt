package emsoft.weather.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Motyw aplikacji. Domyślnie według motywu wybranego w ustawieniach ([isAppInDarkTheme]); ekrany
 * lokalizacji podają [darkTheme] same — ciemny w ciemnym motywie, a w jasnym nocą w danym miejscu.
 */
@Composable
fun WeatherTheme(
    darkTheme: Boolean = isAppInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkWeatherColors else LightWeatherColors
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalWeatherColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = WeatherTypography, content = content)
    }
}

private val DarkColorScheme = DarkWeatherColors.let { colors ->
    darkColorScheme(
        primary = colors.gauge,
        onPrimary = colors.background,
        primaryContainer = colors.accent,
        onPrimaryContainer = colors.onCard,
        secondaryContainer = colors.listCard,
        onSecondaryContainer = colors.onBackground,
        tertiaryContainer = colors.fab,
        onTertiaryContainer = colors.onFab,
        background = colors.background,
        onBackground = colors.onBackground,
        surface = colors.background,
        onSurface = colors.onBackground,
        surfaceVariant = colors.listCard,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.listCard,
        surfaceContainerHigh = colors.listCard,
        outline = colors.pillOutlineSelected,
        outlineVariant = colors.pillOutline,
        error = colors.error,
    )
}

private val LightColorScheme = LightWeatherColors.let { colors ->
    lightColorScheme(
        primary = colors.gauge,
        onPrimary = colors.card,
        primaryContainer = colors.accent,
        onPrimaryContainer = colors.onCard,
        secondaryContainer = colors.listCard,
        onSecondaryContainer = colors.onBackground,
        tertiaryContainer = colors.fab,
        onTertiaryContainer = colors.onFab,
        background = colors.background,
        onBackground = colors.onBackground,
        surface = colors.background,
        onSurface = colors.onBackground,
        surfaceVariant = colors.listCard,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.listCard,
        surfaceContainerHigh = colors.listCard,
        outline = colors.textSecondary,
        outlineVariant = colors.pillOutline,
        error = colors.error,
    )
}

/** Skrót do kolorów o rolach spoza Material 3. */
object WeatherThemeTokens {
    val colors: WeatherColors
        @Composable
        @ReadOnlyComposable
        get() = LocalWeatherColors.current
}

/**
 * Typografia: czcionka systemowa, rozmiary zmierzone na makietach (ekran odniesienia ma 450 dp
 * szerokości: 1440 px przy gęstości 512 dpi).
 */
internal val WeatherTypography = Typography().run {
    copy(
        // wielka temperatura na ekranie szczegółów
        displayLarge = displayLarge.copy(fontSize = 100.sp, lineHeight = 108.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
        // maksimum i minimum wybranego dnia
        displayMedium = displayMedium.copy(fontSize = 45.sp, lineHeight = 52.sp, fontWeight = FontWeight.Medium),
        // duża temperatura na karcie listy
        displaySmall = displaySmall.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Normal),
        // wartości w kafelkach, wyróżniona wartość na ekranie godzinowym
        headlineLarge = headlineLarge.copy(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Medium),
        // wartość w kafelku wiatru (obok długiej jednostki)
        headlineMedium = headlineMedium.copy(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium),
        // tytuł listy lokalizacji
        headlineSmall = headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
        // tytuły ekranów
        titleLarge = titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
        // nazwy lokalizacji
        titleMedium = titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
        titleSmall = titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
        bodyLarge = bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        // podpisy, godziny, szanse opadu
        bodySmall = bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
        // nagłówki kart, kafelków i sekcji
        labelLarge = labelLarge.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        // temperatury w paskach godzin i dni, godziny wschodu i zachodu
        labelMedium = labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp),
    )
}

/** Styl jednostki obok dużej wartości w kafelku (np. „km/godz."). */
val UnitTextStyle = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
