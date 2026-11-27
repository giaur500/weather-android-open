package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/**
 * Gwiazdy nocnego nieba — wszystkie rysuje aplikacja (na obrazach nieba ich nie ma), więc
 * każda migocze: jasność płynnie spada do [DIM_SHARE] własnej i wraca, każda w swoim rytmie
 * ([PERIOD]). Część gwiazd ([FLARE_SHARE]) w szczycie rozbłyska: rośnie, jaśnieje do pełnej
 * bieli i dostaje poświatę z krzyżykiem. Rozkład jak na dawnych obrazach: górne [SKY_SHARE]
 * wysokości, różne wielkości i jasności. Czysty Kotlin, bez Androida.
 *
 * @param width szerokość pola w dp
 * @param height wysokość pola w dp
 */
class StarField(count: Int, val width: Float, val height: Float, seed: Int = 11) {

    /**
     * Gwiazda: położenie i promień w dp, jasność własna, okres (s) i faza migotania,
     * oraz czy w szczycie rozbłyska.
     */
    class Star(
        val x: Float,
        val y: Float,
        val radius: Float,
        val brightness: Float,
        val period: Double,
        val phase: Double,
        val flares: Boolean,
    ) {
        /** Migotanie w chwili [timeSeconds]: 0 — najciemniej, 1 — najjaśniej. */
        fun waveAt(timeSeconds: Double): Float =
            ((1 - cos(2 * PI * timeSeconds / period + phase)) / 2).toFloat()

        /**
         * Rozbłysk w chwili [timeSeconds], od 0 do 1: tylko gwiazdy rozbłyskujące, tylko blisko
         * szczytu migotania — krótko, potem gwiazda przygasa.
         */
        fun flareAt(timeSeconds: Double): Float = flareFor(waveAt(timeSeconds))

        /** Jasność w chwili [timeSeconds]: od [DIM_SHARE] jasności własnej do własnej, w rozbłysku do 1. */
        fun alphaAt(timeSeconds: Double): Float {
            val wave = waveAt(timeSeconds)
            return alphaFor(wave, flareFor(wave))
        }

        /** Promień w chwili [timeSeconds] — w rozbłysku gwiazda rośnie. */
        fun radiusAt(timeSeconds: Double): Float = radiusFor(flareAt(timeSeconds))

        internal fun flareFor(wave: Float): Float {
            if (!flares) return 0f
            val normalized = ((wave - FLARE_FROM) / (1 - FLARE_FROM)).coerceAtLeast(0f)
            return normalized * normalized
        }

        internal fun alphaFor(wave: Float, flare: Float): Float {
            val twinkle = brightness * (DIM_SHARE + (1 - DIM_SHARE) * wave)
            return twinkle + (1 - twinkle) * flare
        }

        internal fun radiusFor(flare: Float): Float = radius * (1 + (FLARE_GROWTH - 1) * flare)
    }

    val stars: List<Star> = Random(seed).let { random ->
        List(count.coerceAtLeast(0)) {
            Star(
                x = random.nextFloat() * width,
                y = random.nextFloat() * height * SKY_SHARE,
                radius = random.between(RADIUS).toFloat(),
                brightness = random.between(BRIGHTNESS).toFloat(),
                period = random.between(PERIOD),
                phase = random.nextDouble() * 2 * PI,
                flares = random.nextDouble() < FLARE_SHARE,
            )
        }
    }

    /** Położenie, promień i jasność wszystkich gwiazd naraz — do testów. */
    fun at(timeSeconds: Double): List<Particle> = stars.map { star ->
        val wave = star.waveAt(timeSeconds)
        val flare = star.flareFor(wave)
        Particle(star.x, star.y, star.radiusFor(flare), star.alphaFor(wave, flare))
    }

    companion object {
        /** Gwiazdy zajmują taką górną część wysokości pola (niżej nocne obrazy rozjaśniają się). */
        const val SKY_SHARE = 0.7f

        /** Najciemniejszy moment migotania względem jasności własnej gwiazdy. */
        const val DIM_SHARE = 0.25f

        /** Taka część gwiazd w szczycie migotania rozbłyska. */
        const val FLARE_SHARE = 0.15

        /** Rozbłysk zaczyna się, gdy migotanie przekroczy taki próg. */
        const val FLARE_FROM = 0.7f

        /** Tyle razy rośnie gwiazda w szczycie rozbłysku. */
        const val FLARE_GROWTH = 1.6f

        /** Promień w dp — jak gwiazdy z dawnych obrazów (0,7–1,8 px obrazu 540 px). */
        val RADIUS = 0.6..1.5

        /** Jasność własna — jak na dawnych obrazach (90–255 z kryciem 0,9). */
        val BRIGHTNESS = 0.35..0.9

        /** Okres migotania jednej gwiazdy (s). */
        val PERIOD = 2.5..7.0
    }
}

/**
 * Migoczące gwiazdy nad nocnym niebem. Gwiazdy rozbłyskujące w szczycie dostają miękką
 * poświatę i cienki krzyżyk, a potem przygasają.
 *
 * @param phoneCount liczba gwiazd na ekranie telefonu; na innych rozmiarach proporcjonalnie
 * @param time czas animacji w sekundach ([rememberSkyTime]), czytany dopiero przy rysowaniu
 */
@Composable
fun TwinklingStars(phoneCount: Int, time: () -> Double, modifier: Modifier = Modifier) {
    if (phoneCount <= 0) return
    Spacer(
        modifier.drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val widthDp = size.width / density
            val heightDp = size.height / density
            val field = StarField(SkyField.countFor(phoneCount, widthDp, heightDp), widthDp, heightDp)
            val centers = field.stars.map { Offset(it.x * density, it.y * density) }
            val halos = field.stars.mapIndexed { index, star ->
                if (!star.flares) {
                    null
                } else {
                    Brush.radialGradient(
                        colors = listOf(Color.White, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        center = centers[index],
                        radius = star.radius * HALO_SCALE * density,
                    )
                }
            }
            val glintWidth = GLINT_WIDTH.toPx()
            onDrawBehind {
                val now = time()
                field.stars.forEachIndexed { index, star ->
                    val center = centers[index]
                    val wave = star.waveAt(now)
                    val flare = star.flareFor(wave)
                    val halo = halos[index]
                    if (halo != null && flare > VISIBLE) {
                        drawCircle(halo, radius = star.radius * HALO_SCALE * density, center = center, alpha = flare * HALO_ALPHA)
                        val arm = star.radius * GLINT_SCALE * density * flare
                        val glint = Color.White.copy(alpha = flare * GLINT_ALPHA)
                        drawLine(glint, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), glintWidth, StrokeCap.Round)
                        drawLine(glint, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), glintWidth, StrokeCap.Round)
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = star.alphaFor(wave, flare)),
                        radius = star.radiusFor(flare) * density,
                        center = center,
                    )
                }
            }
        },
    )
}

/** Poświata rozbłysku: promień względem gwiazdy i krycie w szczycie. */
private const val HALO_SCALE = 5f
private const val HALO_ALPHA = 0.5f

/** Krzyżyk rozbłysku: długość ramienia względem gwiazdy, krycie w szczycie i grubość. */
private const val GLINT_SCALE = 6f
private const val GLINT_ALPHA = 0.55f
private val GLINT_WIDTH = 0.8.dp

/** Poniżej takiego rozbłysku poświata i krzyżyk są niewidoczne — nie rysujemy ich. */
private const val VISIBLE = 0.02f
