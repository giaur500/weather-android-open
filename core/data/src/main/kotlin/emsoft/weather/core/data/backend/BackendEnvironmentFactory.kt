package emsoft.weather.core.data.backend

import emsoft.weather.core.backend.BackendCacheStore
import emsoft.weather.core.backend.BackendConfigStore
import emsoft.weather.core.backend.BackendEnvironment
import emsoft.weather.core.backend.BackendStateStore
import emsoft.weather.core.backend.ScopedConfigStore
import emsoft.weather.core.data.di.DefaultDispatcher
import emsoft.weather.core.data.di.IoDispatcher
import emsoft.weather.core.domain.model.BackendId
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Fabryka izolowanych środowisk przekazywanych wtyczkom backendu podczas rejestracji w `:app`.
 * Każda wtyczka dostaje własny widok cache, konfiguracji i stanu roboczego ograniczony do jej [BackendId].
 * Gdy edycja konfiguracji wtyczki jest wyłączona (globalnie lub per wtyczka), dostaje [ScopedConfigStore.Empty].
 */
@Singleton
class BackendEnvironmentFactory @Inject constructor(
    private val cache: BackendCacheStore,
    private val config: BackendConfigStore,
    private val state: BackendStateStore,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val policy: BackendConfigPolicy = BackendConfigPolicy(),
) {
    fun create(
        backendId: BackendId,
        allowUserConfigEdit: Boolean = true,
    ): BackendEnvironment = BackendEnvironment(
        backendId = backendId,
        cache = cache.scoped(backendId),
        config = if (policy.allowUserEdit && allowUserConfigEdit) {
            config.scoped(backendId)
        } else {
            ScopedConfigStore.Empty
        },
        state = state.scoped(backendId),
        clock = clock,
        ioDispatcher = ioDispatcher,
        defaultDispatcher = defaultDispatcher,
    )
}
