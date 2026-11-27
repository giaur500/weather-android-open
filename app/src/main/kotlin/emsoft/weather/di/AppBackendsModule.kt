package emsoft.weather.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import emsoft.weather.RegisteredBackends
import emsoft.weather.core.backend.CustomBackendLoader
import emsoft.weather.core.backend.WeatherBackendPlugin
import emsoft.weather.core.data.backend.BackendConfigPolicy
import emsoft.weather.core.data.backend.BackendEnvironmentFactory
import emsoft.weather.core.data.di.DefaultDispatcher
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Rejestracja wtyczek backendu, polityki edycji i silnika niestandardowych wtyczek wygenerowanych
 * przez Gradle dla bieżącego wariantu APK. Publiczny moduł, żeby testy dymne mogły go podmienić.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppBackendsModule {
    @Provides
    @Singleton
    fun backendConfigPolicy(): BackendConfigPolicy =
        BackendConfigPolicy(allowUserEdit = RegisteredBackends.ALLOW_USER_CONFIG_EDIT)

    @Provides
    @Singleton
    fun weatherBackends(factory: BackendEnvironmentFactory): List<WeatherBackendPlugin> =
        RegisteredBackends.createAll(factory)

    @Provides
    @Singleton
    fun customBackendLoader(
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
    ): CustomBackendLoader = RegisteredBackends.createCustomBackendLoader(defaultDispatcher)
}
