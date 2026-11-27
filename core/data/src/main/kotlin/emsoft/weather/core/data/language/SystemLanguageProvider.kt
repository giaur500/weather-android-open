package emsoft.weather.core.data.language

import emsoft.weather.core.domain.language.LanguageTagResolver
import emsoft.weather.core.domain.repository.LanguageProvider
import java.util.Locale
import javax.inject.Inject

/** Język danych z bieżących ustawień regionalnych systemu. */
internal class SystemLanguageProvider @Inject constructor() : LanguageProvider {
    override fun systemLanguageTag(): String {
        val locale = Locale.getDefault()
        return LanguageTagResolver.resolve(locale.language, locale.country)
    }
}
