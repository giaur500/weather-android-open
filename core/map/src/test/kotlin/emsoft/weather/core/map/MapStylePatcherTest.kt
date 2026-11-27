package emsoft.weather.core.map

import emsoft.weather.core.domain.model.RadarFrame
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Testy lokalizacji etykiet stylu MapLibre JSON i wstawiania warstwy radaru pod granicami. */
class MapStylePatcherTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val samplePositronStyle = """
        {
          "version": 8,
          "sources": {
            "openmaptiles": { "type": "vector", "url": "https://tiles.openfreemap.org/planet" }
          },
          "layers": [
            { "id": "background", "type": "background" },
            { "id": "water", "type": "fill", "source": "openmaptiles" },
            { "id": "boundary_3", "type": "line", "source": "openmaptiles" },
            { "id": "boundary_2", "type": "line", "source": "openmaptiles" },
            {
              "id": "highway-shield-non-us",
              "type": "symbol",
              "layout": { "text-field": ["to-string", ["get", "ref"]] }
            },
            {
              "id": "label_city",
              "type": "symbol",
              "layout": {
                "text-field": [
                  "case",
                  ["has", "name:nonlatin"],
                  ["concat", ["get", "name:latin"], "\n", ["get", "name:nonlatin"]],
                  ["coalesce", ["get", "name_en"], ["get", "name"]]
                ]
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `localizes place labels to Polish while preserving Cyrillic second line and road shields`() {
        val patched = MapStylePatcher.patch(samplePositronStyle, languageCode = "pl")

        assertEquals("boundary_3", patched.radarAnchorLayerId)
        val root = json.parseToJsonElement(patched.json).jsonObject
        val layers = root["layers"]!!.jsonArray.associateBy { it.jsonObject["id"]!!.jsonPrimitive.content }

        val shieldField = layers["highway-shield-non-us"]!!.jsonObject["layout"]!!.jsonObject["text-field"].toString()
        assertTrue(shieldField.contains("\"ref\""))
        assertFalse(shieldField.contains("name:pl"))

        val cityField = layers["label_city"]!!.jsonObject["layout"]!!.jsonObject["text-field"].toString()
        assertTrue(cityField.contains("\"name:pl\""))
        assertTrue(cityField.contains("\"name:latin\""))
        assertTrue(cityField.contains("\"name:nonlatin\""))
        assertTrue(cityField.contains("\\n"))
    }

    @Test
    fun `injects snapshot radar raster layer immediately below boundary layer`() {
        val frame = RadarFrame(
            timestamp = Instant.parse("2026-11-24T14:45:00Z"),
            tileUrlTemplate = "https://tiles.example.org/radar/precipitation?ts=1&xyz={x}:{y}:{z}",
            isForecast = false,
            maxZoom = 13,
        )

        val patched = MapStylePatcher.patch(samplePositronStyle, languageCode = "pl", embeddedRadarFrame = frame)
        val root = json.parseToJsonElement(patched.json).jsonObject

        val sources = root["sources"]!!.jsonObject
        val radarSource = sources[MapStylePatcher.SNAPSHOT_RADAR_SOURCE_ID]!!.jsonObject
        assertEquals("raster", radarSource["type"]!!.jsonPrimitive.content)
        assertEquals(13, radarSource["maxzoom"]!!.jsonPrimitive.content.toInt())

        val layerIds = root["layers"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        val radarIndex = layerIds.indexOf(MapStylePatcher.SNAPSHOT_RADAR_LAYER_ID)
        val boundaryIndex = layerIds.indexOf("boundary_3")
        val cityIndex = layerIds.indexOf("label_city")
        assertTrue(radarIndex > 0)
        assertEquals(boundaryIndex - 1, radarIndex)
        assertTrue(radarIndex < cityIndex)
    }
}
