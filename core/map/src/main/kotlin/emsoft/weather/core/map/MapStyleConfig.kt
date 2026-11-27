package emsoft.weather.core.map

/**
 * Konfiguracja podkładu wektorowego (adresy stylów MapLibre GL JSON oraz tekst atrybucji).
 * Domyślnie wskazuje na OpenFreeMap (`positron` / `dark`), z możliwością nadpisania w `local.properties`.
 */
data class MapStyleConfig(
    val lightStyleUrl: String = MapBuildConfig.LIGHT_STYLE_URL,
    val darkStyleUrl: String = MapBuildConfig.DARK_STYLE_URL,
    val attributionText: String = MapBuildConfig.ATTRIBUTION,
    val attributionUrl: String = DEFAULT_ATTRIBUTION_URL,
) {
    fun styleUrl(darkTheme: Boolean): String = if (darkTheme) darkStyleUrl else lightStyleUrl

    companion object {
        const val DEFAULT_ATTRIBUTION_URL = "https://www.openstreetmap.org/copyright"
    }
}
