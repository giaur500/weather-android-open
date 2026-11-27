package emsoft.weather.core.designsystem

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.geometry.Size
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.designsystem.icon.UiGlyph
import emsoft.weather.core.designsystem.icon.WeatherGlyph
import emsoft.weather.core.designsystem.shape.windArrowPath
import emsoft.weather.core.designsystem.shape.scallopPath
import emsoft.weather.core.designsystem.sky.SkyScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Wygenerowane grafiki muszą dać się wczytać — błąd w pliku zasobu wyszedłby dopiero na ekranie.
 * Tryb grafiki natywnej, żeby obrazy WebP były naprawdę dekodowane.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GeneratedResourcesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `every weather glyph has all three variants`() {
        WeatherGlyph.entries.forEach { glyph ->
            assertNotNull(ContextCompat.getDrawable(context, glyph.onLight), "$glyph na jasne tło")
            assertNotNull(ContextCompat.getDrawable(context, glyph.onDark), "$glyph na ciemne tło")
            assertNotNull(ContextCompat.getDrawable(context, glyph.onSky), "$glyph na dzienne niebo")
        }
        assertEquals(26, WeatherGlyph.entries.size)
        assertEquals(26, WeatherGlyph.entries.map { it.onSky }.toSet().size, "każdy glif ma własny rysunek na niebo")
    }

    @Test
    fun `every interface glyph loads`() {
        UiGlyph.entries.forEach { glyph ->
            assertNotNull(ContextCompat.getDrawable(context, glyph.drawable), glyph.name)
        }
    }

    @Test
    fun `every sky scene has a day and a night image`() {
        SkyScene.entries.forEach { scene ->
            listOf(scene.day, scene.night).forEach { id ->
                val drawable = assertIs<BitmapDrawable>(ContextCompat.getDrawable(context, id), scene.name)
                assertTrue(drawable.intrinsicHeight > drawable.intrinsicWidth, "tło ${scene.name} jest pionowe")
            }
        }
    }

    @Test
    fun `tile shapes fit their bounds`() {
        val size = Size(200f, 200f)

        listOf(scallopPath(size, lobes = 12, depth = 0.055f), windArrowPath(size, rotationDegrees = 135f)).forEach {
            val bounds = it.getBounds()
            assertTrue(bounds.left >= -0.5f && bounds.top >= -0.5f, "kształt nie wychodzi poza pole: $bounds")
            assertTrue(bounds.right <= 200.5f && bounds.bottom <= 200.5f, "kształt nie wychodzi poza pole: $bounds")
            assertTrue(bounds.width > 120f && bounds.height > 120f, "kształt wypełnia pole: $bounds")
        }
    }
}
