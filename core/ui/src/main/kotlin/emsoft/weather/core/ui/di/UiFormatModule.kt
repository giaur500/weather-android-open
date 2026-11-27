package emsoft.weather.core.ui.di

import android.content.Context
import android.text.format.DateFormat
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import emsoft.weather.core.ui.R
import emsoft.weather.core.ui.format.DeviceFormat
import emsoft.weather.core.ui.format.DeviceFormatProvider
import emsoft.weather.core.ui.format.TrendPhrases
import emsoft.weather.core.ui.format.UnitLabel
import emsoft.weather.core.ui.format.WeatherLabels
import emsoft.weather.core.ui.format.WeatherLabelsProvider
import java.util.Locale

/**
 * Etykiety z zasobów i ustawienia urządzenia dla formatowania. Oba źródła czytają stan przy
 * każdym wywołaniu, więc zmiana języka albo formatu godziny działa bez restartu aplikacji.
 */
@Module
@InstallIn(SingletonComponent::class)
object UiFormatModule {

    @Provides
    fun weatherLabelsProvider(@ApplicationContext context: Context): WeatherLabelsProvider =
        WeatherLabelsProvider { weatherLabels(context) }

    @Provides
    fun deviceFormatProvider(@ApplicationContext context: Context): DeviceFormatProvider =
        DeviceFormatProvider {
            DeviceFormat(
                locale = context.resources.configuration.locales[0] ?: Locale.getDefault(),
                is24Hour = DateFormat.is24HourFormat(context),
            )
        }
}

/** Etykiety formatowania w języku, w którym [context] podaje zasoby. */
fun weatherLabels(context: Context): WeatherLabels = WeatherLabels(
    now = context.getString(R.string.ui_now),
    today = context.getString(R.string.ui_today),
    units = mapOf(
        UnitLabel.KILOMETERS_PER_HOUR to context.getString(R.string.ui_unit_kmh),
        UnitLabel.MILES_PER_HOUR to context.getString(R.string.ui_unit_mph),
        UnitLabel.MILLIMETERS to context.getString(R.string.ui_unit_mm),
        UnitLabel.CENTIMETERS to context.getString(R.string.ui_unit_cm),
        UnitLabel.INCHES to context.getString(R.string.ui_unit_in),
        UnitLabel.HECTOPASCALS to context.getString(R.string.ui_unit_hpa),
        UnitLabel.INCHES_OF_MERCURY to context.getString(R.string.ui_unit_inhg),
        UnitLabel.KILOMETERS to context.getString(R.string.ui_unit_km),
        UnitLabel.MILES to context.getString(R.string.ui_unit_mi),
    ),
    uvLevels = context.resources.getStringArray(R.array.ui_uv_levels).toList(),
    airQualityCategories = context.resources.getStringArray(R.array.ui_air_quality_categories).toList(),
    airQualityHeadline = context.getString(R.string.ui_air_quality_headline),
    hoursAndMinutes = context.getString(R.string.ui_duration_hours_minutes),
    minutesOnly = context.getString(R.string.ui_duration_minutes),
    trends = TrendPhrases(
        next3Days = context.getString(R.string.ui_trend_next_3_days),
        next7Days = context.getString(R.string.ui_trend_next_7_days),
        occurTemperature = context.getString(R.string.ui_trend_occur_temperature),
        occurSingular = context.getString(R.string.ui_trend_occur_singular),
        occurPlural = context.getString(R.string.ui_trend_occur_plural),
        cooling = context.getString(R.string.ui_trend_cooling),
        warming = context.getString(R.string.ui_trend_warming),
        freezingRain = context.getString(R.string.ui_trend_freezing_rain),
        storm = context.getString(R.string.ui_trend_storm),
        rain = context.getString(R.string.ui_trend_rain),
        snow = context.getString(R.string.ui_trend_snow),
        fog = context.getString(R.string.ui_trend_fog),
        wind = context.getString(R.string.ui_trend_wind),
        and = context.getString(R.string.ui_trend_and),
        andAlso = context.getString(R.string.ui_trend_and_also),
        nextHorizon = context.getString(R.string.ui_trend_next_horizon),
    ),
)
