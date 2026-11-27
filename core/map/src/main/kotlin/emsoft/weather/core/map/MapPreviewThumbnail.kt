package emsoft.weather.core.map

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import emsoft.weather.core.domain.model.Geocode
import emsoft.weather.core.domain.model.RadarFrame
import java.util.Locale

/**
 * Lekki statyczny podgląd mapy pogody do kafelka „Mapa pogody” na ekranie szczegółów prognozy.
 *
 * Na urządzeniu renderuje w tle wektorową mapę OpenFreeMap + bieżącą klatkę radaru przez
 * [MapPreviewSnapshotter] (z pamięcią podręczną LRU), bez osadzania żywego `MapView` w `LazyColumn`.
 * W podglądzie Compose i testach Robolectric rysuje stonowane tło zastępcze z czerwoną pinezką.
 */
@Composable
fun MapPreviewThumbnail(
    geocode: Geocode,
    darkTheme: Boolean,
    radarFrame: RadarFrame?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val inspectionMode = LocalInspectionMode.current
    val configuration = LocalConfiguration.current
    val languageCode = remember(configuration) {
        configuration.locales.get(0)?.language ?: Locale.getDefault().language
    }
    val entryPoint = remember(context, inspectionMode) {
        if (!inspectionMode && MapLibreRuntime.isNativeSupported()) {
            MapLibreRuntime.entryPointOrNull(context)
        } else {
            null
        }
    }

    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    var bitmap by remember(geocode, darkTheme, languageCode, radarFrame?.timestamp) {
        mutableStateOf(
            if (entryPoint != null && sizePx.width > 0 && sizePx.height > 0) {
                entryPoint.previewSnapshotter().cachedOrNull(
                    geocode = geocode,
                    darkTheme = darkTheme,
                    languageCode = languageCode,
                    radarFrame = radarFrame,
                    widthPx = sizePx.width,
                    heightPx = sizePx.height,
                )
            } else {
                null
            },
        )
    }

    LaunchedEffect(entryPoint, geocode, darkTheme, languageCode, radarFrame?.tileUrlTemplate, sizePx) {
        val snapshotter = entryPoint?.previewSnapshotter() ?: return@LaunchedEffect
        if (sizePx.width <= 0 || sizePx.height <= 0) return@LaunchedEffect
        val rendered = snapshotter.render(
            geocode = geocode,
            darkTheme = darkTheme,
            languageCode = languageCode,
            radarFrame = radarFrame,
            widthPx = sizePx.width,
            heightPx = sizePx.height,
            pixelRatio = density.density,
        )
        if (rendered != null) {
            bitmap = rendered
        }
    }

    val pinBitmap = remember(density.density) { MapPinBitmap.create(density.density, sizeDp = 30f) }

    Box(
        modifier = modifier.onSizeChanged { measured ->
            if (measured.width > 0 && measured.height > 0) sizePx = measured
        },
        contentAlignment = Alignment.Center,
    ) {
        val ready = bitmap
        if (ready != null) {
            Image(
                bitmap = ready.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            MapPlaceholderBackground(darkTheme = darkTheme, modifier = Modifier.fillMaxSize())
        }

        // Grot pinezki wskazuje dokładnie środek podglądu (współrzędne lokalizacji).
        Image(
            bitmap = pinBitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(width = 30.dp, height = 38.dp)
                .offset(y = (-17).dp),
        )
    }
}

/** Stonowane, kartograficzne tło na czas ładowania snapshotu oraz w testach JVM/podglądach. */
@Composable
internal fun MapPlaceholderBackground(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg = if (darkTheme) Color(0xFF1F242D) else Color(0xFFEAF0EC)
    val grid = if (darkTheme) Color(0xFF2B3240) else Color(0xFFD5E0D9)
    val road = if (darkTheme) Color(0xFF353E4E) else Color(0xFFC3D4CB)

    Canvas(modifier.background(bg)) {
        val step = size.minDimension / 4f
        if (step <= 0f) return@Canvas
        var x = step
        while (x < size.width) {
            drawLine(grid, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
            y += step
        }
        drawLine(road, Offset(0f, size.height * 0.65f), Offset(size.width, size.height * 0.35f), strokeWidth = 4f)
        drawLine(road, Offset(size.width * 0.3f, 0f), Offset(size.width * 0.7f, size.height), strokeWidth = 3f)
    }
}
