package emsoft.weather

import androidx.activity.BackEventCompat
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import emsoft.weather.core.ui.component.UiTestTags
import emsoft.weather.feature.daily.ui.DailyTestTags
import emsoft.weather.feature.forecast.ui.ForecastTestTags
import emsoft.weather.feature.locations.ui.LocationsTestTags
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ekrany zmieniają się od razu, bez animacji — jak rozmowy w Wiadomościach Google. Nowy ekran leży nad
 * starym od pierwszej klatki, a stary znika z kompozycji po trzech klatkach (animacja przejścia trzymałaby
 * go przez całe 450 ms). Gest „wstecz" niczego nie przesuwa: do puszczenia widać zamykany ekran, po
 * puszczeniu poprzedni.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "pl-w450dp-h990dp")
class ScreenSwitchTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val augustow = hasTestTag(LocationsTestTags.SAVED_CARD) and hasText("Augustów")
    private val day = hasTestTag(UiTestTags.DAY) and hasText("17.09")

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shown(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** Wykonuje [action] przy zatrzymanym zegarze i przepuszcza [count] klatek. */
    private fun withinFrames(count: Int, action: () -> Unit) {
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        action()
        frames(count)
    }

    /** Kolejne klatki; jak na urządzeniu, między klatkami wątek UI kończy zaległe zadania. */
    private fun frames(count: Int) = repeat(count) {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun release() {
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    private fun pixels(image: ImageBitmap): IntArray {
        val bitmap = image.asAndroidBitmap()
        return IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }
    }

    @Test
    fun `screens switch at once both ways`() {
        waitForTag(LocationsTestTags.SAVED_CARD)

        withinFrames(SWITCH_FRAMES) { composeRule.onNode(augustow).performClick() }
        assertTrue(shown(ForecastTestTags.TEMPERATURE), "szczegóły widać od razu")
        assertTrue(!shown(LocationsTestTags.SAVED_CARD), "listy już nie ma — nie odjeżdża w animacji")
        release()

        composeRule.onNode(day).performScrollTo()
        withinFrames(SWITCH_FRAMES) { composeRule.onNode(day).performClick() }
        assertTrue(shown(DailyTestTags.DATE), "prognoza wielodniowa od razu")
        assertTrue(!shown(ForecastTestTags.TEMPERATURE), "szczegółów już nie ma")
        release()

        withinFrames(SWITCH_FRAMES) { composeRule.onNodeWithTag(UiTestTags.BACK).performClick() }
        assertTrue(shown(ForecastTestTags.TEMPERATURE), "po powrocie od razu szczegóły")
        assertTrue(!shown(DailyTestTags.DATE), "zamknięty ekran znika od razu")
        release()
    }

    @Test
    fun `back gesture shows nothing until released, then switches at once`() {
        waitForTag(LocationsTestTags.SAVED_CARD)
        composeRule.onNode(augustow).performClick()
        waitForTag(ForecastTestTags.TEMPERATURE)
        composeRule.onNode(day).performScrollTo().performClick()
        waitForTag(DailyTestTags.DATE)
        val dispatcher = composeRule.activity.onBackPressedDispatcher
        fun gesture(progress: Float) = BackEventCompat(
            touchX = 449f,
            touchY = 495f,
            progress = progress,
            swipeEdge = BackEventCompat.EDGE_RIGHT,
        )
        val before = pixels(composeRule.onRoot().captureToImage())

        withinFrames(10) {
            dispatcher.dispatchOnBackStarted(gesture(0f))
            dispatcher.dispatchOnBackProgressed(gesture(0.6f))
        }
        val during = pixels(composeRule.onRoot().captureToImage())
        assertTrue(before.contentEquals(during), "w czasie gestu ekran się nie zmienia")
        withinFrames(GESTURE_FRAMES) { dispatcher.dispatchOnBackCancelled() }
        assertTrue(shown(DailyTestTags.DATE), "po anulowaniu gestu zostaje ten sam ekran")
        release()

        withinFrames(10) {
            dispatcher.dispatchOnBackStarted(gesture(0f))
            dispatcher.dispatchOnBackProgressed(gesture(0.6f))
        }
        dispatcher.onBackPressed()
        frames(GESTURE_FRAMES)
        assertTrue(shown(ForecastTestTags.TEMPERATURE), "po puszczeniu od razu szczegóły")
        assertTrue(!shown(DailyTestTags.DATE), "zamknięty ekran znika od razu")
        release()
    }

    private companion object {
        /** Klatki od stuknięcia do zniknięcia starego ekranu (ok. 64 ms). */
        const val SWITCH_FRAMES = 4

        /** Klatki od puszczenia gestu do zniknięcia zamykanego ekranu (ok. 96 ms). */
        const val GESTURE_FRAMES = 6
    }
}
