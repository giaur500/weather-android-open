package emsoft.weather.core.ui.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.theme.WeatherColors
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens

/**
 * Pasek skali jakości powietrza EAQI: sześć barw poziomów i znacznik w barwie bieżącego poziomu,
 * w obwódce koloru karty — ten sam na kaflu i w szczegółach.
 *
 * @param position położenie znacznika 0–1 (środek odcinka poziomu)
 */
@Composable
fun AirQualityScaleBar(position: Float, modifier: Modifier = Modifier) {
    val colors = WeatherThemeTokens.colors
    Spacer(
        modifier.height(20.dp).drawWithCache {
            if (size.isEmpty()) return@drawWithCache onDrawBehind {}
            val scale = WeatherColors.airQualityScale
            val barHeight = 6.dp.toPx()
            val top = (size.height - barHeight) / 2f
            val segment = size.width / scale.size
            val segmentSize = Size(segment + 1f, barHeight)
            val bar = Path().apply {
                addRoundRect(RoundRect(0f, top, size.width, top + barHeight, CornerRadius(barHeight / 2f)))
            }
            val knob = 6.dp.toPx()
            val ringRadius = knob + 3.dp.toPx()
            val at = position.coerceIn(0f, 1f)
            val centerX = if (size.width >= knob * 2f) {
                (size.width * at).coerceIn(knob, size.width - knob)
            } else {
                size.width / 2f
            }
            val center = Offset(centerX, size.height / 2f)
            val knobColor = scale[(at * scale.size).toInt().coerceIn(0, scale.lastIndex)]
            onDrawBehind {
                clipPath(bar) {
                    scale.forEachIndexed { index, color ->
                        // Odrobina zakładki, żeby między odcinkami nie prześwitywało tło.
                        drawRect(color, Offset(segment * index, top), segmentSize)
                    }
                }
                drawCircle(colors.card, ringRadius, center)
                drawCircle(knobColor, knob, center)
            }
        },
    )
}
