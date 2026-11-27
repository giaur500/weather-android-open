package emsoft.weather.core.designsystem.sky

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Opad rysowany nad niebem ekranu szczegółów. */
enum class PrecipitationKind { NONE, RAIN, SNOW }

/** Położenie jednej cząstki w danej chwili, w dp od lewego górnego rogu pola. */
data class Particle(
    val x: Float,
    val y: Float,
    /** Deszcz: długość smugi; śnieg: promień płatka. */
    val size: Float,
    val alpha: Float,
)

/**
 * Pole spadających kropli albo płatków: stały zestaw cząstek (z ziarna) i ich położenie w dowolnej
 * chwili. Cząstka, która wypadnie dołem, wraca u góry — ruch jest nieskończony i bez skoków.
 * Czysty Kotlin, bez Androida.
 *
 * Wygląd jak dawne nieruchome tła: smugi deszczu białe, przezroczyste w 12–31%, długie na 15–33 dp,
 * pochylone (na każdy 1 dp w dół 0,28 dp w lewo); płatki białe, kryjące w 43–90%, o promieniu 1–2,7 dp.
 *
 * @param width szerokość pola w dp
 * @param height wysokość pola w dp
 */
class PrecipitationField(
    val kind: PrecipitationKind,
    count: Int,
    val width: Float,
    val height: Float,
    seed: Int = 7,
) {
    val count: Int = if (kind == PrecipitationKind.NONE) 0 else count.coerceAtLeast(0)

    @PublishedApi
    internal val xs = DoubleArray(this.count)

    @PublishedApi
    internal val ys = DoubleArray(this.count)

    @PublishedApi
    internal val sizes = DoubleArray(this.count)

    @PublishedApi
    internal val speeds = DoubleArray(this.count)

    @PublishedApi
    internal val alphas = FloatArray(this.count)

    /** Śnieg: wychylenie na boki (dp), okres kołysania (s), faza i powolny dryf (dp/s). */
    @PublishedApi
    internal val sways = if (kind == PrecipitationKind.SNOW) DoubleArray(this.count) else DoubleArray(0)

    @PublishedApi
    internal val swayPeriods = if (kind == PrecipitationKind.SNOW) DoubleArray(this.count) else DoubleArray(0)

    @PublishedApi
    internal val phases = if (kind == PrecipitationKind.SNOW) DoubleArray(this.count) else DoubleArray(0)

    @PublishedApi
    internal val drifts = if (kind == PrecipitationKind.SNOW) DoubleArray(this.count) else DoubleArray(0)

    init {
        val random = Random(seed)
        for (i in 0 until this.count) {
            if (kind == PrecipitationKind.RAIN) {
                val length = random.between(RAIN_LENGTH)
                // Dłuższe smugi są „bliżej" — spadają szybciej, co daje wrażenie głębi.
                val depth = (length - RAIN_LENGTH.start) / (RAIN_LENGTH.endInclusive - RAIN_LENGTH.start)
                xs[i] = random.nextDouble() * (width + RAIN_MARGIN)
                ys[i] = random.nextDouble() * height
                sizes[i] = length
                speeds[i] = RAIN_SPEED.start + depth * (RAIN_SPEED.endInclusive - RAIN_SPEED.start)
                alphas[i] = random.between(RAIN_ALPHA).toFloat()
            } else {
                val radius = random.between(SNOW_RADIUS)
                val depth = (radius - SNOW_RADIUS.start) / (SNOW_RADIUS.endInclusive - SNOW_RADIUS.start)
                xs[i] = random.nextDouble() * width
                ys[i] = random.nextDouble() * height
                sizes[i] = radius
                speeds[i] = SNOW_SPEED.start + depth * (SNOW_SPEED.endInclusive - SNOW_SPEED.start)
                alphas[i] = random.between(SNOW_ALPHA).toFloat()
                sways[i] = random.between(SNOW_SWAY)
                swayPeriods[i] = random.between(SNOW_SWAY_PERIOD)
                phases[i] = random.nextDouble() * 2 * PI
                drifts[i] = random.between(SNOW_DRIFT)
            }
        }
    }

    /** Przekazuje położenie każdej cząstki w chwili [timeSeconds] (od początku animacji). */
    inline fun forEachAt(timeSeconds: Double, action: (x: Float, y: Float, size: Float, alpha: Float) -> Unit) {
        if (kind == PrecipitationKind.RAIN) {
            val widthSpan = (width + RAIN_MARGIN).toDouble()
            for (i in 0 until count) {
                val travel = speeds[i] * timeSeconds
                val size = sizes[i]
                // Smuga wchodzi zza górnej krawędzi i znika za dolną, po czym wraca na górę.
                val y = wrap(ys[i] + travel, height + size) - size
                val x = wrap(xs[i] - RAIN_SLANT * travel, widthSpan)
                action(x.toFloat(), y.toFloat(), size.toFloat(), alphas[i])
            }
        } else {
            val widthSpan = width.toDouble()
            for (i in 0 until count) {
                val travel = speeds[i] * timeSeconds
                val size = sizes[i]
                val y = wrap(ys[i] + travel, height + 2 * size) - size
                val swing = sways[i] * sin(2 * PI * timeSeconds / swayPeriods[i] + phases[i])
                val x = wrap(xs[i] + drifts[i] * timeSeconds + swing, widthSpan)
                action(x.toFloat(), y.toFloat(), size.toFloat(), alphas[i])
            }
        }
    }

    /** Położenie wszystkich cząstek naraz — do testów i podglądów. */
    fun at(timeSeconds: Double): List<Particle> = buildList(count) {
        forEachAt(timeSeconds) { x, y, size, alpha -> add(Particle(x, y, size, alpha)) }
    }

    companion object {
        /** Na każdy 1 dp spadku smuga przesuwa się o tyle w lewo — jak na dawnych tłach. */
        const val RAIN_SLANT = 0.28

        /** Smugi startują także na prawo od pola, bo spadając, przesuwają się w lewo. */
        @PublishedApi
        internal const val RAIN_MARGIN = 120f

        private val RAIN_LENGTH = 15.0..33.0
        private val RAIN_SPEED = 750.0..1300.0
        private val RAIN_ALPHA = 0.12..0.31
        private val SNOW_RADIUS = 1.0..2.7
        private val SNOW_SPEED = 35.0..90.0
        private val SNOW_ALPHA = 0.43..0.9
        private val SNOW_SWAY = 4.0..14.0
        private val SNOW_SWAY_PERIOD = 2.5..5.0
        private val SNOW_DRIFT = -5.0..5.0

        /** Powierzchnia ekranu telefonu (dp²), dla której liczby cząstek scen są dobrane. */
        const val PHONE_AREA = SkyField.PHONE_AREA

        /** Liczba cząstek dla pola [width] × [height] dp, gdy na ekranie telefonu ma ich być [phoneCount]. */
        fun countFor(phoneCount: Int, width: Float, height: Float): Int = SkyField.countFor(phoneCount, width, height)
    }
}

/**
 * Spadający deszcz albo śnieg nad niebem. Upływ czasu ([time], sekundy z [rememberSkyTime])
 * odczytuje tylko rysowanie, więc animacja nie przebudowuje ekranu.
 *
 * @param phoneCount liczba cząstek na ekranie telefonu; na innych rozmiarach proporcjonalnie
 */
@Composable
fun Precipitation(kind: PrecipitationKind, phoneCount: Int, time: () -> Double, modifier: Modifier = Modifier) {
    if (kind == PrecipitationKind.NONE) return
    Spacer(
        modifier.drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val widthDp = size.width / density
            val heightDp = size.height / density
            val field = PrecipitationField(
                kind = kind,
                count = PrecipitationField.countFor(phoneCount, widthDp, heightDp),
                width = widthDp,
                height = heightDp,
            )
            val streakWidth = RAIN_STROKE.toPx()
            val slant = PrecipitationField.RAIN_SLANT.toFloat()
            onDrawBehind {
                field.forEachAt(time()) { x, y, length, alpha ->
                    val color = Color.White.copy(alpha = alpha)
                    if (kind == PrecipitationKind.RAIN) {
                        val start = Offset(x * density, y * density)
                        val end = Offset((x - slant * length) * density, (y + length) * density)
                        drawLine(color, start, end, strokeWidth = streakWidth, cap = StrokeCap.Round)
                    } else {
                        drawCircle(color, radius = length * density, center = Offset(x * density, y * density))
                    }
                }
            }
        },
    )
}

private val RAIN_STROKE = 1.5.dp
