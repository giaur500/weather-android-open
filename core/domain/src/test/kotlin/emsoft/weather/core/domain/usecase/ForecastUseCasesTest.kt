package emsoft.weather.core.domain.usecase

import app.cash.turbine.test
import emsoft.weather.core.data.fake.FakeCurrentLocationRepository
import emsoft.weather.core.data.fake.FakeForecastRepository
import emsoft.weather.core.data.fake.FakeLanguageProvider
import emsoft.weather.core.data.fake.FakeLocationRepository
import emsoft.weather.core.data.fake.FakeSettingsRepository
import emsoft.weather.core.data.fake.SampleForecasts
import emsoft.weather.core.data.fake.SampleLocations
import emsoft.weather.core.domain.model.CurrentLocationOutcome
import emsoft.weather.core.domain.model.Granularity
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LocationId
import emsoft.weather.core.domain.model.RefreshMode
import emsoft.weather.core.domain.model.RefreshOutcome
import emsoft.weather.core.domain.model.SearchOutcome
import emsoft.weather.core.domain.model.ThemeMode
import emsoft.weather.core.domain.model.UnitSystem
import emsoft.weather.core.domain.model.UserSettings
import emsoft.weather.core.domain.model.WeatherError
import emsoft.weather.core.domain.repository.ForecastScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ForecastUseCasesTest {
    private val forecasts = FakeForecastRepository()
    private val settings = FakeSettingsRepository()
    private val currentLocation = FakeCurrentLocationRepository()
    private val queryFactory = ForecastQueryFactory(FakeLanguageProvider("pl-PL"))
    private val augustow = SampleLocations.augustow
    private val warszawa = SampleLocations.warszawa

    private val backends = emsoft.weather.core.data.fake.FakeBackendRepository()

    private fun observeLocation(locations: FakeLocationRepository) = ObserveLocationUseCase(locations, currentLocation)

    private fun observe(locations: FakeLocationRepository) = ObserveForecastUseCase(
        observeLocation(locations), settings, forecasts, queryFactory, BuildHourlyTimelineUseCase(),
    )

    private fun refresh(locations: FakeLocationRepository) =
        RefreshForecastUseCase(observeLocation(locations), settings, forecasts, queryFactory)

    private fun observeOverviews(locations: FakeLocationRepository) =
        ObserveLocationOverviewsUseCase(locations, currentLocation, settings, forecasts, queryFactory)

    private fun refreshOverviews(locations: FakeLocationRepository) =
        RefreshOverviewsUseCase(locations, currentLocation, settings, forecasts, backends, queryFactory)

    @Test
    fun `unknown location yields NoLocation`() = runTest {
        observe(FakeLocationRepository()).invoke(augustow.id).test {
            assertEquals(ForecastState.NoLocation, awaitItem())
        }
    }

    @Test
    fun `forecast appears after refresh`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))

        observe(locations).invoke(augustow.id).test {
            val empty = assertIs<ForecastState.Available>(awaitItem())
            assertEquals(augustow, empty.location)
            assertNull(empty.forecast)
            assertTrue(empty.timeline.isEmpty())

            assertIs<RefreshOutcome.Success>(refresh(locations).invoke(augustow.id, RefreshMode.AUTO))

            val loaded = assertIs<ForecastState.Available>(awaitItem())
            assertEquals(15, loaded.forecast?.days?.size)
            // Oś zaczyna się kwadransami, a po nich idą pełne godziny.
            assertEquals(Granularity.QUARTER, loaded.timeline.first().granularity)
        }
    }

    @Test
    fun `timeline takes all quarters and then hours after the last of them`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        refresh(locations).invoke(augustow.id, RefreshMode.AUTO)

        observe(locations).invoke(augustow.id).test {
            val state = assertIs<ForecastState.Available>(awaitItem())
            val quarters = state.timeline.takeWhile { it.granularity == Granularity.QUARTER }
            assertEquals(state.forecast?.quarters, quarters)
            val hours = state.timeline.drop(quarters.size)
            assertTrue(hours.isNotEmpty() && hours.all { it.granularity == Granularity.HOUR })
            assertTrue(hours.first().time.isAfter(quarters.last().time))
        }
    }

    @Test
    fun `location viewed without saving has its forecast until another one is viewed`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))

        observe(locations).invoke(warszawa.id).test {
            assertEquals(ForecastState.NoLocation, awaitItem())

            locations.view(warszawa)
            assertEquals(warszawa, assertIs<ForecastState.Available>(awaitItem()).location)

            // oglądana jest już inna — poprzednia przestaje być dostępna
            locations.view(augustow)
            assertEquals(ForecastState.NoLocation, awaitItem())
        }
        // zapisana lokalizacja ma pierwszeństwo przed oglądaną o tym samym identyfikatorze
        locations.view(augustow.copy(name = "Augustów (podgląd)"))
        assertEquals(
            "Augustów",
            assertIs<ForecastState.Available>(observe(locations).invoke(augustow.id).first()).location.name,
        )
    }

    @Test
    fun `removing the location ends with NoLocation`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))

        observe(locations).invoke(warszawa.id).test {
            assertEquals(warszawa, assertIs<ForecastState.Available>(awaitItem()).location)

            locations.remove(warszawa.id)

            assertEquals(ForecastState.NoLocation, awaitItem())
        }
    }

    @Test
    fun `current location is addressed by its own id`() = runTest {
        val locations = FakeLocationRepository()

        observe(locations).invoke(LocationId.CURRENT).test {
            assertEquals(ForecastState.NoLocation, awaitItem())

            currentLocation.refresh("pl-PL")

            assertEquals(SampleLocations.current, assertIs<ForecastState.Available>(awaitItem()).location)
        }
    }

    @Test
    fun `refresh of unknown location does not touch the repository`() = runTest {
        val outcome = refresh(FakeLocationRepository()).invoke(augustow.id, RefreshMode.FORCE)

        assertEquals(RefreshOutcome.NoLocation, outcome)
        assertTrue(forecasts.refreshRequests.isEmpty())
    }

    @Test
    fun `refresh builds a full query from settings and language`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        settings.update { UserSettings(hourlyRange = HourlyRange.DAYS_3) }

        refresh(locations).invoke(augustow.id, RefreshMode.FORCE)

        val (query, mode) = forecasts.refreshRequests.single()
        assertEquals(RefreshMode.FORCE, mode)
        assertEquals(augustow, query.location)
        assertEquals("pl-PL", query.languageTag)
        assertEquals(HourlyRange.DAYS_3, query.hourlyRange)
        assertEquals(true, query.includeQuarters)
        assertEquals(ForecastScope.FULL, query.scope)
    }

    @Test
    fun `details ask for fifteen days of hours and the quarters`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))

        refresh(locations).invoke(augustow.id, RefreshMode.AUTO)

        val query = forecasts.refreshRequests.single().first
        assertEquals(HourlyRange.DAYS_15, query.hourlyRange)
        assertEquals(true, query.includeQuarters)
    }

    @Test
    fun `data language is always the language of the system`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        val german = ForecastQueryFactory(FakeLanguageProvider("de-DE"))

        RefreshForecastUseCase(observeLocation(locations), settings, forecasts, german).invoke(augustow.id, RefreshMode.AUTO)

        assertEquals("de-DE", forecasts.refreshRequests.single().first.languageTag)
    }

    @Test
    fun `refresh failure is passed through`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        forecasts.refreshError = WeatherError.NoConnection

        val outcome = refresh(locations).invoke(augustow.id, RefreshMode.AUTO)

        assertEquals(RefreshOutcome.Failed(WeatherError.NoConnection, hasCachedData = false), outcome)
    }

    @Test
    fun `overviews list the current location first and then the saved ones`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))

        observeOverviews(locations).invoke().test {
            val initial = awaitItem()
            assertNull(initial.current)
            assertEquals(listOf(augustow, warszawa), initial.saved.map { it.location })
            assertTrue(initial.saved.all { it.forecast == null })

            currentLocation.refresh("pl-PL")

            val withCurrent = awaitItem()
            assertEquals(SampleLocations.current, withCurrent.current?.location)
            assertEquals(listOf(augustow, warszawa), withCurrent.saved.map { it.location })
        }
    }

    @Test
    fun `overviews without any location are empty`() = runTest {
        observeOverviews(FakeLocationRepository()).invoke().test {
            assertEquals(LocationOverviews(), awaitItem())
        }
    }

    @Test
    fun `refreshing overviews asks for summaries of every location`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        currentLocation.refresh("pl-PL")

        val outcome = refreshOverviews(locations).invoke(RefreshMode.AUTO)

        assertEquals(OverviewsRefreshOutcome(locations = 3, errors = emptyList()), outcome)
        assertEquals(
            setOf(SampleLocations.current, augustow, warszawa),
            forecasts.refreshRequests.map { it.first.location }.toSet(),
        )
        assertTrue(forecasts.refreshRequests.all { it.first.scope == ForecastScope.SUMMARY })
        // Lista potrzebuje tylko skrótu — bez kwadransów.
        assertTrue(forecasts.refreshRequests.none { it.first.includeQuarters })
        // Skróty trafiły do cache, więc lista ma co pokazać.
        observeOverviews(locations).invoke().test {
            val overviews = awaitItem()
            assertTrue(overviews.saved.all { it.forecast != null })
            assertTrue(overviews.current?.forecast != null)
        }
    }

    @Test
    fun `overview refresh reports errors without failing`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        forecasts.refreshError = WeatherError.Http(503)

        val outcome = refreshOverviews(locations).invoke(RefreshMode.FORCE)

        assertEquals(2, outcome.locations)
        assertEquals(listOf<WeatherError>(WeatherError.Http(503), WeatherError.Http(503)), outcome.errors)
        assertEquals(WeatherError.Http(503), outcome.firstError)
    }

    @Test
    fun `current location is resolved in the language of the system`() = runTest {
        val refreshCurrent = RefreshCurrentLocationUseCase(currentLocation, ForecastQueryFactory(FakeLanguageProvider("en-GB")))

        val outcome = refreshCurrent()

        assertEquals(CurrentLocationOutcome.Located(SampleLocations.current), outcome)
        assertEquals(listOf("en-GB"), currentLocation.refreshRequests)
    }

    @Test
    fun `missing location permission is passed through`() = runTest {
        currentLocation.nextOutcome = CurrentLocationOutcome.PermissionMissing
        val refreshCurrent = RefreshCurrentLocationUseCase(currentLocation, queryFactory)

        assertEquals(CurrentLocationOutcome.PermissionMissing, refreshCurrent())
    }

    private val getStartLocation = GetStartLocationUseCase(currentLocation, settings, forecasts, backends, queryFactory)

    @Test
    fun `app starts on the remembered current location with its cached summary`() = runTest {
        currentLocation.remembered = SampleLocations.current
        refreshOverviews(FakeLocationRepository()).invoke(RefreshMode.AUTO)
        val positionReads = currentLocation.refreshRequests.size
        val fetches = forecasts.refreshRequests.size

        val start = getStartLocation()

        assertEquals(SampleLocations.current, start?.location)
        assertTrue(start?.forecast != null)
        // Tylko to, co zapamiętane: bez ustalania pozycji i bez sieci.
        assertEquals(positionReads, currentLocation.refreshRequests.size)
        assertEquals(fetches, forecasts.refreshRequests.size)
    }

    @Test
    fun `current location without any forecast yet is still a start`() = runTest {
        currentLocation.remembered = SampleLocations.current

        val start = getStartLocation()

        assertEquals(SampleLocations.current, start?.location)
        assertNull(start?.forecast)
    }

    @Test
    fun `without a remembered current location the app starts on the list`() = runTest {
        assertNull(getStartLocation())
    }

    @Test
    fun `a shortcut opens the saved location with its cached summary`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        refreshOverviews(locations).invoke(RefreshMode.AUTO)
        val fetches = forecasts.refreshRequests.size

        val saved = GetSavedLocationUseCase(locations, settings, forecasts, queryFactory)(warszawa.id)

        assertEquals(warszawa, saved?.location)
        assertTrue(saved?.forecast != null)
        // Tylko to, co zapamiętane — bez sieci.
        assertEquals(fetches, forecasts.refreshRequests.size)
    }

    @Test
    fun `a shortcut to a location no longer on the list finds nothing`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))

        assertNull(GetSavedLocationUseCase(locations, settings, forecasts, queryFactory)(warszawa.id))
    }

    @Test
    fun `without the location permission the remembered place is not a start`() = runTest {
        currentLocation.remembered = SampleLocations.current
        currentLocation.nextOutcome = CurrentLocationOutcome.PermissionMissing

        assertNull(getStartLocation())
    }

    @Test
    fun `blank search query returns nothing without calling the repository`() = runTest {
        val locations = FakeLocationRepository()
        val search = SearchLocationsUseCase(locations, queryFactory)

        assertEquals(SearchOutcome.Found(emptyList()), search("   "))
        assertTrue(locations.searchRequests.isEmpty())
    }

    @Test
    fun `search trims the query and uses the language of the system`() = runTest {
        val locations = FakeLocationRepository()
        val search = SearchLocationsUseCase(locations, queryFactory)

        val outcome = assertIs<SearchOutcome.Found>(search("  augustow "))

        assertEquals(listOf("augustow" to "pl-PL"), locations.searchRequests)
        assertEquals(2, outcome.locations.size)
    }

    @Test
    fun `reordering saved locations preserves cached forecasts in the new order`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        refreshOverviews(locations).invoke(RefreshMode.AUTO)

        observeOverviews(locations).invoke().test {
            val initial = awaitItem()
            assertEquals(listOf(augustow, warszawa), initial.saved.map { it.location })
            assertTrue(initial.saved.all { it.forecast != null })

            locations.reorder(listOf(warszawa.id, augustow.id))

            val reordered = awaitItem()
            assertEquals(listOf(warszawa, augustow), reordered.saved.map { it.location })
            assertTrue(reordered.saved.all { it.forecast != null })
            expectNoEvents()
        }
    }

    @Test
    fun `adding and removing saved locations emits clean overviews without transient empty forecasts`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        val zakopane = SampleLocations.zakopane
        forecasts.setForecast(augustow.id, SampleForecasts.forecast())
        forecasts.setForecast(zakopane.id, SampleForecasts.forecast())

        observeOverviews(locations).invoke().test {
            assertEquals(listOf(augustow), awaitItem().saved.map { it.location })

            locations.save(zakopane)
            val added = awaitItem()
            assertEquals(listOf(augustow, zakopane), added.saved.map { it.location })
            assertTrue(added.saved.all { it.forecast != null }, "nowa lokalizacja od razu z prognozą z cache")

            locations.remove(augustow.id)
            val removed = awaitItem()
            assertEquals(listOf(zakopane), removed.saved.map { it.location })
            assertTrue(removed.saved.all { it.forecast != null })
            expectNoEvents()
        }
    }

    @Test
    fun `changing hourly range updates observed forecast`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow))
        forecasts.setForecast(augustow.id, SampleForecasts.forecast())

        observe(locations).invoke(augustow.id).test {
            val first = assertIs<ForecastState.Available>(awaitItem())
            assertEquals(augustow, first.location)

            settings.update { it.copy(hourlyRange = HourlyRange.DAYS_3) }
            val updated = assertIs<ForecastState.Available>(awaitItem())
            assertEquals(augustow, updated.location)
        }
    }

    @Test
    fun `changing theme, scale or units does not re-subscribe forecast or overviews`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        forecasts.setForecast(augustow.id, SampleForecasts.forecast())
        forecasts.setForecast(warszawa.id, SampleForecasts.forecast())

        observe(locations).invoke(augustow.id).test {
            awaitItem()
            val before = forecasts.observeRequests.size

            settings.update { it.copy(themeMode = ThemeMode.DARK, uiScale = 1.2f, unitSystem = UnitSystem.IMPERIAL) }

            expectNoEvents()
            assertEquals(before, forecasts.observeRequests.size)
        }

        observeOverviews(locations).invoke().test {
            awaitItem()
            val before = forecasts.observeRequests.size

            settings.update { it.copy(themeMode = ThemeMode.LIGHT, uiScale = 1.0f, unitSystem = UnitSystem.METRIC) }

            expectNoEvents()
            assertEquals(before, forecasts.observeRequests.size)
        }
    }

    @Test
    fun `reordering saved locations does not re-subscribe forecast observations`() = runTest {
        val locations = FakeLocationRepository(saved = listOf(augustow, warszawa))
        forecasts.setForecast(augustow.id, SampleForecasts.forecast())
        forecasts.setForecast(warszawa.id, SampleForecasts.forecast())

        observeOverviews(locations).invoke().test {
            awaitItem()
            val before = forecasts.observeRequests.size

            locations.reorder(listOf(warszawa.id, augustow.id))

            val reordered = awaitItem()
            assertEquals(listOf(warszawa, augustow), reordered.saved.map { it.location })
            assertEquals(before, forecasts.observeRequests.size)
        }
    }
}
