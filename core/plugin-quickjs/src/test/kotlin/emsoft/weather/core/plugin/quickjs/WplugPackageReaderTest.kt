package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.CustomBackendImportError
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.WeatherMapLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WplugPackageReaderTest {

    private val reader = WplugPackageReader()

    @Test
    fun `reads valid package with full manifest`() {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "MyProv",
              "version": "1.2.3",
              "displayName": "My Provider",
              "description": { "default": "Sample provider", "translations": { "pl": "Przykładowy dostawca" } },
              "attribution": { "displayName": "MyProv", "homepageUrl": "https://example.com" },
              "entry": "src/plugin.js",
              "allowedHosts": ["api.example.com", "tiles.example.com"],
              "capabilities": {
                "supportedHourlyRanges": ["HOURS_6", "DAYS_2"],
                "supportsCoordinatesForecast": true,
                "supportsAirQuality": true,
                "airQualityScale": "EAQI",
                "supportsLocationSearch": true,
                "mapLayers": ["PRECIPITATION"]
              },
              "supportsConnectionTest": true,
              "configSchema": {
                "fields": [
                  {
                    "type": "text",
                    "key": "apiKey",
                    "label": { "en": "API Key", "pl": "Klucz API" },
                    "required": true,
                    "secret": true,
                    "pattern": "^[A-Za-z0-9]{6,}$"
                  },
                  { "type": "toggle", "key": "beta", "label": "Beta", "defaultBool": true },
                  {
                    "type": "select",
                    "key": "model",
                    "label": "Model",
                    "defaultValue": "best",
                    "options": [
                      { "value": "best", "label": "Best match" },
                      { "value": "icon", "label": "ICON" }
                    ]
                  },
                  { "type": "notice", "key": "info", "label": "Free tier", "linkUrl": "https://example.com/docs" }
                ]
              },
              "radar": {
                "tileHttpRule": {
                  "hostSuffixes": ["tiles.example.com"],
                  "headers": { "X-Source": "weather" }
                },
                "legends": {
                  "PRECIPITATION": {
                    "collapsedLeftMetric": "Light",
                    "collapsedRightMetric": "Heavy",
                    "miniStrips": [{ "colorsArgb": ["#00FF00", "#FF0000"], "segmentWidthDp": 10 }],
                    "sections": [{
                      "metricTitle": "Rain",
                      "rows": [{ "colorArgb": "#FF00AAFF", "metricLabel": "1 mm/h" }]
                    }]
                  }
                }
              }
            }
        """.trimIndent()
        val wplug = buildWplugBytes(
            manifestJson = manifest,
            pluginJs = "globalThis.weatherPlugin = { refreshForecast: async () => ({}) };",
            entryName = "src/plugin.js",
        )

        val result = reader.read(wplug) as WplugReadResult.Ok
        val parsed = result.pkg.manifest
        assertEquals(BackendId("custom:myprov@1.2.3"), parsed.backendId)
        assertEquals("myprov", parsed.manifestId)
        assertEquals("1.2.3", parsed.version)
        assertEquals("Przykładowy dostawca", parsed.descriptor.description?.resolve("pl-PL"))
        assertEquals(setOf(HourlyRange.HOURS_6, HourlyRange.DAYS_2), parsed.descriptor.capabilities.supportedHourlyRanges)
        assertEquals(AirQualityScale.EAQI, parsed.descriptor.capabilities.airQualityScale)
        assertEquals(listOf(WeatherMapLayer.PRECIPITATION), parsed.descriptor.capabilities.mapLayers)
        assertEquals(4, parsed.descriptor.configSchema.fields.size)
        assertTrue(parsed.descriptor.configSchema.fields[0] is ConfigField.Text)
        assertTrue(parsed.descriptor.configSchema.fields[1] is ConfigField.Toggle)
        assertTrue(parsed.descriptor.configSchema.fields[2] is ConfigField.Select)
        assertTrue(parsed.descriptor.configSchema.fields[3] is ConfigField.Notice)
        assertEquals(setOf("tiles.example.com"), parsed.tileHttpRule?.hostSuffixes)
        assertEquals(0xFF00AAFFL, parsed.legends[WeatherMapLayer.PRECIPITATION]?.sections?.first()?.rows?.first()?.colorArgb)
        assertEquals(64, result.pkg.sha256.length)
    }

    @Test
    fun `rejects oversized archive`() {
        val huge = ByteArray(WplugPackageReader.MAX_ARCHIVE_BYTES + 1)
        val result = reader.read(huge) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.FILE_TOO_LARGE, result.error)
    }

    @Test
    fun `rejects non-zip payload`() {
        val result = reader.read("not a zip".toByteArray()) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.INVALID_ARCHIVE, result.error)
    }

    @Test
    fun `rejects zip slip entry`() {
        val malicious = buildZipBytes(
            mapOf(
                "../evil.js" to "alert(1)".toByteArray(),
                "manifest.json" to "{}".toByteArray(),
            ),
        )
        val result = reader.read(malicious) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.INVALID_ARCHIVE, result.error)
    }

    @Test
    fun `rejects archive without manifest`() {
        val zip = buildZipBytes(mapOf("plugin.js" to "globalThis.weatherPlugin = {};".toByteArray()))
        val result = reader.read(zip) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.MISSING_MANIFEST, result.error)
    }

    @Test
    fun `rejects unsupported plugin api version`() {
        val manifest = """
            {
              "pluginApiVersion": 99,
              "id": "demo",
              "version": "1.0.0",
              "displayName": "Demo",
              "attribution": { "displayName": "Demo" }
            }
        """.trimIndent()
        val result = reader.read(buildWplugBytes(manifest, "globalThis.weatherPlugin = {};")) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.UNSUPPORTED_API_VERSION, result.error)
    }

    @Test
    fun `rejects invalid allowed hosts including loopback and wildcard in prod mode`() {
        for (badHost in listOf("localhost", "127.0.0.1", "*.example.com", "https://api.example.com", "example.com/path")) {
            val manifest = """
                {
                  "pluginApiVersion": 1,
                  "id": "demo",
                  "version": "1.0.0",
                  "displayName": "Demo",
                  "attribution": { "displayName": "Demo" },
                  "allowedHosts": ["$badHost"]
                }
            """.trimIndent()
            val result = reader.read(buildWplugBytes(manifest, "globalThis.weatherPlugin = {};")) as WplugReadResult.Error
            assertEquals("Expected INVALID_MANIFEST for host $badHost", CustomBackendImportError.INVALID_MANIFEST, result.error)
        }
    }

    @Test
    fun `rejects tileHttpRule outside allowedHosts`() {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "demo",
              "version": "1.0.0",
              "displayName": "Demo",
              "attribution": { "displayName": "Demo" },
              "allowedHosts": ["api.example.com"],
              "radar": {
                "tileHttpRule": { "hostSuffixes": ["tiles.other.example"] }
              }
            }
        """.trimIndent()
        val result = reader.read(buildWplugBytes(manifest, "globalThis.weatherPlugin = {};")) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.INVALID_MANIFEST, result.error)
    }

    @Test
    fun `rejects missing entry script`() {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "demo",
              "version": "1.0.0",
              "displayName": "Demo",
              "attribution": { "displayName": "Demo" },
              "entry": "missing.js"
            }
        """.trimIndent()
        val zip = buildZipBytes(mapOf("manifest.json" to manifest.toByteArray()))
        val result = reader.read(zip) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.MISSING_ENTRY_SCRIPT, result.error)
    }

    @Test
    fun `defaults json overrides allowUserEdit and field defaults for text toggle and select`() {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "withdefaults",
              "version": "1.0.0",
              "displayName": "With Defaults",
              "attribution": { "displayName": "With Defaults" },
              "configSchema": {
                "allowUserEdit": true,
                "fields": [
                  { "type": "text", "key": "apiKey", "label": "API Key", "defaultValue": "old-key" },
                  { "type": "toggle", "key": "beta", "label": "Beta", "defaultBool": false },
                  {
                    "type": "select",
                    "key": "model",
                    "label": "Model",
                    "defaultValue": "best",
                    "options": [
                      { "value": "best", "label": "Best" },
                      { "value": "ecmwf", "label": "ECMWF" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val defaults = """
            {
              "allowUserEdit": false,
              "values": {
                "apiKey": "baked-key",
                "beta": true,
                "model": "ecmwf",
                "baseUrl": "https://api.example.com"
              }
            }
        """.trimIndent()

        val result = reader.read(
            buildWplugBytes(
                manifestJson = manifest,
                pluginJs = "globalThis.weatherPlugin = { refreshForecast: async () => ({}) };",
                defaultsJson = defaults,
            ),
        ) as WplugReadResult.Ok

        val schema = result.pkg.manifest.descriptor.configSchema
        assertEquals(false, schema.allowUserEdit)
        assertEquals(
            mapOf("apiKey" to "baked-key", "beta" to "true", "model" to "ecmwf"),
            schema.defaultValues(),
        )
        assertTrue(result.pkg.manifest.defaultsValuesJson.contains("https://api.example.com"))
    }

    @Test
    fun `rejects malformed defaults json or invalid select option in defaults`() {
        val manifest = """
            {
              "pluginApiVersion": 1,
              "id": "baddefaults",
              "version": "1.0.0",
              "displayName": "Bad Defaults",
              "attribution": { "displayName": "Bad Defaults" },
              "configSchema": {
                "fields": [
                  {
                    "type": "select",
                    "key": "model",
                    "label": "Model",
                    "options": [{ "value": "best", "label": "Best" }]
                  }
                ]
              }
            }
        """.trimIndent()
        val js = "globalThis.weatherPlugin = { refreshForecast: async () => ({}) };"

        val malformed = reader.read(buildWplugBytes(manifest, js, defaultsJson = "{broken")) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.INVALID_MANIFEST, malformed.error)

        val unknownOption = reader.read(
            buildWplugBytes(manifest, js, defaultsJson = """{"values":{"model":"nonexistent"}}"""),
        ) as WplugReadResult.Error
        assertEquals(CustomBackendImportError.INVALID_MANIFEST, unknownOption.error)
    }
}
