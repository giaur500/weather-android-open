package emsoft.weather.core.storage.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import emsoft.weather.core.backend.CacheKey
import emsoft.weather.core.backend.CachedEntry
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.testing.MutableClock
import java.time.Duration
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** Cache odpowiedzi w prawdziwej bazie Room (w pamięci, pod Robolectrikiem), partycjonowany per backend. */
@RunWith(AndroidJUnit4::class)
class RoomForecastCacheStoreTest {
    private val start = Instant.parse("2026-09-15T11:40:00Z")
    private val clock = MutableClock(start)
    private lateinit var database: WeatherDatabase
    private lateinit var store: RoomForecastCacheStore

    private val openMeteo = BackendId("openmeteo")
    private val otherBackend = BackendId("custom:demo@1.0.0")
    private val augustow = CacheKey("53.843,22.982", "pl-PL", "m")

    @BeforeTest
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            WeatherDatabase::class.java,
        ).build()
        store = RoomForecastCacheStore(database.endpointCacheDao(), clock)
    }

    @AfterTest
    fun tearDown() {
        database.close()
    }

    private fun entry(id: String, payload: String? = """{"id":"$id"}""", fetchedAt: Instant = clock.instant()) =
        CachedEntry(
            entryId = id,
            payload = payload,
            expiresAt = fetchedAt.plusSeconds(600),
            validTimeUtc = 1789471890L.takeIf { id == "observations" },
            firstValidTimeUtc = 1789473600L.takeIf { id.startsWith("hourly") },
            observationValidTimeUtc = 1789471890L.takeIf { id != "airquality/EPA" },
            fetchedAt = fetchedAt,
        )

    @Test
    fun `entries come back exactly as written`() = runTest {
        val entries = listOf(entry("airquality/EPA"), entry("daily"), entry("hourly/2day"), entry("observations"))

        store.upsert(openMeteo, augustow, entries)

        assertEquals(entries, store.read(openMeteo, augustow))
    }

    @Test
    fun `different backends keep strictly isolated cache partitions for the same location`() = runTest {
        val primaryScoped = store.scoped(openMeteo)
        val otherScoped = store.scoped(otherBackend)

        primaryScoped.upsert(augustow, listOf(entry("daily", payload = "openmeteo-payload")))
        otherScoped.upsert(augustow, listOf(entry("daily", payload = "demo-payload")))

        assertEquals("openmeteo-payload", primaryScoped.read(augustow).single().payload)
        assertEquals("demo-payload", otherScoped.read(augustow).single().payload)
    }

    @Test
    fun `response without content is stored too`() = runTest {
        store.upsert(openMeteo, augustow, listOf(entry("observations", payload = null)))

        assertEquals(null, store.read(openMeteo, augustow).single().payload)
    }

    @Test
    fun `a new response replaces the previous one for the same endpoint`() = runTest {
        store.upsert(openMeteo, augustow, listOf(entry("daily", payload = "{\"v\":1}"), entry("observations")))
        clock.advanceBy(Duration.ofMinutes(11))

        store.upsert(openMeteo, augustow, listOf(entry("daily", payload = "{\"v\":2}")))

        val stored = store.read(openMeteo, augustow).associateBy { it.entryId }
        assertEquals(setOf("daily", "observations"), stored.keys)
        assertEquals("{\"v\":2}", stored.getValue("daily").payload)
        assertEquals(start.plus(Duration.ofMinutes(11)), stored.getValue("daily").fetchedAt)
        assertEquals(start, stored.getValue("observations").fetchedAt)
    }

    @Test
    fun `place language and units keep separate entries`() = runTest {
        val english = augustow.copy(languageTag = "en-US")
        val warsaw = augustow.copy(locationKey = "52.23,21.01")
        val imperial = augustow.copy(units = "e")

        store.upsert(openMeteo, augustow, listOf(entry("daily", payload = "pl")))
        store.upsert(openMeteo, english, listOf(entry("daily", payload = "en")))
        store.upsert(openMeteo, warsaw, listOf(entry("daily", payload = "waw")))

        assertEquals("pl", store.read(openMeteo, augustow).single().payload)
        assertEquals("en", store.read(openMeteo, english).single().payload)
        assertEquals("waw", store.read(openMeteo, warsaw).single().payload)
        assertTrue(store.read(openMeteo, imperial).isEmpty())
    }

    @Test
    fun `observers see every write for their backend and key only`() = runTest {
        store.observe(openMeteo, augustow).test {
            assertEquals(emptyList(), awaitItem())

            store.upsert(otherBackend, augustow, listOf(entry("observations")))
            expectNoEvents()

            store.upsert(openMeteo, augustow, listOf(entry("observations")))
            assertEquals(listOf("observations"), awaitItem().map { it.entryId })

            store.upsert(openMeteo, augustow, listOf(entry("daily"), entry("hourly/2day")))
            assertEquals(listOf("daily", "hourly/2day", "observations"), awaitItem().map { it.entryId })

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `entries nobody refreshed for a month are pruned on the next write`() = runTest {
        val abandoned = augustow.copy(locationKey = "0.0,0.0")
        store.upsert(openMeteo, abandoned, listOf(entry("daily")))
        store.upsert(openMeteo, augustow, listOf(entry("daily")))
        clock.advanceBy(RoomForecastCacheStore.RETENTION.plusDays(1))

        store.upsert(openMeteo, augustow, listOf(entry("observations")))

        assertTrue(store.read(openMeteo, abandoned).isEmpty())
        assertEquals(listOf("observations"), store.read(openMeteo, augustow).map { it.entryId })
    }

    @Test
    fun `fetched_at column has a SQLite index`() {
        val db = database.openHelper.readableDatabase
        val indexedColumns = buildSet {
            db.query("PRAGMA index_list('endpoint_cache')").use { indexes ->
                val nameCol = indexes.getColumnIndexOrThrow("name")
                while (indexes.moveToNext()) {
                    val indexName = indexes.getString(nameCol)
                    db.query("PRAGMA index_info('$indexName')").use { cols ->
                        val colName = cols.getColumnIndexOrThrow("name")
                        while (cols.moveToNext()) add(cols.getString(colName))
                    }
                }
            }
        }
        assertTrue("fetched_at" in indexedColumns, "brak indeksu na fetched_at: $indexedColumns")
    }

    @Test
    fun `scoped observe returns only requested endpoints and ignores unrelated endpoints`() = runTest {
        val summaryIds = listOf("observations", "daily", "alerts")
        store.observe(openMeteo, augustow, summaryIds).test {
            assertEquals(emptyList(), awaitItem())

            store.upsert(openMeteo, augustow, listOf(entry("observations"), entry("hourly/2day")))
            assertEquals(listOf("observations"), awaitItem().map { it.entryId })

            store.upsert(openMeteo, augustow, listOf(entry("airquality/EAQI")))
            assertEquals(listOf("observations"), store.read(openMeteo, augustow, summaryIds).map { it.entryId })
            expectNoEvents()

            store.upsert(openMeteo, augustow, listOf(entry("daily")))
            assertEquals(listOf("daily", "observations"), awaitItem().map { it.entryId })

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `retention pruning is throttled within the prune interval`() = runTest {
        val abandoned = augustow.copy(locationKey = "0.0,0.0")
        store.upsert(openMeteo, augustow, listOf(entry("observations")))
        val stale = entry("daily", fetchedAt = start.minus(RoomForecastCacheStore.RETENTION.plusDays(1)))
        store.upsert(openMeteo, abandoned, listOf(stale))
        assertEquals(1, store.read(openMeteo, abandoned).size)

        clock.advanceBy(RoomForecastCacheStore.PRUNE_INTERVAL)
        store.upsert(openMeteo, augustow, listOf(entry("daily")))
        assertTrue(store.read(openMeteo, abandoned).isEmpty())
    }

    @Test
    fun `clear removes entries only for the requested backend`() = runTest {
        store.upsert(openMeteo, augustow, listOf(entry("daily"), entry("observations")))
        store.upsert(otherBackend, augustow, listOf(entry("bundle")))

        store.clear(otherBackend)

        assertTrue(store.read(otherBackend, augustow).isEmpty())
        assertEquals(2, store.read(openMeteo, augustow).size)
    }
}
