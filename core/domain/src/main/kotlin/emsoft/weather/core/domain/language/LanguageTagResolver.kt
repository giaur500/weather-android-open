package emsoft.weather.core.domain.language

/** Zamienia język i region urządzenia na znacznik języka danych API (`pl-PL`, `en-GB`, …). */
object LanguageTagResolver {
    const val FALLBACK = "en-US"

    /** Region domyślny dla języków podanych bez regionu. */
    private val defaultTags = mapOf(
        "en" to "en-US", "pl" to "pl-PL", "de" to "de-DE", "fr" to "fr-FR", "es" to "es-ES",
        "it" to "it-IT", "pt" to "pt-PT", "nl" to "nl-NL", "cs" to "cs-CZ", "sk" to "sk-SK",
        "uk" to "uk-UA", "ru" to "ru-RU", "sv" to "sv-SE", "da" to "da-DK", "nb" to "nb-NO",
        "fi" to "fi-FI", "hu" to "hu-HU", "ro" to "ro-RO", "tr" to "tr-TR", "el" to "el-GR",
    )

    /** Języki danych do wyboru w ustawieniach — po jednym znaczniku na język. */
    val supportedTags: List<String> get() = defaultTags.values.toList()

    /**
     * @param language kod ISO 639-1 (np. `pl`)
     * @param region kod regionu ISO 3166 (np. `PL`) albo pusty
     */
    fun resolve(language: String?, region: String?): String {
        val lang = language?.trim()?.lowercase().orEmpty()
        if (lang.isEmpty()) return FALLBACK
        val reg = region?.trim()?.uppercase().orEmpty()
        if (reg.isNotEmpty()) return "$lang-$reg"
        return defaultTags[lang] ?: "$lang-${lang.uppercase()}"
    }
}
