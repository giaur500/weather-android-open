package emsoft.weather.core.backend

/**
 * Reguła obsługi żądań HTTP kafelków mapy dla konkretnego dostawcy radaru — w czystym Kotlinie,
 * bez wyciekania domen ani nagłówków dostawcy do `:core:map`.
 *
 * @param hostSuffixes dopasowywane sufiksy hostów, np. `setOf("tiles.example.com")` (dopasuje host i jego subdomeny)
 * @param shortCircuitNoContent `true` zwraca od razu `HTTP 204` bez wyjścia w sieć (przydatne dla wtyczek offline)
 * @param headers dodatkowe nagłówki HTTP dokładane dla dopasowanych hostów
 * @param collapseEmptyPngPathSegment jeśli ustawione, puste kafelki PNG (<= [emptyPngMaxBytes]) pod
 *   ścieżką zawierającą ten segment są zamieniane na `HTTP 204`, żeby nie wysyłać pustych tekstur na GPU
 */
data class TileHttpRule(
    val hostSuffixes: Set<String>,
    val shortCircuitNoContent: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val collapseEmptyPngPathSegment: String? = null,
    val emptyPngMaxBytes: Int = DEFAULT_EMPTY_PNG_MAX_BYTES,
) {
    fun matchesHost(host: String): Boolean {
        val normalized = host.lowercase()
        return hostSuffixes.any { suffix ->
            val target = suffix.lowercase()
            normalized == target || normalized.endsWith(".$target")
        }
    }

    companion object {
        const val DEFAULT_EMPTY_PNG_MAX_BYTES = 160
    }
}

/** Dostawca bieżących reguł HTTP dla kafelków mapy (wstrzykiwany z `:core:data` do `:core:map`). */
fun interface TileHttpRulesProvider {
    fun rules(): List<TileHttpRule>

    companion object {
        val Empty = TileHttpRulesProvider { emptyList() }
    }
}
