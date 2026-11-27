package emsoft.weather.core.designsystem.sky

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Mgła: płaskie, bardzo rozmyte plamy bez brzegów, jaśniejsze i gęstsze, na całej wysokości.
 * Płyną poziomo w prawo wolniej niż chmury, a każda powoli gęstnieje i rzednie. Plama, która
 * wyjdzie za prawą krawędź (razem z rozmytym brzegiem), wraca zza lewej — bez skoków.
 * Czysty Kotlin, bez Androida.
 *
 * @param width szerokość pola w dp
 * @param height wysokość pola w dp
 * @param clearTop dolna krawędź paska tytułu w dp od góry pola; plamy leżą pod nią
 */
class FogDrift(count: Int, val width: Float, val height: Float, val clearTop: Float = 0f, seed: Int = 5) {

    /**
     * Plama: położenie startowe środka, wysokość, kłęby, rozmycie brzegu (dp), odcień
     * ([LIGHT] albo [DARK]), krycie, prędkość (dp/s) oraz okres i faza falowania gęstości.
     */
    class Patch(
        val startX: Double,
        val y: Float,
        val size: Float,
        val puffs: List<Puff>,
        val blur: Float,
        val tone: Int,
        val opacity: Float,
        val speed: Double,
        val breathPeriod: Double,
        val breathPhase: Double,
    ) {
        /** Połowa szerokości razem z rozmytym brzegiem — dalej plamy już nie widać. */
        val reachX: Float = puffs.halfWidth() + BLUR_REACH * blur

        /** Połowa wysokości razem z rozmytym brzegiem. */
        val reachY: Float = puffs.halfHeight() + BLUR_REACH * blur
    }

    val patches: List<Patch> = Random(seed).let { random ->
        List(count.coerceAtLeast(0)) {
            val size = random.between(SIZE)
            val depth = (size - SIZE.start) / (SIZE.endInclusive - SIZE.start)
            val puffs = random.puffs(random.nextInt(4, 8), size, flat = true)
            val reach = puffs.halfWidth() + BLUR_REACH * SOFTNESS * size
            Patch(
                startX = random.nextDouble() * (width + 2 * reach) - reach,
                y = (clearTop + random.nextDouble() * (height - clearTop).coerceAtLeast(0f)).toFloat(),
                size = size.toFloat(),
                puffs = puffs,
                blur = (SOFTNESS * size).toFloat(),
                tone = if (random.nextDouble() < DARK_SHARE) DARK else LIGHT,
                opacity = random.between(OPACITY).toFloat(),
                speed = SPEED.start + depth * (SPEED.endInclusive - SPEED.start),
                breathPeriod = random.between(BREATH_PERIOD),
                breathPhase = random.nextDouble() * 2 * PI,
            )
        }
            // Dalsze (mniejsze) najpierw, bliższe na wierzchu.
            .sortedBy { it.size }
    }

    /** Środek plamy w poziomie w chwili [timeSeconds]; między −reachX a width + reachX. */
    fun xAt(patch: Patch, timeSeconds: Double): Float {
        val span = width + 2.0 * patch.reachX
        return (wrap(patch.startX + patch.reachX + patch.speed * timeSeconds, span) - patch.reachX).toFloat()
    }

    /** Krycie plamy w chwili [timeSeconds]: powoli faluje między [1 − BREATH] a 1 krycia własnego. */
    fun opacityAt(patch: Patch, timeSeconds: Double): Float {
        val wave = (1 + sin(2 * PI * timeSeconds / patch.breathPeriod + patch.breathPhase)) / 2
        return patch.opacity * (1 - BREATH + BREATH * wave).toFloat()
    }

    /** Położenie wszystkich plam naraz — do testów; `size` to rozmiar plamy, `alpha` — krycie. */
    fun at(timeSeconds: Double): List<Particle> =
        patches.map { Particle(xAt(it, timeSeconds), it.y, it.size, opacityAt(it, timeSeconds)) }

    companion object {
        const val LIGHT = 0
        const val DARK = 1

        /** Liczba plam na ekranie telefonu. */
        const val PHONE_COUNT = 7

        /** Rozmiar plamy (dp) — plama ma do ok. dwóch rozmiarów szerokości. */
        val SIZE = 160.0..260.0

        /** Rozmycie brzegu względem rozmiaru — mocne, plama nie ma krawędzi. */
        const val SOFTNESS = 0.16

        /** Prędkość (dp/s) — wolniej niż chmury. */
        val SPEED = 3.0..6.0

        /** O tyle (względnie) rzednie plama w najrzadszym momencie. */
        const val BREATH = 0.35

        private const val DARK_SHARE = 0.35
        private val OPACITY = 0.7..1.0
        private val BREATH_PERIOD = 10.0..18.0
    }
}

/**
 * Plamy mgły płynące poziomo w tle. Każda plama jest raz rysowana do małej bitmapy, a potem tylko
 * przesuwana. Pod nagłówkiem warstwa jest przerzedzona ([HeaderCalm]), a nad dolną krawędzią
 * paska tytułu nie ma jej wcale.
 *
 * @param night odcienie nocne, inaczej dzienne
 * @param time czas animacji w sekundach ([rememberSkyTime]), czytany dopiero przy rysowaniu
 * @param clearTop dolna krawędź paska tytułu od góry warstwy
 */
@Composable
fun DriftingFog(night: Boolean, time: () -> Double, modifier: Modifier = Modifier, clearTop: Dp = 0.dp) {
    Spacer(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                val widthDp = size.width / density
                val heightDp = size.height / density
                val fog = FogDrift(SkyField.countFor(FogDrift.PHONE_COUNT, widthDp, heightDp), widthDp, heightDp, clearTop.value)
                val tones = if (night) NIGHT_TONES else DAY_TONES
                val scale = density * RESOLUTION
                val sprites = fog.patches.map { patch ->
                    val sprite = patchSprite(patch, tones[patch.tone], scale)
                    FogSprite(
                        image = sprite,
                        srcSize = IntSize(sprite.width, sprite.height),
                        dstSize = IntSize((patch.reachX * 2 * density).roundToInt(), (patch.reachY * 2 * density).roundToInt()),
                        topPx = (patch.y - patch.reachY) * density,
                    )
                }
                val calm = HeaderCalm(size.width, this, clearTop)
                onDrawBehind {
                    val now = time()
                    fog.patches.forEachIndexed { index, patch ->
                        val sprite = sprites[index]
                        translate((fog.xAt(patch, now) - patch.reachX) * density, sprite.topPx) {
                            drawImage(
                                image = sprite.image,
                                srcOffset = IntOffset.Zero,
                                srcSize = sprite.srcSize,
                                dstSize = sprite.dstSize,
                                alpha = fog.opacityAt(patch, now),
                            )
                        }
                    }
                    with(calm) { apply() }
                }
            },
    )
}

private class FogSprite(
    val image: ImageBitmap,
    val srcSize: IntSize,
    val dstSize: IntSize,
    val topPx: Float,
)

/** Jasny i ciemny odcień mgły (z pełnym kryciem) — z palety obrazów mgły. */
private val DAY_TONES = listOf(Color.White.copy(alpha = 0.6f), Color(0xFF969EA8).copy(alpha = 0.3f))
private val NIGHT_TONES = listOf(Color(0xFF7A808C).copy(alpha = 0.45f), Color(0xFF181B22).copy(alpha = 0.4f))

private fun patchSprite(patch: FogDrift.Patch, color: Color, scale: Float): ImageBitmap {
    val width = ceil(patch.reachX * 2 * scale).toInt().coerceAtLeast(1)
    val height = ceil(patch.reachY * 2 * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bitmap).drawSoftShape(patch.reachX, patch.reachY, patch.puffs, patch.blur, color, scale)
    return bitmap.asImageBitmap()
}

/** Rozdzielczość bitmap mgły względem ekranu — rozmyte plamy jej nie potrzebują więcej. */
private const val RESOLUTION = 0.25f
