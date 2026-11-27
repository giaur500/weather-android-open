package emsoft.weather.core.map

/**
 * Oblicza wąskie okno klatek radaru utrzymywanych jednocześnie jako warstwy `RasterLayer` w MapLibre:
 * bieżąca klatka ma pełną widoczność (`opacity`), a sąsiednie (`-1`, `+1`, `+2`) są wczytane w tle
 * z `opacity = 0f`, dzięki czemu animacja osi czasu (`▶`) i przesuwanie suwaka odbywają się bez mrugania
 * przy ograniczonej liczbie jednoczesnych warstw GPU.
 */
internal object RadarLayerWindow {
    private const val LOOK_BEHIND = 1
    private const val LOOK_AHEAD = 2

    fun activeIndices(frameCount: Int, selectedIndex: Int): Set<Int> {
        if (frameCount <= 0) return emptySet()
        val clamped = selectedIndex.coerceIn(0, frameCount - 1)
        val result = LinkedHashSet<Int>(LOOK_BEHIND + LOOK_AHEAD + 1)
        for (offset in -LOOK_BEHIND..LOOK_AHEAD) {
            val idx = clamped + offset
            if (idx in 0 until frameCount) {
                result += idx
            }
        }
        // Zapętlenie animacji: na końcu serii zawczasu dogrywamy klatkę 0.
        if (clamped == frameCount - 1 && frameCount > 1) {
            result += 0
        }
        return result
    }

    fun sourceId(urlTemplate: String): String = "wx-overlay-src-${urlTemplate.hashCode().toUInt()}"

    fun layerId(urlTemplate: String): String = "wx-overlay-lyr-${urlTemplate.hashCode().toUInt()}"
}
