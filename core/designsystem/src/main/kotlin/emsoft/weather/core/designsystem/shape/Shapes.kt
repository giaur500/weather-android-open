package emsoft.weather.core.designsystem.shape

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Koło o falistym brzegu („ciasteczko") — kształt kafelków indeksu UV i widoczności.
 *
 * @param lobes liczba fal na obwodzie
 * @param depth głębokość fali jako ułamek promienia
 */
@Immutable
data class ScallopShape(val lobes: Int = 12, val depth: Float = 0.055f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(scallopPath(size, lobes, depth))
}

/** Ścieżka falistego koła wpisanego w [size]. */
fun scallopPath(size: Size, lobes: Int, depth: Float): Path {
    val radius = min(size.width, size.height) / 2f / (1f + depth)
    val center = Offset(size.width / 2f, size.height / 2f)
    val steps = lobes * 16
    return Path().apply {
        for (i in 0..steps) {
            val angle = 2.0 * PI * i / steps
            val r = radius * (1f + depth * cos(lobes * angle).toFloat())
            val x = center.x + r * cos(angle).toFloat()
            val y = center.y + r * sin(angle).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/**
 * „Strzałka" kafelka wiatru: zaokrąglony trójkąt równoboczny wpisany w koło, z falistym wcięciem
 * pośrodku podstawy, jak na makiecie — dzięki niemu widać, który wierzchołek jest grotem.
 *
 * @param rotationDegrees kierunek grotu: 0 = w górę (północ), zgodnie z ruchem wskazówek zegara
 */
fun windArrowPath(size: Size, rotationDegrees: Float): Path {
    val radius = min(size.width, size.height) / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    val place = placement(center, radius, rotationDegrees)
    val corners = TRIANGLE.map(place)
    return Path().apply {
        corners.forEachIndexed { index, vertex ->
            val previous = corners[(index + 2) % 3]
            val next = corners[(index + 1) % 3]
            val enter = vertex + (previous - vertex) * ROUNDING
            val exit = vertex + (next - vertex) * ROUNDING
            when (index) {
                0 -> moveTo(enter.x, enter.y)
                // Podstawa (od prawego do lewego rogu): zamiast prostej — faliste wcięcie.
                2 -> NOTCH_WAVE.chunked(3).forEach { (first, second, end) ->
                    val (a, b, c) = listOf(first, second, end).map(place)
                    cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
                }
                else -> lineTo(enter.x, enter.y)
            }
            quadraticTo(vertex.x, vertex.y, exit.x, exit.y)
        }
        close()
    }
}

/**
 * Punkty charakterystyczne strzałki wiatru wpisanej w koło o środku [center] i promieniu [radius],
 * kolejno: grot, prawy róg podstawy, dno wcięcia, lewy róg podstawy. Wierzchołki leżą na okręgu.
 *
 * @param rotationDegrees kierunek grotu: 0 = w górę (północ), zgodnie z ruchem wskazówek zegara
 */
fun windArrowOutline(center: Offset, radius: Float, rotationDegrees: Float): List<Offset> {
    val place = placement(center, radius, rotationDegrees)
    return listOf(TRIANGLE[0], TRIANGLE[1], NOTCH_BOTTOM, TRIANGLE[2]).map(place)
}

/** Przeniesienie z koła o promieniu 1 (środek (0, 0), grot w górę) na ekran: obrót zgodny z ruchem wskazówek zegara. */
private fun placement(center: Offset, radius: Float, rotationDegrees: Float): (Offset) -> Offset {
    val angle = Math.toRadians(rotationDegrees.toDouble())
    val cos = cos(angle).toFloat()
    val sin = sin(angle).toFloat()
    // Na ekranie oś y biegnie w dół, więc ta macierz obraca zgodnie z ruchem wskazówek zegara.
    return { p -> Offset(center.x + radius * (p.x * cos - p.y * sin), center.y + radius * (p.x * sin + p.y * cos)) }
}

/** Wierzchołki trójkąta równobocznego w kole o promieniu 1: grot w górę, prawy i lewy róg podstawy. */
private val TRIANGLE = listOf(Offset(0f, -1f), Offset(0.8660254f, 0.5f), Offset(-0.8660254f, 0.5f))

/** Zaokrąglenie rogów: jak daleko od wierzchołka zaczyna się łuk (ułamek długości boku). */
private const val ROUNDING = 0.3f

/** Prosta część podstawy kończy się tam, gdzie zaczynają się łuki rogów. */
private val BASE_END = TRIANGLE[1].x * (1f - 2f * ROUNDING)
private val BASE_Y = TRIANGLE[1].y

/**
 * Głębokość wcięcia w promieniach koła. Płytkie: przy grocie w górę (wiatr południowy) dno wcięcia
 * zostaje poniżej tekstu kafelka, więc tekst nie wychodzi poza trójkąt.
 */
private const val NOTCH_DEPTH = 0.08f
private val NOTCH_BOTTOM = Offset(0f, BASE_Y - NOTCH_DEPTH)

/** Ramiona krzywych: połowa zbocza — fala jest symetryczna i łagodna, bez załamań. */
private val NOTCH_EASE = BASE_END / 2f

/**
 * Faliste wcięcie podstawy: dwie krzywe Béziera trzeciego stopnia (punkty kontrolne i koniec) —
 * od prawego końca prostej podstawy do dna wcięcia i dalej do lewego. Styczne są poziome na końcach
 * i na dnie, więc wcięcie płynnie przechodzi w łuki rogów i nigdzie nie ma kantu.
 */
private val NOTCH_WAVE = listOf(
    Offset(BASE_END - NOTCH_EASE, BASE_Y), Offset(NOTCH_EASE, NOTCH_BOTTOM.y), NOTCH_BOTTOM,
    Offset(-NOTCH_EASE, NOTCH_BOTTOM.y), Offset(-BASE_END + NOTCH_EASE, BASE_Y), Offset(-BASE_END, BASE_Y),
)
