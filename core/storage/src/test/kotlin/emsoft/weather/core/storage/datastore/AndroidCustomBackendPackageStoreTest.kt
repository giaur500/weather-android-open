package emsoft.weather.core.storage.datastore

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import emsoft.weather.core.backend.CustomBackendRecord
import emsoft.weather.core.domain.model.CustomBackendIds
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** Testy trwałego magazynu paczek `.wplug` w `noBackupFilesDir` + metadanych DataStore. */
@RunWith(AndroidJUnit4::class)
class AndroidCustomBackendPackageStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `saves overwrites and deletes custom backend packages independently of external file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val stateFile = File(tempFolder.root, "state.json")
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job())
        try {
            val dataStore = DataStoreFactory.create(
                serializer = StoredStateSerializer,
                corruptionHandler = ReplaceFileCorruptionHandler { StoredState() },
                scope = scope,
                produceFile = { stateFile },
            )
            val pkgStore = AndroidCustomBackendPackageStore(context, dataStore, dispatcher)

            val id = CustomBackendIds.create("openmeteo", "1.0.0")
            val rev1 = CustomBackendRecord(
                backendId = id,
                manifestId = "openmeteo",
                version = "1.0.0",
                displayName = "Open-Meteo",
                sha256 = "aaa111",
                storageKey = "openmeteo_1.0.0_rev1",
                importedAt = Instant.parse("2026-11-26T10:00:00Z"),
            )
            val bytes1 = "zip-v1-bytes".encodeToByteArray()

            pkgStore.savePackage(rev1, bytes1)
            assertEquals(listOf(rev1), pkgStore.list())
            assertContentEquals(bytes1, pkgStore.readPackageBytes(rev1))

            val rev1Dir = File(File(context.noBackupFilesDir, AndroidCustomBackendPackageStore.ROOT_DIR_NAME), rev1.storageKey)
            assertTrue(rev1Dir.exists())

            // Nadpisanie nową rewizją usuwa stary katalog i podmienia bajty.
            val rev2 = rev1.copy(sha256 = "bbb222", storageKey = "openmeteo_1.0.0_rev2")
            val bytes2 = "zip-v2-bytes".encodeToByteArray()
            pkgStore.savePackage(rev2, bytes2)

            assertEquals(listOf(rev2), pkgStore.list())
            assertContentEquals(bytes2, pkgStore.readPackageBytes(rev2))
            assertFalse(rev1Dir.exists(), "stary katalog rewizji powinien zostać usunięty po nadpisaniu")

            // Usunięcie kasuje plik z noBackupFilesDir i wpis w DataStore.
            pkgStore.deletePackage(id)
            assertTrue(pkgStore.list().isEmpty())
            assertNull(pkgStore.readPackageBytes(rev2))
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }
}
