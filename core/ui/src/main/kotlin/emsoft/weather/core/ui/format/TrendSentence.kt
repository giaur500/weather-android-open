package emsoft.weather.core.ui.format

import emsoft.weather.core.domain.trend.Trend
import emsoft.weather.core.domain.trend.TrendHorizon
import emsoft.weather.core.domain.trend.TrendKind

/**
 * Jedno zwięzłe zdanie o nadchodzących zmianach pogody, bez wartości liczbowych — np.
 * „W kolejnych 3 dniach nastąpi ochłodzenie i wystąpią znaczne opady deszczu.” albo
 * „W kolejnych 3 dniach wystąpią burze, a w kolejnych 7 dniach nastąpi ochłodzenie.”
 *
 * Zjawiska z tego samego przedziału czasu (3 albo 7 dni) łączymy w jedną grupę; pokazujemy
 * najwyżej [MAX_EVENTS] najważniejszych i najbliższych zmian.
 */
internal class TrendSentence(private val format: WeatherFormatter) {
    private val phrases get() = format.trendPhrases

    /** Wybiera najwyżej [MAX_EVENTS] najważniejszych zmian (bliższy horyzont ma pierwszeństwo). */
    fun select(trends: List<Trend>): List<Trend> =
        trends
            .sortedWith(compareBy<Trend> { it.horizon }.thenBy { priority(it.kind) }.thenBy { it.date })
            .take(MAX_EVENTS)

    /** Zdanie dla [trends] albo `null`, gdy zmian nie ma. */
    fun build(trends: List<Trend>): String? = buildSelected(select(trends))

    /** Zdanie dla już wybranych zmian z [select]. */
    fun buildSelected(selected: List<Trend>): String? {
        if (selected.isEmpty()) return null
        val clauses = selected
            .groupBy { it.horizon }
            .entries
            .sortedBy { it.key }
            .map { (horizon, events) -> clause(horizon, events) }
        val text = clauses.joinToString(", ${phrases.nextHorizon} ")
        val sentence = format.capitalize(text).let { if (it.endsWith(".")) it else "$it." }
        return sentence
            .replace(singleLetter, "$1$NO_BREAK")
            .replace(numberBeforeWord, "$1$NO_BREAK")
    }

    private fun clause(horizon: TrendHorizon, events: List<Trend>): String {
        val prefix = when (horizon) {
            TrendHorizon.DAYS_3 -> phrases.next3Days
            TrendHorizon.DAYS_7 -> phrases.next7Days
        }
        val temp = events.filter { it.kind.isTemperature }.sortedBy { it.kind.ordinal }
        val weather = events.filterNot { it.kind.isTemperature }.sortedBy { displayOrder(it.kind) }

        val weatherVerb = if (weather.size == 1 && weather.single().kind.isSingular) {
            phrases.occurSingular
        } else {
            phrases.occurPlural
        }

        val predicate = when {
            weather.isEmpty() -> "${phrases.occurTemperature} ${join(temp.map(::label))}"
            temp.isEmpty() -> "$weatherVerb ${join(weather.map(::label))}"
            phrases.occurTemperature == weatherVerb ->
                "${phrases.occurTemperature} ${join((temp + weather).map(::label))}"
            else -> {
                val connector = if (weather.size >= 2) phrases.andAlso else phrases.and
                "${phrases.occurTemperature} ${join(temp.map(::label))} $connector $weatherVerb ${join(weather.map(::label))}"
            }
        }
        return "$prefix $predicate"
    }

    private fun label(trend: Trend): String = when (trend.kind) {
        TrendKind.COOLING -> phrases.cooling
        TrendKind.WARMING -> phrases.warming
        TrendKind.FREEZING_RAIN -> phrases.freezingRain
        TrendKind.STORM -> phrases.storm
        TrendKind.RAIN -> phrases.rain
        TrendKind.SNOW -> phrases.snow
        TrendKind.FOG -> phrases.fog
        TrendKind.WIND -> phrases.wind
    }

    /** „a”, „a i b”, „a, b i c”. */
    private fun join(parts: List<String>): String = when (parts.size) {
        1 -> parts.single()
        else -> parts.dropLast(1).joinToString(", ") + " ${phrases.and} " + parts.last()
    }

    /** Kolejność ważności przy obcinaniu do [MAX_EVENTS] w tym samym horyzoncie. */
    private fun priority(kind: TrendKind): Int = when (kind) {
        TrendKind.FREEZING_RAIN -> 0
        TrendKind.STORM -> 1
        TrendKind.RAIN -> 2
        TrendKind.SNOW -> 3
        TrendKind.COOLING, TrendKind.WARMING -> 4
        TrendKind.WIND -> 5
        TrendKind.FOG -> 6
    }

    /** Kolejność w wyliczeniu zjawisk: liczba mnoga przed pojedynczą dla poprawnej składni. */
    private fun displayOrder(kind: TrendKind): Int = when (kind) {
        TrendKind.STORM -> 0
        TrendKind.RAIN -> 1
        TrendKind.SNOW -> 2
        TrendKind.FOG -> 3
        TrendKind.FREEZING_RAIN -> 4
        TrendKind.WIND -> 5
        TrendKind.COOLING -> 6
        TrendKind.WARMING -> 7
    }

    private val TrendKind.isTemperature: Boolean
        get() = this == TrendKind.COOLING || this == TrendKind.WARMING

    private val TrendKind.isSingular: Boolean
        get() = this == TrendKind.FREEZING_RAIN || this == TrendKind.WIND

    companion object {
        const val MAX_EVENTS = 3

        /** Twarda spacja. */
        const val NO_BREAK = '\u00A0'

        private val singleLetter = Regex("(?<![\\p{L}\\p{N}])(\\p{L}) ")
        private val numberBeforeWord = Regex("(\\p{N}+) (?=\\p{L})")
    }
}
