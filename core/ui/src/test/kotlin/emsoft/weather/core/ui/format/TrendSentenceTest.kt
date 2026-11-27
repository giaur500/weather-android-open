package emsoft.weather.core.ui.format

import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.trend.Trend
import emsoft.weather.core.domain.trend.TrendHorizon
import emsoft.weather.core.domain.trend.TrendKind
import emsoft.weather.core.ui.TestFormat
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Jedno zwięzłe zdanie o nadchodzących zmianach — bez wartości liczbowych, dla 3 i 7 dni. */
class TrendSentenceTest {
    private val today = LocalDate.parse("2026-11-19")
    private val day2 = today.plusDays(2)
    private val day3 = today.plusDays(3)
    private val day5 = today.plusDays(5)
    private val day6 = today.plusDays(6)

    private val polish = TrendSentence(TestFormat.formatter())

    /** Zdanie z twardymi spacjami zamienionymi na zwykłe — czytelniej w oczekiwaniach. */
    private fun TrendSentence.text(trends: List<Trend>) = build(trends)?.replace(TrendSentence.NO_BREAK, ' ')

    @Test
    fun `no trends no sentence`() {
        assertNull(polish.build(emptyList()))
    }

    @Test
    fun `single temperature change in three and seven days`() {
        assertEquals(
            "W kolejnych 3 dniach nastąpi ochłodzenie.",
            polish.text(listOf(Trend(TrendKind.COOLING, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 7 dniach nastąpi ochłodzenie.",
            polish.text(listOf(Trend(TrendKind.COOLING, TrendHorizon.DAYS_7, day5))),
        )
        assertEquals(
            "W kolejnych 7 dniach nastąpi ocieplenie.",
            polish.text(listOf(Trend(TrendKind.WARMING, TrendHorizon.DAYS_7, day6))),
        )
    }

    @Test
    fun `single weather phenomenon uses the right polish verb number`() {
        assertEquals(
            "W kolejnych 3 dniach wystąpią znaczne opady deszczu.",
            polish.text(listOf(Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpią znaczne opady śniegu.",
            polish.text(listOf(Trend(TrendKind.SNOW, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpią burze.",
            polish.text(listOf(Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpią mgły.",
            polish.text(listOf(Trend(TrendKind.FOG, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpi marznący deszcz.",
            polish.text(listOf(Trend(TrendKind.FREEZING_RAIN, TrendHorizon.DAYS_3, day2))),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpi silny wiatr.",
            polish.text(listOf(Trend(TrendKind.WIND, TrendHorizon.DAYS_3, day2))),
        )
    }

    @Test
    fun `several phenomena in the same horizon merge cleanly into one sentence`() {
        assertEquals(
            "W kolejnych 3 dniach nastąpi ochłodzenie i wystąpią znaczne opady deszczu.",
            polish.text(
                listOf(
                    Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.COOLING, TrendHorizon.DAYS_3, day3),
                ),
            ),
        )
        assertEquals(
            "W kolejnych 3 dniach nastąpi ochłodzenie i wystąpi marznący deszcz.",
            polish.text(
                listOf(
                    Trend(TrendKind.COOLING, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.FREEZING_RAIN, TrendHorizon.DAYS_3, day2),
                ),
            ),
        )
        assertEquals(
            "W kolejnych 3 dniach nastąpi ochłodzenie oraz wystąpią burze i znaczne opady deszczu.",
            polish.text(
                listOf(
                    Trend(TrendKind.COOLING, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day3),
                ),
            ),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpią burze, znaczne opady deszczu i silny wiatr.",
            polish.text(
                listOf(
                    Trend(TrendKind.WIND, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day3),
                ),
            ),
        )
        assertEquals(
            "W kolejnych 3 dniach wystąpią marznący deszcz i silny wiatr.",
            polish.text(
                listOf(
                    Trend(TrendKind.WIND, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.FREEZING_RAIN, TrendHorizon.DAYS_3, day3),
                ),
            ),
        )
    }

    @Test
    fun `phenomena across both three-day and seven-day horizons form one sentence`() {
        val trends = listOf(
            Trend(TrendKind.COOLING, TrendHorizon.DAYS_7, day5),
            Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day2),
            Trend(TrendKind.WIND, TrendHorizon.DAYS_3, day3),
        )

        assertEquals(
            "W kolejnych 3 dniach wystąpią burze i silny wiatr, a w kolejnych 7 dniach nastąpi ochłodzenie.",
            polish.text(trends),
        )
    }

    @Test
    fun `at most three events are kept, preferring the nearer horizon and higher priority`() {
        val trends = listOf(
            Trend(TrendKind.FOG, TrendHorizon.DAYS_3, day2),
            Trend(TrendKind.WIND, TrendHorizon.DAYS_3, day2),
            Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day3),
            Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day3),
            Trend(TrendKind.COOLING, TrendHorizon.DAYS_7, day5),
        )

        // W oknie 3 dni cztery zjawiska: zostają 3 najważniejsze (burze, deszcz, wiatr), mgły i 7-dniowe odpadają.
        assertEquals(
            "W kolejnych 3 dniach wystąpią burze, znaczne opady deszczu i silny wiatr.",
            polish.text(trends),
        )
    }

    @Test
    fun `english collapses identical verbs without repetition`() {
        val english = TrendSentence(TestFormat.formatter(locale = TestFormat.american, units = UnitSystem.IMPERIAL))

        assertEquals(
            "In the next 3 days, expect cooling and heavy rain.",
            english.text(
                listOf(
                    Trend(TrendKind.COOLING, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.RAIN, TrendHorizon.DAYS_3, day3),
                ),
            ),
        )
        assertEquals(
            "In the next 3 days, expect thunderstorms, and in the next 7 days, expect cooling.",
            english.text(
                listOf(
                    Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day2),
                    Trend(TrendKind.COOLING, TrendHorizon.DAYS_7, day5),
                ),
            ),
        )
    }

    @Test
    fun `single-letter words and numbers stay bound to the following word`() {
        val trends = listOf(
            Trend(TrendKind.STORM, TrendHorizon.DAYS_3, day2),
            Trend(TrendKind.COOLING, TrendHorizon.DAYS_7, day5),
        )

        val sentence = polish.build(trends).orEmpty()

        assertEquals(
            "W\u00A0kolejnych 3\u00A0dniach wystąpią burze, a\u00A0w\u00A0kolejnych 7\u00A0dniach nastąpi ochłodzenie.",
            sentence,
        )
    }
}
