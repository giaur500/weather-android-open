package emsoft.weather.core.designsystem.sky

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.random.Random

/** Elipsa kłębu chmury albo plamy mgły względem jej środka, w dp. */
class Puff(val dx: Float, val dy: Float, val rx: Float, val ry: Float)

/** Połowa szerokości kształtu z kłębów (bez rozmytego brzegu), w dp. */
internal fun List<Puff>.halfWidth(): Float = maxOf { abs(it.dx) + it.rx }

/** Połowa wysokości kształtu z kłębów (bez rozmytego brzegu), w dp. */
internal fun List<Puff>.halfHeight(): Float = maxOf { abs(it.dy) + it.ry }

/** Rozmyty brzeg sięga mniej więcej tyle promieni rozmycia poza kształt. */
internal const val BLUR_REACH = 2f

/**
 * Kłąb [count] elips obok siebie o rozmiarze [size] dp — jak chmury na obrazach nieba.
 * [flat] daje płaskie, szerokie pasma (mgła).
 */
internal fun Random.puffs(count: Int, size: Double, flat: Boolean): List<Puff> = List(count) {
    if (flat) {
        Puff(
            dx = (between(-0.6..0.6) * size).toFloat(),
            dy = (between(-0.08..0.08) * size).toFloat(),
            rx = (between(0.35..0.6) * size).toFloat(),
            ry = (between(0.10..0.17) * size).toFloat(),
        )
    } else {
        Puff(
            dx = (between(-0.5..0.5) * size).toFloat(),
            dy = (between(-0.12..0.12) * size).toFloat(),
            rx = (between(0.3..0.55) * size).toFloat(),
            ry = (between(0.15..0.28) * size).toFloat(),
        )
    }
}

/**
 * Rysuje na bitmapie kształt z kłębów [puffs] o środku ([cx], [cy]) w dp, rozmyty na [blur] dp,
 * w kolorze [color] — w skali [scale] px na dp. Kłęby to jeden kontur, więc tam, gdzie zachodzą
 * na siebie, krycie się nie sumuje.
 */
internal fun Canvas.drawSoftShape(cx: Float, cy: Float, puffs: List<Puff>, blur: Float, color: Color, scale: Float) {
    val oval = RectF()
    val shape = Path().apply {
        fillType = Path.FillType.WINDING
        puffs.forEach { puff ->
            val x = (cx + puff.dx) * scale
            val y = (cy + puff.dy) * scale
            oval.set(x - puff.rx * scale, y - puff.ry * scale, x + puff.rx * scale, y + puff.ry * scale)
            addOval(oval, Path.Direction.CW)
        }
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        if (blur > 0f) maskFilter = BlurMaskFilter(blur * scale, BlurMaskFilter.Blur.NORMAL)
    }
    drawPath(shape, paint)
}

/**
 * Spokojne miejsce pod nagłówkiem ekranu szczegółów. Nad dolną krawędzią paska tytułu ([clearTop]:
 * nazwa miejscowości, czas stanu) warstwa jest całkiem wygaszona — pasek zawsze leży na czystym
 * niebie, a granica chmur, mgły i błysków wypada pod nim. Niżej, pod napisami nagłówka (opis, duża
 * temperatura, odczuwalna, maks. i min.), warstwa jest na całej szerokości równo przerzedzona
 * ([strength]), a pod nimi płynnie wraca do pełnej siły. Rysowane trybem `DstOut` na końcu
 * warstwy, więc warstwa musi mieć własny bufor (`CompositingStrategy.Offscreen`).
 *
 * @param clearTop dolna krawędź paska tytułu od góry warstwy; 0 — bez czystego pasa (podglądy)
 */
internal class HeaderCalm(width: Float, density: Density, clearTop: Dp = 0.dp, strength: Float = STRENGTH) {
    private val fadeEnd = with(density) { (clearTop + LABELS + FADE).toPx() }
    private val area = Size(width, fadeEnd)
    private val brush = with(density) {
        val clear = clearTop.toPx() / fadeEnd
        val calmFrom = (clearTop + if (clearTop > 0.dp) CLEAR_FADE else 0.dp).toPx() / fadeEnd
        val calmEnd = (clearTop + LABELS).toPx() / fadeEnd
        val stops = buildList {
            if (clearTop > 0.dp) {
                add(0f to Color.Black)
                add(clear to Color.Black)
            }
            add(calmFrom to Color.Black.copy(alpha = strength))
            add(calmEnd to Color.Black.copy(alpha = strength))
            add(1f to Color.Transparent)
        }
        Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = fadeEnd)
    }

    fun DrawScope.apply() {
        drawRect(brush, topLeft = Offset.Zero, size = area, blendMode = BlendMode.DstOut)
    }

    companion object {
        /** Pod paskiem tytułu warstwa w takim pasie łagodnie się pojawia — bez ostrej linii. */
        val CLEAR_FADE = 32.dp

        /** Tyle pod paskiem tytułu sięgają napisy nagłówka (do „Maks. · Min.” przy nieprzewiniętej treści). */
        val LABELS = 185.dp

        /** Na takiej wysokości pod napisami przerzedzenie znika — niżej warstwa ma pełną siłę. */
        val FADE = 110.dp

        /** O tyle przerzedzona jest warstwa chmur i mgły pod napisami nagłówka. */
        const val STRENGTH = 0.35f

        /** Błysk rozjaśnia tło za białymi napisami burzy, więc pod nimi jest słabszy niż chmury. */
        const val FLASH_STRENGTH = 0.7f
    }
}
