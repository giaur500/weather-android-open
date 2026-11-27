package emsoft.weather.core.designsystem.sky

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Zachmurzenie jako tło: poziome ławice dużych, bladych kłębów przez całą szerokość nieba,
 * jedna nad drugą. Kłęby mają jaśniejsze wierzchołki i miękko zanikają ku dołowi, a niżej
 * leżące ławice zachodzą na wyższe.
 *
 * @param rows położenie ławic względem najwyższej, jako ułamki wysokości nieba pod paskiem tytułu;
 *   najwyższa (0) leży tuż pod paskiem
 * @param coverage jaka część długości ławicy jest zachmurzona; 1 — ciągła, mniej — z prześwitami
 */
enum class CloudCover(val rows: List<Double>, val coverage: Double) {
    /** Częściowe zachmurzenie: dwie ławice z prześwitami błękitu. */
    PARTLY(rows = listOf(0.0, 0.26), coverage = 0.5),

    /** Całe niebo zachmurzone: cztery ciągłe ławice jedna pod drugą. */
    OVERCAST(rows = listOf(0.0, 0.19, 0.38, 0.57), coverage = 1.0),
}

/**
 * Ławice chmur płynące poziomo w prawo, każda ze swoją prędkością: wyższe są „dalej" i płyną
 * wolniej. Ławica to pas długości [tileWidth], który powtarza się bez szwu — przesuwa się bez
 * końca i bez skoków. Granica chmur (wierzchołki najwyższej ławicy razem z rozmytym brzegiem)
 * zawsze wypada pod paskiem tytułu ([clearTop]). Czysty Kotlin, bez Androida.
 *
 * @param width szerokość pola w dp
 * @param height wysokość pola w dp
 * @param clearTop dolna krawędź paska tytułu w dp od góry pola; nad nią chmur nie ma
 */
class CloudDeck(val cover: CloudCover, val width: Float, val height: Float, val clearTop: Float = 0f, seed: Int = 9) {

    /**
     * Ławica: podstawa wierzchołków (dp od góry), kłęby (`dx` — położenie w pasie, `dy` —
     * względem podstawy), głębokość zanikania pod podstawą, rozmycie brzegu (dp) i prędkość (dp/s).
     */
    class Bank(val baseline: Float, val puffs: List<Puff>, val depth: Float, val blur: Float, val speed: Double) {
        /** Najwyższy punkt wierzchołków, w dp od góry pola. */
        val top: Float = puffs.minOf { baseline + it.dy - it.ry }
    }

    /** Długość pasa ławicy (dp) — dwie szerokości pola, więc wzór się nie powtarza na ekranie. */
    val tileWidth: Float = max(2 * width, MIN_TILE)

    val banks: List<Bank> = Random(seed).let { random ->
        val unit = width.coerceAtLeast(MIN_UNIT)
        val blur = (BLUR * unit).toFloat()
        val rows = cover.rows.map { row -> row to rowPuffs(random, unit) }
        // Ile ławica razem z rozmytym brzegiem wystaje ponad podstawę wierzchołków.
        fun rise(puffs: List<Puff>) = puffs.maxOf { it.ry - it.dy } + BLUR_REACH * blur
        val highest = clearTop + EDGE_GAP + rise(rows.first().second)
        val sky = (height - clearTop).coerceAtLeast(0f)
        rows.mapIndexed { index, (row, puffs) ->
            // Najwyższa tuż pod paskiem tytułu, niższe w odstępach z [CloudCover.rows] — i żadna
            // ponad pasek, także na niskim ekranie, gdzie odstępy są małe.
            val baseline = maxOf(highest + (row * sky).toFloat(), clearTop + EDGE_GAP + rise(puffs))
            Bank(baseline, puffs, depth = (DEPTH * unit).toFloat(), blur = blur, speed = SPEED_FAR + index * SPEED_STEP)
        }
    }

    /** Przesunięcie pasa ławicy w chwili [timeSeconds], od 0 do [tileWidth]. */
    fun offsetAt(bank: Bank, timeSeconds: Double): Float = wrap(bank.speed * timeSeconds, tileWidth.toDouble()).toFloat()

    /**
     * Wierzchołki ławicy: kłęby co kawałek wzdłuż pasa, różnej wielkości i wysokości. Przy
     * niepełnym zachmurzeniu kłęby tworzą skupiska rozdzielone prześwitami.
     */
    private fun rowPuffs(random: Random, unit: Float): List<Puff> {
        val puffs = mutableListOf<Puff>()
        val continuous = cover.coverage >= 1.0
        // Ciągła ławica zaczyna się od zera — kłąb na końcu pasa zachodzi wtedy na pierwszy i nie ma szwu.
        var x = if (continuous) 0.0 else random.nextDouble() * unit * 0.3
        var cloudLeft = if (continuous) Double.MAX_VALUE else random.between(CLUSTER) * unit
        while (x < tileWidth) {
            if (cloudLeft <= 0) {
                // Prześwit, potem następne skupisko.
                x += random.between(GAP) * unit * (1 - cover.coverage) / cover.coverage
                cloudLeft = random.between(CLUSTER) * unit
                continue
            }
            val radius = random.between(PUFF_RADIUS) * unit
            puffs += Puff(
                dx = x.toFloat(),
                dy = (random.between(-0.35..0.35) * radius).toFloat(),
                rx = radius.toFloat(),
                ry = radius.toFloat(),
            )
            val step = radius * random.between(0.55..0.9)
            x += step
            cloudLeft -= step
        }
        return puffs
    }

    companion object {
        /** Promień kłębu względem szerokości pola. */
        val PUFF_RADIUS = 0.07..0.16

        /** Długość skupiska i prześwitu (względem szerokości pola) przy niepełnym zachmurzeniu. */
        private val CLUSTER = 0.6..1.0
        private val GAP = 0.8..1.2

        /** Na jaką głębokość pod wierzchołkami ławica zanika (względem szerokości pola). */
        private const val DEPTH = 0.3

        /** Rozmycie brzegu (względem szerokości pola) — miękkie, bez ostrych krawędzi. */
        private const val BLUR = 0.03

        /** Prędkość najwyższej ławicy i przyrost na każdą niższą (dp/s). */
        const val SPEED_FAR = 2.5
        const val SPEED_STEP = 1.2

        /** Odstęp granicy chmur od dolnej krawędzi paska tytułu (dp). */
        const val EDGE_GAP = 8f

        private const val MIN_TILE = 600f
        private const val MIN_UNIT = 300f
    }
}

/**
 * Chmury jako płynące tło nieba. Każda ławica jest raz rysowana do pasa-bitmapy (jaśniejsze
 * wierzchołki zanikające w dół i lekki cień pod spodem), a potem tylko przesuwana. Pod
 * nagłówkiem warstwa jest przerzedzona ([HeaderCalm]), żeby napisy zostały czytelne, a nad
 * dolną krawędzią paska tytułu nie ma jej wcale.
 *
 * @param night odcienie nocne (stonowane), inaczej dzienne
 * @param time czas animacji w sekundach ([rememberSkyTime]), czytany dopiero przy rysowaniu
 * @param clearTop dolna krawędź paska tytułu od góry warstwy
 */
@Composable
fun DriftingClouds(
    cover: CloudCover,
    night: Boolean,
    time: () -> Double,
    modifier: Modifier = Modifier,
    clearTop: Dp = 0.dp,
) {
    Spacer(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                val deck = CloudDeck(cover, size.width / density, size.height / density, clearTop.value)
                val palette = palette(cover, night)
                val scale = density * RESOLUTION
                val tileWidthPx = deck.tileWidth * density
                val dstWidth = tileWidthPx.roundToInt()
                val tiles = deck.banks.map { bank ->
                    val (image, top) = bankTile(bank, deck.tileWidth, palette, scale)
                    BankTile(
                        image = image,
                        srcSize = IntSize(image.width, image.height),
                        dstSize = IntSize(dstWidth, (image.height / scale * density).roundToInt()),
                        topPx = top * density,
                    )
                }
                val calm = HeaderCalm(size.width, this, clearTop)
                onDrawBehind {
                    val now = time()
                    deck.banks.forEachIndexed { index, bank ->
                        val tile = tiles[index]
                        val offset = deck.offsetAt(bank, now) * density
                        translate(offset - tileWidthPx, tile.topPx) {
                            drawImage(tile.image, IntOffset.Zero, tile.srcSize, dstSize = tile.dstSize)
                        }
                        translate(offset, tile.topPx) {
                            drawImage(tile.image, IntOffset.Zero, tile.srcSize, dstSize = tile.dstSize)
                        }
                    }
                    with(calm) { apply() }
                }
            },
    )
}

private class BankTile(
    val image: ImageBitmap,
    val srcSize: IntSize,
    val dstSize: IntSize,
    val topPx: Float,
)

/** Kolory ławic: wierzchołki (z kryciem u góry) i cień pod spodem. */
private class CloudPalette(val body: Color, val shadow: Color)

private fun palette(cover: CloudCover, night: Boolean): CloudPalette = when (cover) {
    CloudCover.PARTLY -> if (night) {
        CloudPalette(Color(0xFF8C98C8).copy(alpha = 0.34f), Color(0xFF05081E).copy(alpha = 0.22f))
    } else {
        CloudPalette(Color.White.copy(alpha = 0.66f), Color(0xFF5A78A0).copy(alpha = 0.12f))
    }
    CloudCover.OVERCAST -> if (night) {
        CloudPalette(Color(0xFF7D879B).copy(alpha = 0.42f), Color.Black.copy(alpha = 0.22f))
    } else {
        CloudPalette(Color(0xFFF6F8FA).copy(alpha = 0.6f), Color(0xFF6E7887).copy(alpha = 0.16f))
    }
}

/**
 * Pas ławicy w skali [scale] px na dp: kłęby powtórzone z obu stron pasa, żeby łączył się
 * bez szwu. Zwraca bitmapę i jej górną krawędź w dp od góry pola.
 */
private fun bankTile(bank: CloudDeck.Bank, tileWidth: Float, palette: CloudPalette, scale: Float): Pair<ImageBitmap, Float> {
    val margin = BLUR_REACH * bank.blur
    val shadowShift = bank.depth * SHADOW_SHIFT
    val top = bank.top - margin
    val bottom = bank.baseline + bank.depth + shadowShift + margin
    val width = ceil(tileWidth * scale).toInt().coerceAtLeast(1)
    val height = ceil((bottom - top) * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)

    // Kształt ławicy: kłęby na wierzchu i pas pod nimi aż do zaniku; jedna ścieżka dla cienia i wierzchu.
    val shape = Path().apply {
        fillType = Path.FillType.WINDING
        fun addCopy(copy: Float) {
            bank.puffs.forEach { puff ->
                addCircle((puff.dx + copy) * scale, (bank.baseline + puff.dy - top) * scale, puff.rx * scale, Path.Direction.CW)
            }
        }
        addCopy(-tileWidth)
        addCopy(0f)
        addCopy(tileWidth)
        addRect(
            -tileWidth * scale, (bank.baseline - top) * scale,
            2 * tileWidth * scale, (bank.baseline + bank.depth - top) * scale,
            Path.Direction.CW,
        )
    }

    val blurFilter = BlurMaskFilter(bank.blur * scale, BlurMaskFilter.Blur.NORMAL)
    val gradientTop = (bank.top - top) * scale
    val gradientBottom = (bank.baseline + bank.depth - top) * scale

    fun paint(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Pełny kolor u wierzchołków, zanik do zera na dole ławicy.
        shader = LinearGradient(
            0f, gradientTop, 0f, gradientBottom,
            color.toArgb(), color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP,
        )
        maskFilter = blurFilter
    }

    canvas.save()
    canvas.translate(0f, shadowShift * scale)
    canvas.drawPath(shape, paint(palette.shadow))
    canvas.restore()
    canvas.drawPath(shape, paint(palette.body))
    return bitmap.asImageBitmap() to top
}

/** Cień ławicy jest przesunięty w dół o taką część jej głębokości. */
private const val SHADOW_SHIFT = 0.12f

/** Rozdzielczość pasów ławic względem ekranu — miękkie kształty jej nie potrzebują więcej. */
private const val RESOLUTION = 0.35f
