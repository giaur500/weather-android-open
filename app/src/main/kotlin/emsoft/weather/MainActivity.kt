package emsoft.weather

import android.app.UiModeManager
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import emsoft.weather.core.designsystem.theme.InterfaceScale
import emsoft.weather.core.designsystem.theme.LocalAppDarkTheme
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.ui.appearance.isDark
import emsoft.weather.core.ui.component.findActivity
import emsoft.weather.navigation.StartViewModel
import emsoft.weather.navigation.WeatherNavDisplay
import emsoft.weather.shortcuts.LocationShortcuts

/** Jedyna aktywność aplikacji: wygląd (motyw, skala) i nawigacja Compose. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val start: StartViewModel by viewModels()
    private val look: AppearanceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        start.begin(restoring = savedInstanceState != null, shortcut = LocationShortcuts.locationIdFrom(intent))
        // Bez mignięcia listy, motywu czy skali: pierwsza klatka czeka, aż wiadomo, od którego ekranu
        // zacząć i jak aplikacja ma wyglądać.
        holdFirstFrameUntil { start.startKeys.value != null && look.appearance.value != null }
        setContent {
            val startKeys by start.startKeys.collectAsStateWithLifecycle()
            val appearance by look.appearance.collectAsStateWithLifecycle()
            val stackRequest by start.stackRequest.collectAsStateWithLifecycle()
            val keys = startKeys
            val current = appearance
            // Zawsze z tego samego miejsca kompozycji — dzięki temu stos zapisany przez aktywność
            // (obrót, powrót procesu) odnajduje się i ma pierwszeństwo przed stosem startowym.
            if (keys != null && current != null) {
                AppearanceRoot(current) {
                    WeatherNavDisplay(
                        startKeys = keys,
                        stackRequest = stackRequest,
                        onStackRequestDone = start::onStackRequestDone,
                    )
                }
            }
        }
    }

    /**
     * Skrót ikony stuknięty, gdy aplikacja już działa: ta sama aktywność, nowy stos ekranów. Bez
     * `setIntent`: intencję czyta tylko start na zimno, a po obrocie czy powrocie procesu stos i tak
     * odtwarza się z zapisu.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        LocationShortcuts.locationIdFrom(intent)?.let(start::open)
    }

    /**
     * Wstrzymuje rysowanie okna, dopóki [ready] nie zwróci `true`. Na Androidzie 12+ zostaje przez ten
     * czas systemowy ekran startowy, na starszych tło okna.
     */
    private fun holdFirstFrameUntil(ready: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!ready()) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            },
        )
    }
}

/**
 * Wygląd całej aplikacji:
 * - skala — gęstość ekranu pomnożona przez skalę z ustawień, jak zmiana DPI w systemie: rośnie każde dp
 *   i sp, a na ekranie mieści się mniej;
 * - motyw — wybór z ustawień (albo motyw systemu) dla wszystkich ekranów.
 */
@Composable
private fun AppearanceRoot(appearance: Appearance, content: @Composable () -> Unit) {
    val appDark = appearance.themeMode.isDark(isSystemInDarkTheme())
    ApplicationNightMode(appearance.themeMode)
    InterfaceScale(appearance.uiScale) {
        CompositionLocalProvider(LocalAppDarkTheme provides appDark) {
            WeatherTheme(darkTheme = appDark) {
                WindowBackground()
                content()
            }
        }
    }
}

/**
 * Motyw nocny aplikacji w systemie (Android 12+): wtedy także systemowy ekran startowy i tło okna
 * mają wybrany motyw — w ciemnym przy starcie nie mignie jasne okno. System pamięta wybór sam.
 */
@Composable
private fun ApplicationNightMode(mode: ThemeMode) {
    val context = LocalContext.current
    LaunchedEffect(mode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@LaunchedEffect
        val manager = context.getSystemService(UiModeManager::class.java) ?: return@LaunchedEffect
        manager.setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }
}

/** Tło okna w kolorze tła motywu — widoczne tylko tam, gdzie ekran nic nie rysuje. */
@Composable
private fun WindowBackground() {
    val color = WeatherThemeTokens.colors.background.toArgb()
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, color) {
        activity?.window?.setBackgroundDrawable(ColorDrawable(color))
        onDispose {}
    }
}
