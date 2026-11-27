package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.exp
import kotlin.random.Random

/**
 * Błyskawice burzy: rozbłyska jedno z kilku miejsc w górnej części nieba — za każdym razem inne niż
 * poprzednio. Błysk ([DURATION]) to krótka poświata w chmurach z cienkim zygzakiem pioruna
 * i drugim, słabszym mignięciem chwilę po pierwszym; po zgaśnięciu niebo jest ciemne przez [PAUSE],
 * potem następny błysk.
 * Harmonogram jest stały (z ziarna) i powtarza się bez przerw co [cycle] sekund; przed pierwszym
 * uderzeniem ([FIRST_STRIKE]) nic nie błyska, więc nieruchome tło (wyłączone animacje) jest
 * spokojne. Czysty Kotlin, bez Androida.
 *
 * @param width szerokość pola w dp
 * @param height wysokość pola w dp
 * @param clearTop dolna krawędź paska tytułu w dp od góry pola; błyski są pod nią
 */
class LightningStorm(val width: Float, val height: Float, val clearTop: Float = 0f, seed: Int = 3) {

    /** Punkt na zygzaku pioruna, w dp. */
    data class Point(val x: Float, val y: Float)

    /** Uderzenie: początek (s od pierwszego uderzenia cyklu), miejsce i ziarno kształtu pioruna. */
    class Strike(val start: Double, val spot: Int, val shape: Int)

    /** Miejsca błysków (dp) — rozrzucone w górnej części nieba pod paskiem tytułu, w chmurach. */
    val spots: List<Point> = SPOTS.map { (fx, fy) -> Point(fx * width, clearTop + fy * (height - clearTop).coerceAtLeast(0f)) }

    val strikes: List<Strike>

    /** Długość powtarzającego się harmonogramu (s). */
    val cycle: Double

    init {
        val random = Random(seed)
        val order = mutableListOf<Int>()
        repeat(STRIKES) { index ->
            // Za każdym razem inne miejsce niż poprzednio — błyski wędrują po niebie; ostatnie
            // także inne niż pierwsze, bo po nim harmonogram zaczyna się od nowa.
            val taken = setOfNotNull(order.lastOrNull(), order.firstOrNull().takeIf { index == STRIKES - 1 })
            val free = spots.indices.filterNot { it in taken }
            order += free[random.nextInt(free.size)]
        }
        strikes = order.mapIndexed { index, spot -> Strike(index * INTERVAL, spot, random.nextInt()) }
        cycle = STRIKES * INTERVAL
    }

    /** Uderzenie trwające w chwili [timeSeconds] i jego jasność (0–1); `null`, gdy nic nie błyska. */
    fun activeAt(timeSeconds: Double): Pair<Strike, Float>? {
        forActiveAt(timeSeconds) { _, strike, brightness -> return strike to brightness }
        return null
    }

    internal inline fun forActiveAt(
        timeSeconds: Double,
        action: (index: Int, strike: Strike, brightness: Float) -> Unit,
    ) {
        if (timeSeconds < FIRST_STRIKE) return
        val local = wrap(timeSeconds - FIRST_STRIKE, cycle)
        val index = strikes.indexOfLast { it.start <= local }
        if (index < 0) return
        val strike = strikes[index]
        val since = local - strike.start
        if (since >= DURATION) return
        action(index, strike, flash(since))
    }

    /**
     * Zygzak pioruna uderzenia [strike]: od miejsca błysku w dół, z jedną krótką odnogą.
     * Każde uderzenie ma inny kształt.
     */
    fun bolt(strike: Strike): List<List<Point>> {
        val random = Random(strike.shape)
        val origin = spots[strike.spot]
        val main = mutableListOf(origin)
        repeat(random.nextInt(6, 10)) {
            val last = main.last()
            main += Point(last.x + random.between(-14.0..14.0).toFloat(), last.y + random.between(10.0..20.0).toFloat())
        }
        val fork = main[random.nextInt(2, main.size - 2)]
        val side = if (random.nextBoolean()) 1 else -1
        val branch = mutableListOf(fork)
        repeat(3) {
            val last = branch.last()
            branch += Point(last.x + side * random.between(6.0..16.0).toFloat(), last.y + random.between(8.0..14.0).toFloat())
        }
        return listOf(main, branch)
    }

    companion object {
        /** Pierwszy błysk po tylu sekundach od pojawienia się tła. */
        const val FIRST_STRIKE = 1.5

        /** Czas jednego uderzenia razem z drugim mignięciem i wygasaniem (s). */
        const val DURATION = 0.7

        /** Ciemność między zgaśnięciem błysku a pojawieniem się następnego (s). */
        const val PAUSE = 0.8

        /** Odstęp między początkami kolejnych uderzeń: błysk i ciemność po nim (s). */
        const val INTERVAL = DURATION + PAUSE

        private const val STRIKES = 24

        /**
         * Miejsca błysków jako ułamki szerokości pola i wysokości nieba pod paskiem tytułu — po
         * bokach nagłówka, z dala od dużej temperatury pośrodku, żeby piorun nie przecinał napisów.
         */
        private val SPOTS = listOf(0.15f to 0.04f, 0.83f to 0.03f, 0.9f to 0.14f, 0.1f to 0.19f, 0.25f to 0.08f)

        /**
         * Jasność błysku [since] sekund od początku uderzenia: szybki rozbłysk i wygasanie,
         * a po chwili drugie, słabsze mignięcie — jak prawdziwa błyskawica.
         */
        fun flash(since: Double): Float {
            if (since < 0 || since >= DURATION) return 0f
            return maxOf(pulse(since, at = 0.0, peak = 1.0), pulse(since, at = 0.18, peak = 0.6)).toFloat().coerceAtMost(1f)
        }

        private fun pulse(since: Double, at: Double, peak: Double): Double {
            val local = since - at
            return when {
                local < 0 -> 0.0
                local < RISE -> peak * local / RISE
                else -> peak * exp(-(local - RISE) / DECAY)
            }
        }

        private const val RISE = 0.04
        private const val DECAY = 0.09
    }
}

/**
 * Delikatne błyskawice nad burzowym niebem: poświata w chmurach i cienki piorun, raz w jednym,
 * raz w innym miejscu.
 *
 * @param time czas animacji w sekundach ([rememberSkyTime]), czytany dopiero przy rysowaniu
 * @param clearTop dolna krawędź paska tytułu od góry warstwy; nad nią nie błyska
 */
@Composable
fun Lightning(time: () -> Double, modifier: Modifier = Modifier, clearTop: Dp = 0.dp) {
    Spacer(
        modifier.drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val storm = LightningStorm(size.width / density, size.height / density, clearTop.value)
            val glowRadius = GLOW_RADIUS.toPx()
            val spotCenters = storm.spots.map { spot -> Offset(spot.x * density, spot.y * density) }
            val glows = spotCenters.map { center ->
                Brush.radialGradient(
                    0f to FLASH_LIGHT.copy(alpha = GLOW_ALPHA),
                    0.4f to FLASH_LIGHT.copy(alpha = GLOW_ALPHA * 0.45f),
                    1f to FLASH_LIGHT.copy(alpha = 0f),
                    center = center,
                    radius = glowRadius,
                )
            }
            val haloWidth = BOLT_HALO.toPx()
            val halo = Stroke(width = haloWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val core = Stroke(width = BOLT_CORE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val calm = HeaderCalm(size.width, this, clearTop, HeaderCalm.FLASH_STRENGTH)
            val pad = haloWidth / 2f + 2f
            val glowPad = glowRadius + 2f
            // Zbiór 24 uderzeń jest stały — ścieżki i ich obszary rysowania powstają raz.
            val strikes = storm.strikes.map { strike ->
                val bolt = Path().apply {
                    storm.bolt(strike).forEach { line ->
                        moveTo(line[0].x * density, line[0].y * density)
                        for (i in 1 until line.size) lineTo(line[i].x * density, line[i].y * density)
                    }
                }
                val center = spotCenters[strike.spot]
                val boltBounds = bolt.getBounds()
                val layerBounds = Rect(
                    left = minOf(center.x - glowPad, boltBounds.left - pad).coerceIn(0f, size.width),
                    top = minOf(center.y - glowPad, boltBounds.top - pad).coerceIn(0f, size.height),
                    right = maxOf(center.x + glowPad, boltBounds.right + pad).coerceIn(0f, size.width),
                    bottom = maxOf(center.y + glowPad, boltBounds.bottom + pad).coerceIn(0f, size.height),
                )
                CachedStrike(bolt, layerBounds)
            }
            val layerPaint = Paint()
            onDrawBehind {
                storm.forActiveAt(time()) { index, strike, brightness ->
                    val cached = strikes[index]
                    if (cached.bounds.isEmpty) return@forActiveAt
                    // Osobny bufor (dla DstOut w HeaderCalm) tylko w trakcie błysku i tylko na jego obszarze.
                    drawContext.canvas.withSaveLayer(cached.bounds, layerPaint) {
                        drawCircle(glows[strike.spot], radius = glowRadius, center = spotCenters[strike.spot], alpha = brightness)
                        drawPath(cached.bolt, FLASH_LIGHT, alpha = brightness * BOLT_HALO_ALPHA, style = halo)
                        drawPath(cached.bolt, FLASH_LIGHT, alpha = brightness * BOLT_CORE_ALPHA, style = core)
                        // Pod napisami nagłówka błysk słabszy — nie rozjaśnia tła za białymi napisami.
                        with(calm) { apply() }
                    }
                }
            }
        },
    )
}

private class CachedStrike(val bolt: Path, val bounds: Rect)

/** Chłodna biel błyskawicy. */
private val FLASH_LIGHT = Color(0xFFE6ECFF)

private val GLOW_RADIUS = 150.dp
private const val GLOW_ALPHA = 0.22f

private val BOLT_CORE = 1.4.dp
private val BOLT_HALO = 5.dp
private const val BOLT_CORE_ALPHA = 0.6f
private const val BOLT_HALO_ALPHA = 0.18f
