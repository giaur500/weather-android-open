package emsoft.weather.core.domain.repository

/** Język systemu jako znacznik rozumiany przez API (np. `pl-PL`), gdy użytkownik nie wybrał własnego. */
interface LanguageProvider {
    fun systemLanguageTag(): String
}
