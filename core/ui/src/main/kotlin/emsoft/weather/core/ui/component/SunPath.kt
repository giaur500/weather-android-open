package emsoft.weather.core.ui.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.shape.scallopPath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** Kolory schematycznej drogi słońca. */
@Immutable
data class SunPathColors(
    /** Część drogi nad horyzontem (dzień). */
    val above: Color,
    /** Część drogi pod horyzontem (noc). */
    val below: Color,
    /** Tło pod horyzontem; nad horyzontem widać tło samej kompozycji. */
    val ground: Color,
    val horizon: Color,
    val marker: Color,
    /** Obwódka znacznika słońca — zwykle kolor tła, żeby znacznik odcinał się od drogi. */
    val markerRing: Color,
)

/**
 * Rysuje schematyczną drogę słońca w ciągu doby: falę, która wznosi się nad horyzont między
 * wschodem (1/4 szerokości) a zachodem (3/4) i opada pod niego nocą. Kształt jest stały —
 * to ilustracja, nie wykres w skali czasu.
 *
 * @param horizon położenie horyzontu jako ułamek wysokości (0 = góra)
 * @param amplitude wysokość fali nad i pod horyzontem jako ułamek wysokości
 * @param position miejsce słońca na fali całej doby (0–1, jak oś pozioma): wschód w ¼, zachód
 *   w ¾, noc na zboczach pod horyzontem; `null` = bez znacznika (zob. [sunPathPosition])
 * @param markerLabel podpis przy znaczniku (kąt słońca): po stronie, po której jest więcej miejsca
 * @param markerBelow słońce pod horyzontem — znacznik przyciemniony, bo słońca nie widać
 * @param noon czy zaznaczyć południe słoneczne: przerywana linia od horyzontu do grzbietu fali
 *   (w schematycznej drodze słońca grzbiet wypada dokładnie w połowie między wschodem a zachodem)
 * @param noonLabel podpis nad punktem południa słonecznego (maksymalny kąt dnia); ukrywany, gdy
 *   bieżący znacznik słońca jest blisko zenitu albo kolidowałby z podpisem
 */
fun DrawScope.drawSunPath(
    colors: SunPathColors,
    horizon: Float,
    amplitude: Float,
    position: Float?,
    horizonWidth: Dp = 1.5.dp,
    markerRadius: Dp = 9.dp,
    noon: Boolean = false,
    markerLabel: TextLayoutResult? = null,
    markerBelow: Boolean = false,
    noonLabel: TextLayoutResult? = null,
) {
    val width = size.width
    val height = size.height
    val horizonY = height * horizon
    val wave = height * amplitude
    fun pathY(x: Float) = horizonY - wave * cos(2f * PI.toFloat() * (x / width - 0.5f))

    // Obszar pod falą aż do dolnej krawędzi; przycięty horyzontem daje część dzienną i nocną.
    val underPath = Path().apply {
        moveTo(0f, pathY(0f))
        for (step in 1..SUN_PATH_STEPS) {
            val x = width * step / SUN_PATH_STEPS
            lineTo(x, pathY(x))
        }
        lineTo(width, height)
        lineTo(0f, height)
        close()
    }
    val horizonStrokePx = horizonWidth.toPx()
    val radius = markerRadius.toPx()
    val ringRadius = radius + MARKER_RING_EXTRA.toPx()
    val crest = if (noon) Offset(width * NOON_X, pathY(width * NOON_X)) else null
    val markerCenter = position?.let { pos ->
        val x = width * pos.coerceIn(0f, 1f)
        Offset(x, pathY(x))
    }
    val labels = sunPathLabelsLayout(
        canvasSize = size,
        position = position,
        markerCenter = markerCenter,
        markerRadiusPx = radius,
        markerRingRadiusPx = ringRadius,
        markerLabelSize = markerLabel?.let { Size(it.size.width.toFloat(), it.size.height.toFloat()) },
        markerLabelGapPx = MARKER_LABEL_GAP.toPx(),
        crest = crest,
        crestRadiusPx = horizonStrokePx * 2f,
        noonLabelSize = noonLabel?.let { Size(it.size.width.toFloat(), it.size.height.toFloat()) },
        noonLabelGapPx = NOON_LABEL_GAP.toPx(),
        minTopPx = NOON_LABEL_MIN_TOP.toPx(),
        clearancePx = NOON_COLLISION_CLEARANCE.toPx(),
    )

    drawRect(colors.ground, topLeft = Offset(0f, horizonY), size = Size(width, height - horizonY))
    clipRect(top = horizonY) { drawPath(underPath, colors.below) }
    clipRect(bottom = horizonY) { drawPath(underPath, colors.above) }
    drawLine(colors.horizon, Offset(0f, horizonY), Offset(width, horizonY), strokeWidth = horizonStrokePx)
    if (crest != null) {
        drawLine(
            color = colors.horizon,
            start = Offset(crest.x, horizonY),
            end = crest,
            strokeWidth = horizonStrokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
        )
        drawCircle(colors.horizon, radius = horizonStrokePx * 2f, center = crest)
        if (noonLabel != null && labels.noonLabelTopLeft != null) {
            drawText(noonLabel, topLeft = labels.noonLabelTopLeft)
        }
    }

    if (markerCenter != null) {
        // Pod horyzontem obwódka w kolorze ziemi, a samo słońce przygaszone.
        drawCircle(if (markerBelow) colors.ground else colors.markerRing, ringRadius, markerCenter)
        translate(markerCenter.x - radius, markerCenter.y - radius) {
            drawPath(
                scallopPath(Size(radius * 2, radius * 2), lobes = 10, depth = 0.07f),
                colors.marker,
                alpha = if (markerBelow) BELOW_HORIZON_ALPHA else 1f,
            )
        }
        if (markerLabel != null && labels.markerLabelTopLeft != null) {
            drawText(markerLabel, topLeft = labels.markerLabelTopLeft)
        }
    }
}

/**
 * Kompozycja drogi słońca oparta na [drawWithCache] — ścieżka fali, przerywana linia południa
 * i znacznik powstają dopiero po zmianie rozmiaru lub danych zamiast przy każdym przerysowaniu.
 */
@Composable
fun SunPathCanvas(
    colors: SunPathColors,
    horizon: Float,
    amplitude: Float,
    position: Float?,
    modifier: Modifier = Modifier,
    horizonWidth: Dp = 1.5.dp,
    markerRadius: Dp = 9.dp,
    noon: Boolean = false,
    markerLabel: TextLayoutResult? = null,
    markerBelow: Boolean = false,
    noonLabel: TextLayoutResult? = null,
) {
    Spacer(
        modifier.drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val width = size.width
            val height = size.height
            val horizonY = height * horizon
            val wave = height * amplitude
            fun pathY(x: Float) = horizonY - wave * cos(2f * PI.toFloat() * (x / width - 0.5f))

            val underPath = Path().apply {
                moveTo(0f, pathY(0f))
                for (step in 1..SUN_PATH_STEPS) {
                    val x = width * step / SUN_PATH_STEPS
                    lineTo(x, pathY(x))
                }
                lineTo(width, height)
                lineTo(0f, height)
                close()
            }
            val horizonStrokePx = horizonWidth.toPx()
            val groundTopLeft = Offset(0f, horizonY)
            val groundSize = Size(width, height - horizonY)
            val horizonStart = Offset(0f, horizonY)
            val horizonEnd = Offset(width, horizonY)
            val crest = if (noon) Offset(width * NOON_X, pathY(width * NOON_X)) else null
            val noonStart = crest?.let { Offset(it.x, horizonY) }
            val dashEffect = if (noon) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null

            val radius = markerRadius.toPx()
            val ringRadius = radius + MARKER_RING_EXTRA.toPx()
            val markerCenter = position?.let { pos ->
                val x = width * pos.coerceIn(0f, 1f)
                Offset(x, pathY(x))
            }
            val markerPath = if (markerCenter != null) {
                scallopPath(Size(radius * 2, radius * 2), lobes = 10, depth = 0.07f)
            } else {
                null
            }
            val labels = sunPathLabelsLayout(
                canvasSize = size,
                position = position,
                markerCenter = markerCenter,
                markerRadiusPx = radius,
                markerRingRadiusPx = ringRadius,
                markerLabelSize = markerLabel?.let { Size(it.size.width.toFloat(), it.size.height.toFloat()) },
                markerLabelGapPx = MARKER_LABEL_GAP.toPx(),
                crest = crest,
                crestRadiusPx = horizonStrokePx * 2f,
                noonLabelSize = noonLabel?.let { Size(it.size.width.toFloat(), it.size.height.toFloat()) },
                noonLabelGapPx = NOON_LABEL_GAP.toPx(),
                minTopPx = NOON_LABEL_MIN_TOP.toPx(),
                clearancePx = NOON_COLLISION_CLEARANCE.toPx(),
            )

            onDrawBehind {
                drawRect(colors.ground, topLeft = groundTopLeft, size = groundSize)
                clipRect(top = horizonY) { drawPath(underPath, colors.below) }
                clipRect(bottom = horizonY) { drawPath(underPath, colors.above) }
                drawLine(colors.horizon, horizonStart, horizonEnd, strokeWidth = horizonStrokePx)
                if (crest != null && noonStart != null) {
                    drawLine(
                        color = colors.horizon,
                        start = noonStart,
                        end = crest,
                        strokeWidth = horizonStrokePx,
                        pathEffect = dashEffect,
                    )
                    drawCircle(colors.horizon, radius = horizonStrokePx * 2f, center = crest)
                    if (noonLabel != null && labels.noonLabelTopLeft != null) {
                        drawText(noonLabel, topLeft = labels.noonLabelTopLeft)
                    }
                }
                if (markerCenter != null && markerPath != null) {
                    drawCircle(if (markerBelow) colors.ground else colors.markerRing, ringRadius, markerCenter)
                    translate(markerCenter.x - radius, markerCenter.y - radius) {
                        drawPath(markerPath, colors.marker, alpha = if (markerBelow) BELOW_HORIZON_ALPHA else 1f)
                    }
                    if (markerLabel != null && labels.markerLabelTopLeft != null) {
                        drawText(markerLabel, topLeft = labels.markerLabelTopLeft)
                    }
                }
            }
        },
    )
}

/** Wyliczone położenie podpisu bieżącej pozycji i podpisu południa słonecznego; `null` = nie rysować. */
internal data class SunPathLabelsLayout(
    val markerLabelTopLeft: Offset?,
    val noonLabelTopLeft: Offset?,
)

/**
 * Oblicza położenie podpisu przy znaczniku i podpisu nad punktem południa słonecznego.
 * Podpis południa jest pomijany, gdy znacznik stoi blisko zenitu albo jego obwódka/podpis
 * kolidowałyby z podpisem południa (z zapasem [clearancePx]).
 */
internal fun sunPathLabelsLayout(
    canvasSize: Size,
    position: Float?,
    markerCenter: Offset?,
    markerRadiusPx: Float,
    markerRingRadiusPx: Float,
    markerLabelSize: Size?,
    markerLabelGapPx: Float,
    crest: Offset?,
    crestRadiusPx: Float,
    noonLabelSize: Size?,
    noonLabelGapPx: Float,
    minTopPx: Float,
    clearancePx: Float,
): SunPathLabelsLayout {
    val width = canvasSize.width
    val height = canvasSize.height
    val markerLabelTopLeft = if (markerCenter != null && markerLabelSize != null) {
        val gap = markerRadiusPx + markerLabelGapPx
        val left = if (markerCenter.x <= width / 2f) markerCenter.x + gap else markerCenter.x - gap - markerLabelSize.width
        val top = (markerCenter.y - markerLabelSize.height / 2f).coerceIn(0f, (height - markerLabelSize.height).coerceAtLeast(0f))
        Offset(left.coerceIn(0f, (width - markerLabelSize.width).coerceAtLeast(0f)), top)
    } else {
        null
    }

    val noonLabelTopLeft = computeNoonLabelTopLeft(
        width = width,
        height = height,
        position = position,
        markerCenter = markerCenter,
        markerRingRadiusPx = markerRingRadiusPx,
        markerLabelTopLeft = markerLabelTopLeft,
        markerLabelSize = markerLabelSize,
        crest = crest,
        crestRadiusPx = crestRadiusPx,
        noonLabelSize = noonLabelSize,
        noonLabelGapPx = noonLabelGapPx,
        minTopPx = minTopPx,
        clearancePx = clearancePx,
    )
    return SunPathLabelsLayout(markerLabelTopLeft, noonLabelTopLeft)
}

private fun computeNoonLabelTopLeft(
    width: Float,
    height: Float,
    position: Float?,
    markerCenter: Offset?,
    markerRingRadiusPx: Float,
    markerLabelTopLeft: Offset?,
    markerLabelSize: Size?,
    crest: Offset?,
    crestRadiusPx: Float,
    noonLabelSize: Size?,
    noonLabelGapPx: Float,
    minTopPx: Float,
    clearancePx: Float,
): Offset? {
    if (crest == null || noonLabelSize == null) return null
    val left = (crest.x - noonLabelSize.width / 2f).coerceIn(0f, (width - noonLabelSize.width).coerceAtLeast(0f))
    val maxTop = (height - noonLabelSize.height).coerceAtLeast(0f)
    val top = (crest.y - crestRadiusPx - noonLabelGapPx - noonLabelSize.height)
        .coerceIn(minOf(minTopPx, maxTop), maxTop)

    if (position != null && markerCenter != null) {
        if (abs(position.coerceIn(0f, 1f) - NOON_X) < NOON_LABEL_CLEARANCE) return null
        val noonRect = Rect(
            left = left,
            top = top,
            right = left + noonLabelSize.width,
            bottom = top + noonLabelSize.height,
        )
        // Dokładna odległość okrągłej obwódki znacznika od prostokąta etykiety (bez narożników kwadratu).
        val closestX = markerCenter.x.coerceIn(noonRect.left, noonRect.right)
        val closestY = markerCenter.y.coerceIn(noonRect.top, noonRect.bottom)
        val dx = markerCenter.x - closestX
        val dy = markerCenter.y - closestY
        val minRingDistance = markerRingRadiusPx + clearancePx
        if (dx * dx + dy * dy < minRingDistance * minRingDistance) return null
        if (markerLabelTopLeft != null && markerLabelSize != null) {
            val expandedNoon = Rect(
                left = noonRect.left - clearancePx,
                top = noonRect.top - clearancePx,
                right = noonRect.right + clearancePx,
                bottom = noonRect.bottom + clearancePx,
            )
            val markerLabelRect = Rect(
                left = markerLabelTopLeft.x,
                top = markerLabelTopLeft.y,
                right = markerLabelTopLeft.x + markerLabelSize.width,
                bottom = markerLabelTopLeft.y + markerLabelSize.height,
            )
            if (expandedNoon.overlaps(markerLabelRect)) return null
        }
    }
    return Offset(left, top)
}

/** Miejsce znacznika na fali (0–1) dla położenia słońca między wschodem (0) a zachodem (1). */
fun sunPathPosition(progress: Float): Float = SUNRISE_X + (SUNSET_X - SUNRISE_X) * progress.coerceIn(0f, 1f)

private const val SUN_PATH_STEPS = 64
private const val SUNRISE_X = 0.25f
private const val SUNSET_X = 0.75f
private const val NOON_X = 0.5f
private const val BELOW_HORIZON_ALPHA = 0.45f

/** Strefa wokół południa na osi 0–1 (±12% długości dnia), w której ukrywamy etykietę maksimum. */
internal const val NOON_LABEL_CLEARANCE = 0.06f

private val MARKER_RING_EXTRA = 3.dp
private val MARKER_LABEL_GAP = 8.dp
private val NOON_LABEL_GAP = 6.dp
private val NOON_LABEL_MIN_TOP = 4.dp
private val NOON_COLLISION_CLEARANCE = 8.dp
