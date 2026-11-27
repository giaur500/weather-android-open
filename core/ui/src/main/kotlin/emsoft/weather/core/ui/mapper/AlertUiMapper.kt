package emsoft.weather.core.ui.mapper

import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.WeatherAlert
import emsoft.weather.core.domain.model.activeAt
import emsoft.weather.core.domain.trend.ForecastTrends
import emsoft.weather.core.ui.format.TrendSentence
import emsoft.weather.core.ui.format.WeatherFormatter
import emsoft.weather.core.ui.model.AlertBadgeUi
import emsoft.weather.core.ui.model.AlertUi
import emsoft.weather.core.ui.model.SynopticCommentaryUi
import emsoft.weather.core.ui.model.TrendsUi
import java.time.Instant
import java.time.LocalDate

/** Mapowanie ostrzeżeń pogodowych i kafelka „Nadchodzące zmiany”. */
internal class AlertUiMapper(private val format: WeatherFormatter) {

    fun alerts(forecast: Forecast, now: Instant): List<AlertUi> =
        forecast.alerts.activeAt(now).map(::alert)

    fun alertBadge(forecast: Forecast, now: Instant): AlertBadgeUi? {
        val active = forecast.alerts.activeAt(now)
        val top = active.firstOrNull() ?: return null
        return AlertBadgeUi(top.title, top.severity.level, more = active.size - 1)
    }

    fun trends(forecast: Forecast, today: LocalDate?): TrendsUi? {
        today ?: return null
        val sentence = TrendSentence(format)
        val selected = sentence.select(ForecastTrends.detect(forecast, today))
        val text = sentence.buildSelected(selected) ?: return null
        return TrendsUi(text, selected.minOf { it.date }.toString())
    }

    fun synopticCommentary(forecast: Forecast): SynopticCommentaryUi? {
        val commentary = forecast.synopticCommentary ?: return null
        return SynopticCommentaryUi(
            id = commentary.id,
            title = commentary.title,
            body = commentary.body,
            author = commentary.author,
            publishedAt = commentary.publishedAt?.let(format::dateTime),
            source = commentary.source,
            sourceUrl = commentary.sourceUrl,
        )
    }

    private fun alert(alert: WeatherAlert): AlertUi {
        // Treść w języku systemu, a gdy wystawca jej nie podał — po angielsku.
        val text = alert.textFor(format.language)
        return AlertUi(
            id = alert.id,
            level = alert.severity.level,
            title = alert.title,
            from = alert.start?.let(format::dateTime),
            to = alert.end?.let(format::dateTime),
            description = text?.description ?: text?.overview,
            instruction = text?.instruction,
            issuer = alert.issuer,
            source = alert.source,
            sourceUrl = alert.source?.takeIf { it.contains(METEOALARM, ignoreCase = true) }?.let { METEOALARM_URL },
            disclaimer = alert.disclaimer,
        )
    }

    private companion object {
        const val METEOALARM = "MeteoAlarm"
        const val METEOALARM_URL = "https://meteoalarm.org"
    }
}
