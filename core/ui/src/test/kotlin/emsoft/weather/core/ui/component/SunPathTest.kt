package emsoft.weather.core.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rozmieszczenie etykiet na wykresie słońca i unikanie nakładania etykiety południa ze znacznikiem. */
class SunPathTest {
    private val horizon = 0.46f
    private val amplitude = 0.274f
    private val standardCanvas = Size(408f, 219f)
    private val narrowCanvas = Size(220f, 219f)
    private val labelSize = Size(26f, 16f)

    private fun layout(
        canvas: Size = standardCanvas,
        position: Float?,
        noon: Boolean = true,
        markerLabelSize: Size? = if (position != null) labelSize else null,
        noonLabelSize: Size? = labelSize,
    ): SunPathLabelsLayout {
        val horizonY = canvas.height * horizon
        val wave = canvas.height * amplitude
        fun pathY(x: Float) = horizonY - wave * cos(2f * PI.toFloat() * (x / canvas.width - 0.5f))

        val crest = if (noon) Offset(canvas.width * 0.5f, pathY(canvas.width * 0.5f)) else null
        val markerCenter = position?.let { pos ->
            val x = canvas.width * pos.coerceIn(0f, 1f)
            Offset(x, pathY(x))
        }
        return sunPathLabelsLayout(
            canvasSize = canvas,
            position = position,
            markerCenter = markerCenter,
            markerRadiusPx = 11f,
            markerRingRadiusPx = 14f,
            markerLabelSize = markerLabelSize,
            markerLabelGapPx = 8f,
            crest = crest,
            crestRadiusPx = 6f,
            noonLabelSize = noonLabelSize,
            noonLabelGapPx = 6f,
            minTopPx = 4f,
            clearancePx = 8f,
        )
    }

    @Test
    fun `other day without sun marker always shows the noon angle centered above the crest`() {
        val result = layout(position = null)

        assertNull(result.markerLabelTopLeft)
        val noonTopLeft = assertNotNull(result.noonLabelTopLeft)
        val crestY = standardCanvas.height * (horizon - amplitude)
        assertEquals(standardCanvas.width * 0.5f - labelSize.width / 2f, noonTopLeft.x, 1e-3f)
        assertTrue(noonTopLeft.y + labelSize.height < crestY - 6f, "etykieta nad kropką zenitu")
    }

    @Test
    fun `without a noon dot there is no noon label`() {
        assertNull(layout(position = null, noon = false).noonLabelTopLeft)
    }

    @Test
    fun `at night and in the morning both labels are shown without overlap`() {
        // Noc (słońce daleko pod horyzontem)
        val night = layout(position = 0.87f)
        assertNotNull(night.markerLabelTopLeft)
        assertNotNull(night.noonLabelTopLeft)

        // Poranek (position = 0.35, wyraźnie przed zenitem)
        val morning = layout(position = 0.35f)
        assertNotNull(morning.markerLabelTopLeft)
        assertNotNull(morning.noonLabelTopLeft)

        // Typowy stan przykładowy (position = 0.425 na ekranie 450 dp)
        val midMorning = layout(position = 0.425f)
        assertNotNull(midMorning.markerLabelTopLeft)
        assertNotNull(midMorning.noonLabelTopLeft)
    }

    @Test
    fun `near solar noon the maximum angle label is hidden to avoid clutter and overlap`() {
        listOf(0.45f, 0.48f, 0.50f, 0.52f, 0.55f).forEach { pos ->
            val result = layout(position = pos)
            assertNotNull(result.markerLabelTopLeft, "etykieta bieżąca zostaje dla position=$pos")
            assertNull(result.noonLabelTopLeft, "etykieta maksimum znika dla position=$pos")
        }
    }

    @Test
    fun `on a narrow canvas or with oversized labels physical collision hides the noon label even outside the clearance zone`() {
        // position = 0.43 jest poza strefą ±0.06 od 0.5, ale na wąskim płótnie z dużą czcionką
        // prostokąty etykiet lub znacznika są zbyt blisko — kolizja geometryczna ukrywa etykietę zenitu.
        val largeLabel = Size(48f, 26f)
        val result = layout(
            canvas = narrowCanvas,
            position = 0.43f,
            markerLabelSize = largeLabel,
            noonLabelSize = largeLabel,
        )

        assertNotNull(result.markerLabelTopLeft)
        assertNull(result.noonLabelTopLeft)
    }
}
