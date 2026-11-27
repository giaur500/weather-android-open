package emsoft.weather.core.map

import emsoft.weather.core.domain.model.RadarFrame
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Wynik dostosowania stylu MapLibre GL JSON pod język urządzenia i opcjonalną klatkę radaru. */
internal data class PatchedStyle(
    val json: String,
    /** Identyfikator pierwszej warstwy granic (lub etykiet), pod którą wstawiamy warstwę opadów. */
    val radarAnchorLayerId: String?,
)

/**
 * Modyfikuje wektorowy styl MapLibre GL JSON (OpenFreeMap, Stadia, MapTiler, CARTO):
 * 1. Przepina `text-field` warstw etykiet na język urządzenia (`name:pl` / `name:en` z zapasowym
 *    `name:latin` i `name`), zachowując dwuliniowe nazwy przy alfabetach niełacińskich (`Lwów\nЛьвів`).
 * 2. Wyznacza warstwę zakotwiczenia radaru (`boundary_*`, ew. pierwsza warstwa `symbol`), aby opady
 *    zawsze leżały pod granicami państw i nazwami miast.
 * 3. Dla [MapPreviewSnapshotter] potrafi bezpośrednio wstrzyknąć pojedyncze źródło i warstwę radaru
 *    w JSON stylu.
 */
internal object MapStylePatcher {
    private val json = Json { ignoreUnknownKeys = true }

    const val DEFAULT_RADAR_OPACITY = 0.72
    const val SNAPSHOT_RADAR_SOURCE_ID = "weather-radar-snapshot"
    const val SNAPSHOT_RADAR_LAYER_ID = "weather-radar-snapshot-layer"

    fun patch(
        rawStyleJson: String,
        languageCode: String,
        embeddedRadarFrame: RadarFrame? = null,
        radarOpacity: Double = DEFAULT_RADAR_OPACITY,
    ): PatchedStyle {
        val root = json.parseToJsonElement(rawStyleJson).jsonObject
        val normalizedLang = languageCode.lowercase().takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"

        val originalLayers = root["layers"]?.jsonArray.orEmpty()
        val localizedLayers = originalLayers.map { layerElement ->
            val layer = layerElement.jsonObject
            localizeLayerIfNeeded(layer, normalizedLang)
        }

        val anchorId = findRadarAnchorLayerId(localizedLayers)

        val updatedSources = if (embeddedRadarFrame != null) {
            val existingSources = root["sources"]?.jsonObject.orEmpty()
            val radarSource = buildJsonObject {
                put("type", "raster")
                put("tiles", buildJsonArray { add(JsonPrimitive(embeddedRadarFrame.tileUrlTemplate)) })
                put("tileSize", 256)
                put("minzoom", 0)
                put("maxzoom", embeddedRadarFrame.maxZoom)
                put("scheme", "xyz")
            }
            JsonObject(existingSources + (SNAPSHOT_RADAR_SOURCE_ID to radarSource))
        } else {
            root["sources"]?.jsonObject ?: JsonObject(emptyMap())
        }

        val updatedLayers = if (embeddedRadarFrame != null) {
            val radarLayer = buildJsonObject {
                put("id", SNAPSHOT_RADAR_LAYER_ID)
                put("type", "raster")
                put("source", SNAPSHOT_RADAR_SOURCE_ID)
                put(
                    "paint",
                    buildJsonObject {
                        put("raster-opacity", radarOpacity)
                        put("raster-fade-duration", 0)
                    },
                )
            }
            insertBeforeAnchor(localizedLayers, radarLayer, anchorId)
        } else {
            localizedLayers
        }

        val patchedRoot = JsonObject(
            root + mapOf(
                "sources" to updatedSources,
                "layers" to JsonArray(updatedLayers),
            ),
        )
        return PatchedStyle(json = patchedRoot.toString(), radarAnchorLayerId = anchorId)
    }

    private fun localizeLayerIfNeeded(layer: JsonObject, lang: String): JsonObject {
        if (layer["type"]?.jsonPrimitive?.contentOrNull != "symbol") return layer
        val layout = layer["layout"] as? JsonObject ?: return layer
        val textField = layout["text-field"] ?: return layer
        val serialized = textField.toString()

        // Pomijamy tarcze numerów dróg (`ref`) oraz warstwy bez etykiet nazw.
        val referencesName = serialized.contains("\"name") || serialized.contains("{name")
        if (!referencesName) return layer

        val localizedPrimary = buildJsonArray {
            add(JsonPrimitive("coalesce"))
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name:$lang")) })
            if (lang == "en") {
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name_en")) })
            }
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name:latin")) })
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name")) })
        }

        val newTextField: JsonElement = if (serialized.contains("name:nonlatin")) {
            val separator = if (serialized.contains("\\n")) "\n" else " "
            buildJsonArray {
                add(JsonPrimitive("case"))
                add(buildJsonArray { add(JsonPrimitive("has")); add(JsonPrimitive("name:nonlatin")) })
                add(
                    buildJsonArray {
                        add(JsonPrimitive("concat"))
                        add(localizedPrimary)
                        add(JsonPrimitive(separator))
                        add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name:nonlatin")) })
                    },
                )
                add(localizedPrimary)
            }
        } else {
            localizedPrimary
        }

        val updatedLayout = JsonObject(layout + ("text-field" to newTextField))
        return JsonObject(layer + ("layout" to updatedLayout))
    }

    private fun findRadarAnchorLayerId(layers: List<JsonObject>): String? {
        val boundary = layers.firstOrNull { layer ->
            val id = layer["id"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
            id.startsWith("boundary") || id.contains("border")
        }
        if (boundary != null) return boundary["id"]?.jsonPrimitive?.contentOrNull

        val firstSymbol = layers.firstOrNull { layer ->
            layer["type"]?.jsonPrimitive?.contentOrNull == "symbol"
        }
        return firstSymbol?.get("id")?.jsonPrimitive?.contentOrNull
    }

    private fun insertBeforeAnchor(
        layers: List<JsonObject>,
        radarLayer: JsonObject,
        anchorId: String?,
    ): List<JsonObject> {
        if (anchorId == null) return layers + radarLayer
        val index = layers.indexOfFirst { it["id"]?.jsonPrimitive?.contentOrNull == anchorId }
        if (index < 0) return layers + radarLayer
        return buildList(layers.size + 1) {
            addAll(layers.subList(0, index))
            add(radarLayer)
            addAll(layers.subList(index, layers.size))
        }
    }
}
