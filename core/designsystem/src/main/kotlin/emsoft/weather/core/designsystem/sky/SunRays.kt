package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tan

/**
 * Puls słońca na bezchmurnym niebie — czysta matematyka, bez Androida. Poświata i promienie
 * oddychają z okresem [PERIOD]; sąsiednie promienie w przeciwfazie, więc światło lekko się mieni,
 * zamiast mrugać całością. Całość obraca się bardzo powoli (jeden obrót na [ROTATION_PERIOD]).
 */
object SunPulse {
    /** Okres pulsu (s). */
    const val PERIOD = 6.0

    /** Czas jednego obrotu promieni (s). */
    const val ROTATION_PERIOD = 240.0

    const val RAYS = 12

    /** Najsłabszy moment pulsu względem pełnej jasności. */
    const val MIN_BRIGHTNESS = 0.75f

    /** Wydłużenie i skrócenie promienia w pulsie (ułamek długości). */
    const val LENGTH_SWING = 0.04f

    /** Puls promienia [ray] w chwili [timeSeconds], od −1 do 1. */
    fun wave(ray: Int, timeSeconds: Double): Float {
        val phase = if (ray % 2 == 0) 0.0 else PI
        return sin(2 * PI * timeSeconds / PERIOD + phase).toFloat()
    }

    /** Jasność promienia względem pełnej: od [MIN_BRIGHTNESS] do 1. */
    fun rayBrightness(ray: Int, timeSeconds: Double): Float = rayBrightnessFor(wave(ray, timeSeconds))

    /** Długość promienia względem bazowej: 1 ± [LENGTH_SWING]. */
    fun rayLength(ray: Int, timeSeconds: Double): Float = rayLengthFor(wave(ray, timeSeconds))

    /** Jasność poświaty względem pełnej — oddycha razem z parzystymi promieniami, łagodniej. */
    fun glowBrightness(timeSeconds: Double): Float = glowBrightnessFor(wave(0, timeSeconds))

    internal fun rayBrightnessFor(wave: Float): Float = MIN_BRIGHTNESS + (1 - MIN_BRIGHTNESS) * (wave + 1) / 2

    internal fun rayLengthFor(wave: Float): Float = 1 + LENGTH_SWING * wave

    internal fun glowBrightnessFor(wave: Float): Float = 0.9f + 0.1f * wave

    /** Obrót wszystkich promieni w stopniach, od 0 do 360. */
    fun rotation(timeSeconds: Double): Float = (wrap(timeSeconds, ROTATION_PERIOD) / ROTATION_PERIOD * 360).toFloat()
}

/**
 * Słońce bezchmurnego dnia: ciepła poświata w prawym górnym rogu (środek tuż za krawędzią)
 * i smukłe promienie, które delikatnie pulsują i bardzo powoli się obracają.
 *
 * @param time czas animacji w sekundach ([rememberSkyTime]), czytany dopiero przy rysowaniu
 */
@Composable
fun SunRays(time: () -> Double, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val center = Offset(size.width - SUN_INSET_END.toPx(), -SUN_INSET_TOP.toPx())
            val glowRadius = GLOW_RADIUS.toPx()
            val glow = Brush.radialGradient(
                0f to SUN_LIGHT.copy(alpha = GLOW_ALPHA),
                0.45f to SUN_LIGHT.copy(alpha = GLOW_ALPHA * 0.45f),
                1f to SUN_LIGHT.copy(alpha = 0f),
                center = center,
                radius = glowRadius,
            )
            // Promień to wąski klin od środka słońca, skierowany w prawo; wystarczą dwa kształty
            // (długi parzysty i krótki nieparzysty) obracane w pętli.
            val tanHalfAngle = tan(Math.toRadians(RAY_HALF_ANGLE)).toFloat()
            fun rayVisual(lengthPx: Float, alpha: Float): Pair<Path, Brush> {
                val halfWidth = lengthPx * tanHalfAngle
                val path = Path().apply {
                    moveTo(center.x, center.y)
                    lineTo(center.x + lengthPx, center.y - halfWidth)
                    lineTo(center.x + lengthPx, center.y + halfWidth)
                    close()
                }
                val brush = Brush.radialGradient(
                    0f to SUN_LIGHT.copy(alpha = alpha),
                    1f to SUN_LIGHT.copy(alpha = 0f),
                    center = center,
                    radius = lengthPx,
                )
                return path to brush
            }
            val (longPath, longBrush) = rayVisual(LONG_RAY.toPx(), LONG_RAY_ALPHA)
            val (shortPath, shortBrush) = rayVisual(SHORT_RAY.toPx(), SHORT_RAY_ALPHA)
            val angleStep = 360f / SunPulse.RAYS
            onDrawBehind {
                val now = time()
                val evenWave = SunPulse.wave(0, now)
                val oddWave = -evenWave
                val evenStretch = SunPulse.rayLengthFor(evenWave)
                val oddStretch = SunPulse.rayLengthFor(oddWave)
                val evenBrightness = SunPulse.rayBrightnessFor(evenWave)
                val oddBrightness = SunPulse.rayBrightnessFor(oddWave)
                drawCircle(glow, radius = glowRadius, center = center, alpha = SunPulse.glowBrightnessFor(evenWave))
                val turn = SunPulse.rotation(now)
                for (index in 0 until SunPulse.RAYS) {
                    val even = index % 2 == 0
                    val stretch = if (even) evenStretch else oddStretch
                    rotate(turn + index * angleStep, pivot = center) {
                        scale(stretch, stretch, pivot = center) {
                            drawPath(
                                path = if (even) longPath else shortPath,
                                brush = if (even) longBrush else shortBrush,
                                alpha = if (even) evenBrightness else oddBrightness,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Ciepła biel słońca. */
private val SUN_LIGHT = Color(0xFFFFF4D6)

/** Środek słońca: tyle od prawej krawędzi i tyle nad górną. */
private val SUN_INSET_END = 40.dp
private val SUN_INSET_TOP = 24.dp

private val GLOW_RADIUS = 160.dp
private const val GLOW_ALPHA = 0.45f

private val LONG_RAY = 320.dp
private val SHORT_RAY = 240.dp
private const val LONG_RAY_ALPHA = 0.18f
private const val SHORT_RAY_ALPHA = 0.10f

/** Połowa kąta rozwarcia klina promienia (stopnie). */
private const val RAY_HALF_ANGLE = 2.2
