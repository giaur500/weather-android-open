package emsoft.weather.core.designsystem.sky

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DoubleState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Czas animacji nieba w sekundach od pojawienia się tła — jeden zegar dla wszystkich warstw.
 * Płynie, dopóki tło jest na ekranie (z aplikacją w tle stoi). Stoi na zerze w podglądach,
 * gdy w systemie wyłączono animacje, i w testach Compose z automatycznym zegarem — wtedy
 * zostaje nieruchomy obraz z chwili 0.
 *
 * Wartość czytają dopiero warstwy przy rysowaniu, więc animacja nie przebudowuje ekranu.
 */
@Composable
fun rememberSkyTime(): DoubleState {
    val time = remember { mutableDoubleStateOf(0.0) }
    if (!LocalInspectionMode.current) {
        LaunchedEffect(Unit) {
            // Wyłączone animacje systemowe (skala czasu 0): zostaje nieruchomy obraz.
            if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
            // Animacja „nieskończona": testy z automatycznym zegarem ją wstrzymują, zamiast czekać bez końca.
            val start = withInfiniteAnimationFrameNanos { it }
            while (true) {
                withInfiniteAnimationFrameNanos { now -> time.doubleValue = (now - start) / NANOS_PER_SECOND }
            }
        }
    }
    return time
}

/** Wspólne rachunki warstw nieba: skalowanie liczby elementów z rozmiarem pola. */
internal object SkyField {
    /** Powierzchnia ekranu telefonu (dp²), dla której liczby elementów scen są dobrane. */
    const val PHONE_AREA = 450f * 990f

    /** Liczba elementów dla pola [width] × [height] dp, gdy na ekranie telefonu ma ich być [phoneCount]. */
    fun countFor(phoneCount: Int, width: Float, height: Float): Int =
        (phoneCount * (width * height / PHONE_AREA)).roundToInt().coerceIn(0, phoneCount * MAX_SCALE)

    private const val MAX_SCALE = 3
}

internal fun Random.between(range: ClosedFloatingPointRange<Double>): Double =
    range.start + nextDouble() * (range.endInclusive - range.start)

/** Reszta z dzielenia zawsze w przedziale [0, period). */
@PublishedApi
internal fun wrap(value: Double, period: Double): Double = value - floor(value / period) * period

private const val NANOS_PER_SECOND = 1_000_000_000.0
