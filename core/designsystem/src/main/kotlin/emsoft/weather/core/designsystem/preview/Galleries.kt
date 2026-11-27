package emsoft.weather.core.designsystem.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.SkyWeatherIcon
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.icon.WeatherIcon
import emsoft.weather.core.designsystem.shape.ScallopShape
import emsoft.weather.core.designsystem.shape.windArrowPath
import emsoft.weather.core.designsystem.sky.SkyBackground
import emsoft.weather.core.designsystem.sky.SkyScene
import emsoft.weather.core.designsystem.theme.WeatherTheme
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens

/* Galerie do oceny wzrokowej wygenerowanych zasobów i kształtów — tylko podglądy. */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconGallery(dark: Boolean) {
    WeatherTheme(darkTheme = dark) {
        val colors = WeatherThemeTokens.colors
        Column(Modifier.background(colors.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WeatherGlyph.entries.forEach { WeatherIcon(it, Modifier.size(44.dp)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UiGlyph.entries.forEach { UiIcon(it, Modifier.size(24.dp), tint = colors.onCard) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp).clip(ScallopShape()).background(colors.accent))
                // grot wiatru: na północ (wiatr południowy) i na wschód (wiatr zachodni)
                Box(Modifier.size(72.dp).clip(CircleShape).background(colors.accentMuted).drawBehind {
                    drawPath(windArrowPath(size, rotationDegrees = 0f), colors.accent)
                })
                Box(Modifier.size(72.dp).clip(CircleShape).background(colors.accentMuted).drawBehind {
                    drawPath(windArrowPath(size, rotationDegrees = 90f), colors.accent)
                })
                Text("Aa 6°", color = colors.onCard)
            }
        }
    }
}

@Preview(name = "Ikony — jasne", widthDp = 380)
@Composable
private fun IconGalleryLightPreview() = IconGallery(dark = false)

@Preview(name = "Ikony — ciemne", widthDp = 380)
@Composable
private fun IconGalleryDarkPreview() = IconGallery(dark = true)

/** Ikony rysowane wprost na dziennym niebie (nagłówek szczegółów) — do oceny kontrastu. */
@OptIn(ExperimentalLayoutApi::class)
@Preview(name = "Ikony na niebie", widthDp = 420)
@Composable
private fun SkyIconGalleryPreview() {
    WeatherTheme(darkTheme = false) {
        Column {
            SkyScene.entries.filter { it != SkyScene.STORM }.forEach { scene ->
                Box(Modifier.fillMaxWidth().height(96.dp)) {
                    SkyBackground(scene, isNight = false, Modifier.matchParentSize())
                    FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WeatherGlyph.entries.forEach { SkyWeatherIcon(it, lightOnSky = false, Modifier.size(28.dp)) }
                    }
                }
            }
        }
    }
}

@Preview(name = "Niebo", widthDp = 420)
@Composable
private fun SkyGalleryPreview() {
    Column {
        listOf(false, true).forEach { night ->
            Row(Modifier.fillMaxWidth()) {
                SkyScene.entries.forEach { scene ->
                    SkyBackground(scene, isNight = night, Modifier.width(60.dp).height(130.dp).clip(RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}
