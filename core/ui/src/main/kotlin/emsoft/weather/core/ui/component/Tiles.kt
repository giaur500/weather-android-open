package emsoft.weather.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.UiIcon
import emsoft.weather.core.designsystem.shape.ScallopShape
import emsoft.weather.core.designsystem.shape.windArrowPath
import emsoft.weather.core.designsystem.theme.UnitTextStyle
import emsoft.weather.core.designsystem.theme.WeatherColors
import emsoft.weather.core.designsystem.theme.WeatherThemeTokens
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.model.AirQualityTileUi
import emsoft.weather.core.ui.model.HumidityTileUi
import emsoft.weather.core.ui.model.MetricKind
import emsoft.weather.core.ui.model.PrecipKind
import emsoft.weather.core.ui.model.PrecipTileUi
import emsoft.weather.core.ui.model.PressureTileUi
import emsoft.weather.core.ui.model.SunTileUi
import emsoft.weather.core.ui.model.TilesUi
import emsoft.weather.core.ui.model.UvTileUi
import emsoft.weather.core.ui.model.VisibilityTileUi
import emsoft.weather.core.ui.model.WindTileUi
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Kafelki warunków. Każdy jest kwadratem o własnym kształcie (zaokrąglony kwadrat, koło,
 * falbanka) i rysuje swoją miarę: strzałkę wiatru, drogę słońca, falę wilgotności, łuk ciśnienia.
 */

/** Najmniejsza szerokość kafelka, od której siatka dokłada kolejną kolumnę. */
private val TILE_MIN_WIDTH = 200.dp
private val TILE_GAP = 15.dp
private const val MIN_COLUMNS = 2
private const val MAX_COLUMNS = 4

/**
 * Siatka kafelków dopasowująca liczbę kolumn do szerokości: dwie na telefonie, więcej na
 * tablecie. Rysuje tylko kafelki, dla których są dane.
 *
 * @param onMetricClick otwarcie ekranu godzinowego miary; `null`, gdy danych godzinowych nie ma
 *   (dalsze dni prognozy) — kafelki nie są wtedy klikalne
 * @param onSunClick otwarcie ekranu wschodu i zachodu słońca z kafelka słońca
 */
@Composable
fun TilesGrid(
    tiles: TilesUi,
    onMetricClick: ((MetricKind) -> Unit)?,
    modifier: Modifier = Modifier,
    onSunClick: (() -> Unit)? = null,
    onAirQualityClick: (() -> Unit)? = null,
) {
    val cells = tileCells(tiles, onMetricClick, onSunClick, onAirQualityClick)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = tileColumns(maxWidth)
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            cells.chunked(columns).forEach { row ->
                TilesRow(row, columns)
            }
        }
    }
}

/**
 * Dodaje wiersze kafelków bezpośrednio do leniwej listy (`LazyColumn`), bez zagnieżdżonego
 * `BoxWithConstraints` — kafelki poniżej krawędzi ekranu powstają dopiero przy przewijaniu,
 * a odstęp pionowy między wierszami zgadza się z odstępem sekcji (`15.dp`).
 */
fun LazyListScope.tilesGridItems(
    tiles: TilesUi,
    contentWidth: Dp,
    onMetricClick: ((MetricKind) -> Unit)?,
    onSunClick: (() -> Unit)? = null,
    onAirQualityClick: (() -> Unit)? = null,
) {
    val cells = tileCells(tiles, onMetricClick, onSunClick, onAirQualityClick)
    if (cells.isEmpty()) return
    val columns = tileColumns(contentWidth)
    val rows = cells.chunked(columns)
    items(
        count = rows.size,
        key = { index -> "tiles_row_$index" },
        contentType = { "tiles_row" },
    ) { index ->
        TilesRow(rows[index], columns)
    }
}

@Composable
private fun TilesRow(row: List<@Composable (Modifier) -> Unit>, columns: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
        row.forEach { cell -> cell(Modifier.weight(1f)) }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

private fun tileCells(
    tiles: TilesUi,
    onMetricClick: ((MetricKind) -> Unit)?,
    onSunClick: (() -> Unit)?,
    onAirQualityClick: (() -> Unit)?,
): List<@Composable (Modifier) -> Unit> {
    fun open(kind: MetricKind): (() -> Unit)? = onMetricClick?.let { click -> { click(kind) } }
    return buildList {
        tiles.precipitation?.let { tile -> add { PrecipitationTile(tile, it, onClick = open(MetricKind.PRECIPITATION)) } }
        tiles.wind?.let { tile -> add { WindTile(tile, it, onClick = open(MetricKind.WIND)) } }
        tiles.sun?.let { tile -> add { SunTile(tile, it, onClick = onSunClick) } }
        tiles.uv?.let { tile -> add { UvTile(tile, it, onClick = open(MetricKind.UV)) } }
        tiles.airQuality?.let { tile -> add { AirQualityTile(tile, it, onClick = onAirQualityClick) } }
        tiles.visibility?.let { tile -> add { VisibilityTile(tile, it, onClick = open(MetricKind.VISIBILITY)) } }
        tiles.humidity?.let { tile -> add { HumidityTile(tile, it, onClick = open(MetricKind.HUMIDITY)) } }
        tiles.pressure?.let { tile -> add { PressureTile(tile, it, onClick = open(MetricKind.PRESSURE)) } }
    }
}

/** Liczba kolumn siatki kafelków dla dostępnej szerokości. */
internal fun tileColumns(width: Dp): Int = (width / TILE_MIN_WIDTH).toInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)

@Composable
fun PrecipitationTile(tile: PrecipTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    TileSurface(CardShape, UiTestTags.TILE_PRECIPITATION, modifier, onClick) {
        TileHeader(
            UiGlyph.PRECIPITATION,
            stringResource(R.string.ui_tile_precipitation),
            Modifier.align(Alignment.TopCenter).padding(top = 18.dp, start = 12.dp, end = 12.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 10.dp, bottom = 30.dp)) {
            ValueWithUnit(tile.amount.value, tile.amount.unit)
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    when (tile.kind) {
                        PrecipKind.RAIN -> R.string.ui_tile_precipitation_rain
                        PrecipKind.SNOW -> R.string.ui_tile_precipitation_snow
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun WindTile(tile: WindTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = WeatherThemeTokens.colors
    TileSurface(CircleShape, UiTestTags.TILE_WIND, modifier, onClick) {
        val rotation = tile.arrowRotation
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                if (rotation != null) {
                    // Grot (wierzchołek naprzeciw wcięcia) wskazuje, dokąd wieje wiatr: przy wietrze
                    // południowym na północ (w górę). Strzałka jest większa od koła kafelka — jej
                    // zaokrąglone rogi sięgają prawie do brzegu.
                    val arrow = Size(size.width * ARROW_SCALE, size.height * ARROW_SCALE)
                    val path = windArrowPath(arrow, rotation)
                    val dx = (size.width - arrow.width) / 2f
                    val dy = (size.height - arrow.height) / 2f
                    onDrawBehind {
                        translate(dx, dy) { drawPath(path, colors.accent) }
                    }
                } else {
                    // Kierunek nieznany albo zmienny: zamiast strzałki neutralne koło.
                    val radius = size.minDimension * CALM_RADIUS
                    onDrawBehind {
                        drawCircle(colors.accent, radius = radius)
                    }
                }
            },
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            TileHeader(UiGlyph.WIND, stringResource(R.string.ui_tile_wind))
            Spacer(Modifier.height(4.dp))
            ValueWithUnit(tile.speed.value, tile.speed.unit, valueStyle = MaterialTheme.typography.headlineMedium)
            if (tile.from != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.ui_tile_wind_from, tile.from),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun SunTile(tile: SunTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = WeatherThemeTokens.colors
    val pathColors = remember(colors) {
        SunPathColors(
            above = colors.accent,
            below = colors.accent.copy(alpha = 0.22f),
            ground = colors.accentMuted,
            horizon = colors.onCard.copy(alpha = 0.22f),
            marker = colors.sunMarker,
            markerRing = colors.card,
        )
    }
    TileSurface(CardShape, UiTestTags.TILE_SUN, modifier, onClick) {
        SunPathCanvas(
            colors = pathColors,
            horizon = SUN_HORIZON,
            amplitude = SUN_AMPLITUDE,
            position = tile.progress?.let(::sunPathPosition),
            modifier = Modifier.matchParentSize(),
        )
        TileHeader(
            UiGlyph.SUNRISE,
            stringResource(R.string.ui_tile_sun),
            Modifier.align(Alignment.TopStart).padding(top = 18.dp, start = 18.dp, end = 14.dp),
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tile.sunrise?.let { SunTime(UiGlyph.SUNRISE, stringResource(R.string.ui_tile_sunrise), it) }
            tile.sunset?.let { SunTime(UiGlyph.SUNSET, stringResource(R.string.ui_tile_sunset), it) }
        }
    }
}

@Composable
private fun SunTime(icon: UiGlyph, description: String, time: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiIcon(icon, Modifier.size(16.dp), contentDescription = description)
        Spacer(Modifier.width(6.dp))
        Text(time, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun UvTile(tile: UvTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    TileSurface(UV_SCALLOP_SHAPE, UiTestTags.TILE_UV, modifier, onClick) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                val center = Offset(size.width / 2f, size.height / 2f)
                val orbit = size.minDimension * UV_ORBIT
                val activeRadius = 6.5.dp.toPx()
                val inactiveRadius = 5.dp.toPx()
                val dots = WeatherColors.uvScale.mapIndexed { index, color ->
                    // Pięć kropek na dolnym łuku: od lewej (150°) do prawej (30°), oś y w dół.
                    val angle = Math.toRadians(UV_FIRST_ANGLE - UV_ANGLE_STEP * index)
                    val active = index == tile.level
                    UvDot(
                        color = if (active) color else color.copy(alpha = 0.22f),
                        radius = if (active) activeRadius else inactiveRadius,
                        center = Offset(center.x + orbit * cos(angle).toFloat(), center.y + orbit * sin(angle).toFloat()),
                    )
                }
                onDrawBehind {
                    dots.forEach { dot -> drawCircle(dot.color, dot.radius, dot.center) }
                }
            },
        )
        Column(
            modifier = Modifier.align(Alignment.Center).offset(y = (-10).dp).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TileHeader(UiGlyph.UV, stringResource(R.string.ui_tile_uv))
            Spacer(Modifier.height(6.dp))
            Text(tile.index, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
            if (tile.description != null) {
                Text(
                    tile.description,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun AirQualityTile(tile: AirQualityTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    TileSurface(CardShape, UiTestTags.TILE_AIR_QUALITY, modifier, onClick) {
        TileHeader(
            UiGlyph.AIR,
            stringResource(R.string.ui_tile_air_quality),
            Modifier.align(Alignment.TopCenter).padding(top = 18.dp, start = 12.dp, end = 12.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 30.dp)) {
            AirQualityScaleBar(tile.position, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Text(tile.caption, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun VisibilityTile(tile: VisibilityTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = WeatherThemeTokens.colors
    TileSurface(CircleShape, UiTestTags.TILE_VISIBILITY, modifier, onClick) {
        Box(Modifier.matchParentSize().padding(9.dp).clip(VISIBILITY_SCALLOP_SHAPE).background(colors.accent))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            TileHeader(UiGlyph.VISIBILITY, stringResource(R.string.ui_tile_visibility))
            Spacer(Modifier.height(8.dp))
            ValueWithUnit(tile.distance.value, tile.distance.unit)
        }
    }
}

@Composable
fun HumidityTile(tile: HumidityTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = WeatherThemeTokens.colors
    TileSurface(CardShape, UiTestTags.TILE_HUMIDITY, modifier, onClick) {
        Spacer(
            Modifier.matchParentSize().drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                // Tafla nigdy nie znika ani nie zalewa nagłówka — skrajne wartości są dociągane do brzegów.
                val level = size.height * (1f - tile.fraction.coerceIn(HUMIDITY_MIN_FILL, HUMIDITY_MAX_FILL))
                val amplitude = 4.dp.toPx()
                val wavelength = size.width / HUMIDITY_WAVES
                val water = Path().apply {
                    moveTo(0f, level)
                    for (step in 0..HUMIDITY_STEPS) {
                        val x = size.width * step / HUMIDITY_STEPS
                        lineTo(x, level + amplitude * sin(2f * PI.toFloat() * x / wavelength))
                    }
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                onDrawBehind {
                    drawPath(water, colors.accent)
                }
            },
        )
        TileHeader(
            UiGlyph.HUMIDITY,
            stringResource(R.string.ui_tile_humidity),
            Modifier.align(Alignment.TopCenter).padding(top = 18.dp, start = 12.dp, end = 12.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 12.dp, bottom = 18.dp)) {
            Text(tile.percent, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            if (tile.dewPoint != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(DEW_POINT_SIZE).background(colors.dewPoint, CircleShape), contentAlignment = Alignment.Center) {
                        Text(
                            tile.dewPoint,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onDewPoint,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.ui_tile_dew_point), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            } else {
                // Wartość zostaje na tej samej wysokości co w kafelku z punktem rosy.
                Spacer(Modifier.height(DEW_POINT_SIZE))
            }
        }
    }
}

@Composable
fun PressureTile(tile: PressureTileUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = WeatherThemeTokens.colors
    TileSurface(CircleShape, UiTestTags.TILE_PRESSURE, modifier, onClick) {
        Spacer(
            Modifier.matchParentSize().padding(8.dp).drawWithCache {
                if (size.isEmpty()) return@drawWithCache onDrawBehind {}
                val stroke = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                val inset = stroke.width / 2f
                val topLeft = Offset(inset, inset)
                val arcSize = Size(
                    (size.width - stroke.width).coerceAtLeast(0f),
                    (size.height - stroke.width).coerceAtLeast(0f),
                )
                val filled = GAUGE_SWEEP * tile.fraction.coerceIn(0f, 1f)
                onDrawBehind {
                    // Łuk 270° otwarty u dołu: od lewego dolnego rogu przez górę do prawego dolnego.
                    drawArc(colors.gaugeTrack, GAUGE_START, GAUGE_SWEEP, false, topLeft, arcSize, style = stroke)
                    if (filled > 0f) {
                        drawArc(colors.gauge, GAUGE_START, filled, false, topLeft, arcSize, style = stroke)
                    }
                }
            },
        )
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TileHeader(UiGlyph.PRESSURE, stringResource(R.string.ui_tile_pressure))
            Spacer(Modifier.height(if (tile.surfaceValue != null) 4.dp else 8.dp))
            Text(tile.value.value, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
            Spacer(Modifier.height(if (tile.surfaceValue != null) 2.dp else 6.dp))
            Text(tile.value.unit, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            if (tile.surfaceValue != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.ui_tile_pressure_surface, tile.surfaceValue.text),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(UiTestTags.TILE_PRESSURE_SURFACE),
                )
            }
        }
    }
}

@Composable
private fun TileSurface(
    shape: Shape,
    tag: String,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = WeatherThemeTokens.colors
    val base = modifier.aspectRatio(1f).testTag(tag)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = base, shape = shape, color = colors.card, contentColor = colors.onCard) {
            Box(Modifier.fillMaxSize(), content = content)
        }
    } else {
        Surface(
            modifier = base.semantics(mergeDescendants = true) {},
            shape = shape,
            color = colors.card,
            contentColor = colors.onCard,
        ) {
            Box(Modifier.fillMaxSize(), content = content)
        }
    }
}

@Composable
private fun TileHeader(icon: UiGlyph, title: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        UiIcon(icon, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ValueWithUnit(
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.headlineLarge,
) {
    Row(modifier) {
        Text(value, style = valueStyle, modifier = Modifier.alignByBaseline(), maxLines = 1, softWrap = false)
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            Text(unit, style = UnitTextStyle, modifier = Modifier.alignByBaseline(), maxLines = 1, softWrap = false)
        }
    }
}

private const val CALM_RADIUS = 0.34f
private const val ARROW_SCALE = 1.14f

private const val SUN_HORIZON = 0.52f
private const val SUN_AMPLITUDE = 0.15f

private const val UV_ORBIT = 0.385f
private const val UV_FIRST_ANGLE = 150.0
private const val UV_ANGLE_STEP = 30.0

private const val HUMIDITY_MIN_FILL = 0.07f
private const val HUMIDITY_MAX_FILL = 0.9f
private const val HUMIDITY_WAVES = 3.2f
private const val HUMIDITY_STEPS = 64
private val DEW_POINT_SIZE = 46.dp

private const val GAUGE_START = 135f
private const val GAUGE_SWEEP = 270f

private class UvDot(val color: Color, val radius: Float, val center: Offset)

private val UV_SCALLOP_SHAPE = ScallopShape()
private val VISIBILITY_SCALLOP_SHAPE = ScallopShape(lobes = 14, depth = 0.03f)
