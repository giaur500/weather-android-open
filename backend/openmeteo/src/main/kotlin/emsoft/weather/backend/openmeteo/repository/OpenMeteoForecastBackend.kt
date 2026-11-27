package emsoft.weather.backend.openmeteo.repository

import emsoft.weather.backend.openmeteo.OpenMeteoConfig
import emsoft.weather.backend.openmeteo.OpenMeteoDefaults
import emsoft.weather.backend.openmeteo.mapper.OpenMeteoForecastMapper
import emsoft.weather.backend.openmeteo.remote.OpenMeteoFetchResult
import emsoft.weather.backend.openmeteo.remote.OpenMeteoHttpClient
import emsoft.weather.backend.openmeteo.remote.dto.AirQualityResponseDto
import emsoft.weather.backend.openmeteo.remote.dto.CachedOpenMeteoBundleDto
import emsoft.weather.backend.openmeteo.remote.dto.ForecastResponseDto
import emsoft.weather.backend.openmeteo.remote.dto.OpenMeteoJson
import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.backend.ForecastBackend
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.Forecast
import emsoft.weather.core.domain.model.ForecastPart
import emsoft.weather.core.domain.model.Freshness
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastQuery
import emsoft.weather.core.domain.repository.ForecastScope
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Implementacja offline-first [ForecastBackend] dla wbudowanej wtyczki Open-Meteo:
 * - [observeForecast] czyta wyłącznie [BackendEnvironment.cache] bez wyjścia w sieć;
 * - [refresh] serializuje równoległe żądania dla tej samej lokalizacji, respektuje TTL i
 *   automatycznie rozszerza wpis `SUMMARY` do `FULL` (godziny + 15-min + EAQI) po wejściu w szczegóły.
 */
internal class OpenMeteoForecastBackend(
    private val env: BackendEnvironment,
    private val http: OpenMeteoHttpClient,
    private val configSchema: BackendConfigSchema,
    private val mapper: OpenMeteoForecastMapper = OpenMeteoForecastMapper(),
    private val ttl: Duration = OpenMeteoDefaults.FORECAST_TTL,
) : ForecastBackend {

    private val mutexGuard = Mutex()
    private val locks = mutableMapOf<CacheKey, Mutex>()

    override fun observeForecast(query: ForecastQuery): Flow<Forecast?> =
        env.cache.observe(cacheKey(query), listOf(ENTRY_ID))
            .distinctUntilChanged()
            .map { entries ->
                val entry = entries.firstOrNull { it.entryId == ENTRY_ID } ?: return@map null
                val payload = entry.payload ?: return@map null
                parseBundle(payload, query.languageTag, entry.fetchedAt, entry.expiresAt)
            }
            .distinctUntilChanged()
            .flowOn(env.defaultDispatcher)

    override suspend fun refresh(query: ForecastQuery, mode: RefreshMode): RefreshOutcome =
        withContext(env.defaultDispatcher) {
            val key = cacheKey(query)
            val lock = mutexGuard.withLock { locks.getOrPut(key) { Mutex() } }
            lock.withLock {
                val existingEntry = env.cache.read(key, listOf(ENTRY_ID)).firstOrNull { it.entryId == ENTRY_ID }
                val existingBundle = existingEntry?.payload?.let(::decodeBundleOrNull)
                val hasCached = existingBundle != null
                val needsFull = query.scope == ForecastScope.FULL
                val now = env.clock.instant()

                val effectiveConfig = configSchema.resolveValues(env.config.read())
                val model = effectiveConfig[OpenMeteoConfig.KEY_MODEL]
                val forecastDays = effectiveConfig[OpenMeteoConfig.KEY_FORECAST_DAYS]?.toIntOrNull()
                    ?: OpenMeteoDefaults.DEFAULT_FORECAST_DAYS.toInt()
                val includeAirQuality = effectiveConfig[OpenMeteoConfig.KEY_INCLUDE_AIR_QUALITY]
                    ?.toBooleanStrictOrNull()
                    ?: OpenMeteoDefaults.INCLUDE_AIR_QUALITY
                val configFingerprint = "$model|$forecastDays|$includeAirQuality"

                if (mode == RefreshMode.AUTO &&
                    existingEntry != null &&
                    existingBundle != null &&
                    now.isBefore(existingEntry.expiresAt) &&
                    existingBundle.configFingerprint == configFingerprint &&
                    (!needsFull || existingBundle.fullScope)
                ) {
                    return@withLock RefreshOutcome.Success(fromNetwork = false)
                }

                val lat = query.location.geocode.latitude
                val lon = query.location.geocode.longitude

                val (forecastResult, airQualityJson) = coroutineScope {
                    val forecastDeferred = async {
                        http.fetchForecast(
                            latitude = lat,
                            longitude = lon,
                            forecastDays = forecastDays,
                            model = model,
                            includeHourly = needsFull,
                            includeQuarters = needsFull && query.includeQuarters,
                        )
                    }
                    val airQualityDeferred = if (needsFull && includeAirQuality) {
                        async {
                            when (val aq = http.fetchAirQuality(lat, lon)) {
                                is OpenMeteoFetchResult.Success -> aq.body
                                is OpenMeteoFetchResult.Failed -> null
                            }
                        }
                    } else {
                        null
                    }
                    forecastDeferred.await() to airQualityDeferred?.await()
                }

                when (forecastResult) {
                    is OpenMeteoFetchResult.Failed -> RefreshOutcome.Failed(
                        error = forecastResult.error,
                        hasCachedData = hasCached,
                    )
                    is OpenMeteoFetchResult.Success -> {
                        val forecastDto = runCatching {
                            OpenMeteoJson.decodeFromString<ForecastResponseDto>(forecastResult.body)
                        }.getOrNull() ?: return@withLock RefreshOutcome.Failed(
                            error = WeatherError.Malformed("Nieprawidłowy JSON prognozy Open-Meteo"),
                            hasCachedData = hasCached,
                        )

                        val validAirQualityJson = airQualityJson?.takeIf { raw ->
                            runCatching {
                                OpenMeteoJson.decodeFromString<AirQualityResponseDto>(raw)
                            }.isSuccess
                        }

                        val fetchedAt = env.clock.instant()
                        val expiresAt = fetchedAt.plus(ttl)
                        val bundle = CachedOpenMeteoBundleDto(
                            forecastJson = forecastResult.body,
                            airQualityJson = validAirQualityJson,
                            fullScope = needsFull,
                            latitude = lat,
                            longitude = lon,
                            languageTag = query.languageTag,
                            configFingerprint = configFingerprint,
                        )
                        val serialized = OpenMeteoJson.encodeToString(CachedOpenMeteoBundleDto.serializer(), bundle)

                        env.cache.upsert(
                            key,
                            listOf(
                                CachedEntry(
                                    entryId = ENTRY_ID,
                                    payload = serialized,
                                    expiresAt = expiresAt,
                                    fetchedAt = fetchedAt,
                                ),
                            ),
                        )

                        val parts = buildSet {
                            if (forecastDto.current != null) add(ForecastPart.OBSERVATIONS)
                            if (forecastDto.daily != null && forecastDto.daily.time.isNotEmpty()) {
                                add(ForecastPart.DAILY)
                                add(ForecastPart.ASTRONOMY)
                            }
                            if (needsFull && forecastDto.hourly != null && forecastDto.hourly.time.isNotEmpty()) {
                                add(ForecastPart.HOURLY)
                            }
                            if (needsFull && forecastDto.minutely15 != null && forecastDto.minutely15.time.isNotEmpty()) {
                                add(ForecastPart.QUARTER_HOURLY)
                            }
                            if (needsFull && validAirQualityJson != null) {
                                add(ForecastPart.AIR_QUALITY)
                            }
                        }

                        RefreshOutcome.Success(fetched = parts, fromNetwork = true)
                    }
                }
            }
        }

    private fun decodeBundleOrNull(raw: String): CachedOpenMeteoBundleDto? =
        runCatching { OpenMeteoJson.decodeFromString<CachedOpenMeteoBundleDto>(raw) }.getOrNull()

    private fun parseBundle(
        raw: String,
        languageTag: String,
        fetchedAt: Instant,
        expiresAt: Instant,
    ): Forecast? {
        val bundle = decodeBundleOrNull(raw) ?: return null
        val forecastDto = runCatching {
            OpenMeteoJson.decodeFromString<ForecastResponseDto>(bundle.forecastJson)
        }.getOrNull() ?: return null
        val airQualityDto = bundle.airQualityJson?.let { aqRaw ->
            runCatching { OpenMeteoJson.decodeFromString<AirQualityResponseDto>(aqRaw) }.getOrNull()
        }
        return mapper.map(
            forecastDto = forecastDto,
            airQualityDto = airQualityDto,
            latitude = bundle.latitude,
            longitude = bundle.longitude,
            languageTag = languageTag.ifBlank { bundle.languageTag },
            freshness = Freshness(fetchedAt = fetchedAt, expiresAt = expiresAt),
        )
    }

    private fun cacheKey(query: ForecastQuery): CacheKey = CacheKey(
        locationKey = query.location.geocode.asQuery(),
        languageTag = query.languageTag,
        units = UNITS_METRIC,
    )

    private companion object {
        const val ENTRY_ID = "openmeteo_bundle"
        const val UNITS_METRIC = "m"
    }
}
