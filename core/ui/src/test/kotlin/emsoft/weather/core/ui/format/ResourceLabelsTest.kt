package emsoft.weather.core.ui.format

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.ui.di.UiFormatModule
import emsoft.weather.core.ui.di.weatherLabels
import kotlin.test.Test
import emsoft.weather.core.ui.TestFormat
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Etykiety formatowania pochodzą z zasobów w języku interfejsu. */
@RunWith(AndroidJUnit4::class)
class ResourceLabelsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    @Config(qualifiers = "pl")
    fun `polish labels`() {
        val labels = weatherLabels(context)

        assertEquals("Teraz", labels.now)
        assertEquals("Dziś", labels.today)
        assertEquals("km/godz.", labels.unit(UnitLabel.KILOMETERS_PER_HOUR))
        assertEquals("hPa", labels.unit(UnitLabel.HECTOPASCALS))
        assertEquals(listOf("Niski", "Średni", "Wysoki", "Bardzo wysoki", "Ekstremalny"), labels.uvLevels)
        assertEquals(listOf("Dobra", "Przeciętna", "Umiarkowana", "Zła", "Bardzo zła", "Skrajnie zła"), labels.airQualityCategories)
        assertEquals("%1\$s jakość powietrza", labels.airQualityHeadline)
        assertEquals("%1\$d godz. %2\$d min", labels.hoursAndMinutes)
        assertEquals("%1\$d min", labels.minutesOnly)
        assertEquals(UnitLabel.entries.toSet(), labels.units.keys)
    }

    @Test
    @Config(qualifiers = "pl")
    fun `polish trend phrases`() {
        assertEquals(TestFormat.polishTrends, weatherLabels(context).trends)
    }

    @Test
    @Config(qualifiers = "en")
    fun `labels of other languages match the built-in defaults`() {
        assertEquals(WeatherLabels(), weatherLabels(context))
    }

    @Test
    @Config(qualifiers = "pl-rPL")
    fun `providers read the current state of the device`() {
        val device = UiFormatModule.deviceFormatProvider(context).current()

        assertEquals("pl", device.locale.language)
        assertEquals("Teraz", UiFormatModule.weatherLabelsProvider(context).labels().now)
    }
}
