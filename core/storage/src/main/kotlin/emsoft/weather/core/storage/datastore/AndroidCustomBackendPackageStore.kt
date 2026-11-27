package emsoft.weather.core.storage.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import emsoft.weather.core.backend.CustomBackendPackageStore
import emsoft.weather.core.backend.CustomBackendRecord
import emsoft.weather.core.data.di.IoDispatcher
import emsoft.weather.core.domain.model.BackendId
import java.io.File
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Trwały magazyn zaimportowanych paczek niestandardowych dostawców (`.wplug`).
 *
 * Bajty paczek są kopiowane atomowo do prywatnego katalogu `noBackupFilesDir/custom_backends/`
 * (poza Auto Backup), a metadane trafiają do DataStore — po imporcie plik źródłowy na dysku
 * użytkownika nie jest już wymagany.
 */
@Singleton
internal class AndroidCustomBackendPackageStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DataStore<StoredState>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CustomBackendPackageStore {

    private val rootDir: File
        get() = File(context.noBackupFilesDir, ROOT_DIR_NAME)

    override val records: Flow<List<CustomBackendRecord>> =
        store.data.map { state -> state.customBackends.map { it.toDomain() } }.distinctUntilChanged()

    override suspend fun list(): List<CustomBackendRecord> =
        store.data.first().customBackends.map { it.toDomain() }

    override suspend fun readPackageBytes(record: CustomBackendRecord): ByteArray? = withContext(ioDispatcher) {
        val file = packageFile(record.storageKey)
        if (!file.isFile) null else runCatching { file.readBytes() }.getOrNull()
    }

    override suspend fun savePackage(record: CustomBackendRecord, bytes: ByteArray) {
        val previousStorageKey = withContext(ioDispatcher) {
            val targetDir = pluginDir(record.storageKey)
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                throw IOException("Nie można utworzyć katalogu wtyczki: ${targetDir.name}")
            }
            val tmpFile = File(targetDir, "$PACKAGE_FILE_NAME.tmp")
            val finalFile = File(targetDir, PACKAGE_FILE_NAME)
            tmpFile.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            var oldKey: String? = null
            store.updateData { state ->
                val existing = state.customBackends.firstOrNull { it.backendId == record.backendId.value }
                if (existing != null && existing.storageKey != record.storageKey) {
                    oldKey = existing.storageKey
                }
                val updated = state.customBackends.filterNot { it.backendId == record.backendId.value } + record.toStored()
                state.copy(customBackends = updated)
            }
            oldKey
        }
        // Sprzątamy starą rewizję pliku dopiero po atomowym zapisie nowych metadanych.
        if (previousStorageKey != null) {
            withContext(ioDispatcher) {
                runCatching { pluginDir(previousStorageKey).deleteRecursively() }
            }
        }
    }

    override suspend fun deletePackage(backendId: BackendId) {
        var removedKey: String? = null
        store.updateData { state ->
            val existing = state.customBackends.firstOrNull { it.backendId == backendId.value }
                ?: return@updateData state
            removedKey = existing.storageKey
            state.copy(customBackends = state.customBackends.filterNot { it.backendId == backendId.value })
        }
        val key = removedKey ?: return
        withContext(ioDispatcher) {
            runCatching { pluginDir(key).deleteRecursively() }
        }
    }

    private fun pluginDir(storageKey: String): File {
        require(storageKey.matches(SAFE_KEY_PATTERN)) { "Nieprawidłowy klucz magazynu wtyczki: $storageKey" }
        return File(rootDir, storageKey)
    }

    private fun packageFile(storageKey: String): File = File(pluginDir(storageKey), PACKAGE_FILE_NAME)

    private fun StoredCustomBackend.toDomain() = CustomBackendRecord(
        backendId = BackendId(backendId),
        manifestId = manifestId,
        version = version,
        displayName = displayName,
        sha256 = sha256,
        storageKey = storageKey,
        importedAt = Instant.ofEpochMilli(importedAtEpochMilli),
    )

    private fun CustomBackendRecord.toStored() = StoredCustomBackend(
        backendId = backendId.value,
        manifestId = manifestId,
        version = version,
        displayName = displayName,
        sha256 = sha256,
        storageKey = storageKey,
        importedAtEpochMilli = importedAt.toEpochMilli(),
    )

    internal companion object {
        const val ROOT_DIR_NAME = "custom_backends"
        const val PACKAGE_FILE_NAME = "plugin.wplug"
        private val SAFE_KEY_PATTERN = Regex("^[a-zA-Z0-9._-]{1,96}$")
    }
}
