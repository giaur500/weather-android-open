package emsoft.weather.core.designsystem.sky

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import emsoft.weather.core.designsystem.R

/**
 * Ruch nad nieruchomym obrazem sceny (poza opadem): migoczące gwiazdy nocą, płynące chmury
 * albo mgła, pulsujące słońce za dnia, błyskawice w burzy. Spokojny — tło, nie atrakcja.
 *
 * @param stars liczba migoczących gwiazd na ekranie telefonu (tylko w nocy)
 * @param clouds płynące ławice chmur (tło całego nieba); `null` — bez
 * @param fog płynące plamy mgły
 * @param sun słońce z pulsującymi promieniami (tylko w dzień)
 * @param lightning błyskawice rozbłyskujące na przemian w kilku miejscach nieba
 */
@Immutable
data class SkyAmbience(
    val stars: Int = 0,
    val clouds: CloudCover? = null,
    val fog: Boolean = false,
    val sun: Boolean = false,
    val lightning: Boolean = false,
) {
    companion object {
        val NONE = SkyAmbience()
    }
}

/**
 * Scena nieba pod ekranem szczegółów; każda ma obraz dzienny i nocny, sceny z opadem także
 * spadający deszcz albo śnieg, a pozostałe — dyskretny ruch ([SkyAmbience]).
 *
 * @param particles liczba kropli albo płatków na ekranie telefonu
 */
enum class SkyScene(
    @DrawableRes val day: Int,
    @DrawableRes val night: Int,
    val precipitation: PrecipitationKind = PrecipitationKind.NONE,
    val particles: Int = 0,
    val ambience: SkyAmbience = SkyAmbience.NONE,
) {
    // Gwiazd tyle, ile było na nocnych obrazach, zanim zaczęła je rysować aplikacja.
    CLEAR(R.drawable.bg_sky_clear_day, R.drawable.bg_sky_clear_night, ambience = SkyAmbience(stars = 140, sun = true)),
    PARTLY_CLOUDY(
        R.drawable.bg_sky_partly_day, R.drawable.bg_sky_partly_night,
        ambience = SkyAmbience(stars = 70, clouds = CloudCover.PARTLY),
    ),
    CLOUDY(R.drawable.bg_sky_cloudy_day, R.drawable.bg_sky_cloudy_night, ambience = SkyAmbience(clouds = CloudCover.OVERCAST)),
    RAIN(R.drawable.bg_sky_rain_day, R.drawable.bg_sky_rain_night, PrecipitationKind.RAIN, particles = 110),
    SNOW(R.drawable.bg_sky_snow_day, R.drawable.bg_sky_snow_night, PrecipitationKind.SNOW, particles = 130),
    FOG(R.drawable.bg_sky_fog_day, R.drawable.bg_sky_fog_night, ambience = SkyAmbience(fog = true)),
    STORM(
        R.drawable.bg_sky_storm_day, R.drawable.bg_sky_storm_night, PrecipitationKind.RAIN, particles = 70,
        ambience = SkyAmbience(lightning = true),
    ),
}

/**
 * Tło nieba wypełniające dostępne miejsce; treść ekranu przewija się nad nim. Obraz stoi, a nad nim
 * od dołu: migoczące gwiazdy (noc), płynące ławice chmur albo plamy mgły (pod napisami nagłówka
 * przerzedzone), pulsujące słońce (dzień), błyskawice, przyciemnienie i na wierzchu opad.
 * Wszystkie warstwy biorą czas z jednego zegara.
 *
 * @param dimmed przyciemnienie dziennego nieba w ciemnym motywie — bez jaskrawych powierzchni,
 *   ale z charakterem dnia (błękit, chmury, słońce, opad)
 * @param clearTop dolna krawędź paska tytułu od góry tła: nad nią niebo zostaje czyste — chmury,
 *   mgła i błyskawice zaczynają się pod paskiem. `Dp.Unspecified` (pasek jeszcze niezmierzony) —
 *   tych warstw na razie nie ma
 */
@Composable
fun SkyBackground(
    scene: SkyScene,
    isNight: Boolean,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    clearTop: Dp = 0.dp,
) {
    val clock = rememberSkyTime()
    // Ta sama funkcja przez całe życie tła — warstwy nie przebudowują swoich pędzli przy przekomponowaniu.
    val time = remember(clock) { { clock.doubleValue } }
    val ambience = scene.ambience
    Box(modifier) {
        Image(
            painter = painterResource(if (isNight) scene.night else scene.day),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
        )
        if (isNight) TwinklingStars(ambience.stars, time, Modifier.matchParentSize())
        // Bez znanej krawędzi paska tytułu nie wiadomo, gdzie może zacząć się chmura — poczekaj klatkę.
        if (clearTop.isSpecified) {
            ambience.clouds?.let { DriftingClouds(it, isNight, time, Modifier.matchParentSize(), clearTop) }
            if (ambience.fog) DriftingFog(isNight, time, Modifier.matchParentSize(), clearTop)
        }
        if (!isNight && ambience.sun) SunRays(time, Modifier.matchParentSize())
        if (ambience.lightning && clearTop.isSpecified) Lightning(time, Modifier.matchParentSize(), clearTop)
        if (dimmed) Box(Modifier.matchParentSize().background(DIM_SCRIM))
        Precipitation(scene.precipitation, scene.particles, time, Modifier.matchParentSize())
    }
}

/** Warstwa przyciemniająca: kolor nocnego tła ciemnego motywu, częściowo przezroczysty. */
private val DIM_SCRIM = Color(0xFF07092F).copy(alpha = 0.62f)
