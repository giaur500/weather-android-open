package emsoft.weather.core.plugin.quickjs

import emsoft.weather.core.backend.TileHttpRule
import emsoft.weather.core.domain.model.AirQualityScale
import emsoft.weather.core.domain.model.BackendAttribution
import emsoft.weather.core.domain.model.BackendCapabilities
import emsoft.weather.core.domain.model.BackendConfigSchema
import emsoft.weather.core.domain.model.BackendDescriptor
import emsoft.weather.core.domain.model.BackendId
import emsoft.weather.core.domain.model.ConfigField
import emsoft.weather.core.domain.model.HourlyRange
import emsoft.weather.core.domain.model.LegendMiniStripSpec
import emsoft.weather.core.domain.model.LegendRowSpec
import emsoft.weather.core.domain.model.LegendSectionSpec
import emsoft.weather.core.domain.model.LocalizedText
import emsoft.weather.core.domain.model.MapLegendSpec
import emsoft.weather.core.domain.model.WeatherMapLayer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Tekst lokalizowalny w `manifest.json`. Obsługuje zarówno prosty napis (`"API Key"`), jak i obiekt
 * `{ "default": "API Key", "translations": { "pl": "Klucz API" } }` albo skróconą mapę języków
 * `{ "en": "API Key", "pl": "Klucz API" }`.
 */
@Serializable(with = LocalizedTextDtoSerializer::class)
internal data class LocalizedTextDto(
    val default: String,
    val translations: Map<String, String> = emptyMap(),
) {
    fun toDomain(): LocalizedText = LocalizedText(default = default, translations = translations)
}

internal object LocalizedTextDtoSerializer : KSerializer<LocalizedTextDto> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("LocalizedTextDto")

    override fun deserialize(decoder: Decoder): LocalizedTextDto {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw SerializationException("LocalizedTextDto wymaga dekodera JSON")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                if (!element.isString) throw SerializationException("Oczekiwano napisu dla tekstu lokalizowanego")
                LocalizedTextDto(default = element.content)
            }
            is JsonObject -> {
                val explicitDefault = element["default"]?.jsonPrimitive?.contentOrNull
                val explicitTranslations = element["translations"]?.jsonObject
                    ?.mapValues { (_, value) -> value.jsonPrimitive.content }
                    .orEmpty()
                if (explicitDefault != null) {
                    LocalizedTextDto(default = explicitDefault, translations = explicitTranslations)
                } else {
                    val flat = element.mapValues { (_, value) -> value.jsonPrimitive.content }
                    val fallback = flat["en"] ?: flat.values.firstOrNull()
                        ?: throw SerializationException("Pusty obiekt tekstu lokalizowanego")
                    LocalizedTextDto(default = fallback, translations = flat)
                }
            }
            else -> throw SerializationException("Nieprawidłowy typ dla tekstu lokalizowanego")
        }
    }

    override fun serialize(encoder: Encoder, value: LocalizedTextDto) {
        error("Serializacja manifestu nie jest używana")
    }
}

@Serializable
internal data class PluginDefaultsDto(
    val allowUserEdit: Boolean? = null,
    val values: Map<String, JsonElement> = emptyMap(),
)

@Serializable
internal data class PluginManifestDto(
    val pluginApiVersion: Int,
    val id: String,
    val version: String,
    val displayName: String,
    val description: LocalizedTextDto? = null,
    val attribution: AttributionDto,
    val entry: String = "plugin.js",
    val allowedHosts: List<String> = emptyList(),
    val capabilities: CapabilitiesDto = CapabilitiesDto(),
    val supportsConnectionTest: Boolean = false,
    val forecastUrlTemplate: String? = null,
    val configSchema: ConfigSchemaDto? = null,
    val radar: RadarManifestDto? = null,
)

@Serializable
internal data class AttributionDto(
    val displayName: String,
    val homepageUrl: String? = null,
)

@Serializable
internal data class CapabilitiesDto(
    val supportedHourlyRanges: List<String> = listOf(HourlyRange.DAY_1.name),
    val supportsCoordinatesForecast: Boolean = true,
    val supportsQuarters: Boolean = false,
    val supportsAirQuality: Boolean = false,
    val airQualityScale: String? = null,
    val supportsAlerts: Boolean = false,
    val supportsTwilight: Boolean = false,
    val supportsLocationSearch: Boolean = false,
    val supportsReverseGeocoding: Boolean = false,
    val mapLayers: List<String> = emptyList(),
)

@Serializable
internal data class ConfigSchemaDto(
    val allowUserEdit: Boolean? = null,
    val fields: List<ConfigFieldDto> = emptyList(),
)

@Serializable
internal data class ConfigFieldDto(
    val type: String,
    val key: String,
    val label: LocalizedTextDto,
    val description: LocalizedTextDto? = null,
    val placeholder: LocalizedTextDto? = null,
    val defaultValue: String? = null,
    val defaultBool: Boolean? = null,
    val required: Boolean = false,
    val secret: Boolean = false,
    val helpUrl: String? = null,
    val helpLinkLabel: LocalizedTextDto? = null,
    val linkUrl: String? = null,
    val linkLabel: LocalizedTextDto? = null,
    val options: List<ConfigSelectOptionDto> = emptyList(),
    /** Opcjonalne wyrażenie regularne walidacji pola tekstowego (dla niepustej wartości). */
    val pattern: String? = null,
    val patternError: LocalizedTextDto? = null,
)

@Serializable
internal data class ConfigSelectOptionDto(
    val value: String,
    val label: LocalizedTextDto,
)

@Serializable
internal data class RadarManifestDto(
    val tileHttpRule: TileHttpRuleDto? = null,
    val legends: Map<String, MapLegendDto> = emptyMap(),
)

@Serializable
internal data class TileHttpRuleDto(
    val hostSuffixes: List<String>,
    val shortCircuitNoContent: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val collapseEmptyPngPathSegment: String? = null,
    val emptyPngMaxBytes: Int = TileHttpRule.DEFAULT_EMPTY_PNG_MAX_BYTES,
)

@Serializable
internal data class MapLegendDto(
    val collapsedLeftMetric: LocalizedTextDto,
    val collapsedLeftImperial: LocalizedTextDto? = null,
    val collapsedRightMetric: LocalizedTextDto? = null,
    val collapsedRightImperial: LocalizedTextDto? = null,
    val miniStrips: List<LegendMiniStripDto> = emptyList(),
    val sections: List<LegendSectionDto> = emptyList(),
)

@Serializable
internal data class LegendMiniStripDto(
    val colorsArgb: List<String>,
    val segmentWidthDp: Int = 8,
)

@Serializable
internal data class LegendSectionDto(
    val metricTitle: LocalizedTextDto,
    val imperialTitle: LocalizedTextDto? = null,
    val rows: List<LegendRowDto> = emptyList(),
)

@Serializable
internal data class LegendRowDto(
    val colorArgb: String,
    val metricLabel: LocalizedTextDto,
    val imperialLabel: LocalizedTextDto? = null,
)

internal data class FieldPatternRule(
    val regex: Regex,
    val error: LocalizedText,
)

internal data class ParsedManifestModel(
    val backendId: BackendId,
    val manifestId: String,
    val version: String,
    val descriptor: BackendDescriptor,
    val entryPath: String,
    val allowedHosts: Set<String>,
    val supportsConnectionTest: Boolean,
    val forecastUrlTemplate: String?,
    val fieldPatterns: Map<String, FieldPatternRule>,
    val tileHttpRule: TileHttpRule?,
    val legends: Map<WeatherMapLayer, MapLegendSpec>,
    /** Zserializowany obiekt JSON `values` z `defaults.json` (wstrzykiwany jako `host.defaults`). */
    val defaultsValuesJson: String = "{}",
)

internal object ManifestMapper {

    fun map(
        dto: PluginManifestDto,
        defaults: PluginDefaultsDto?,
        defaultsValuesJson: String,
        backendId: BackendId,
        normId: String,
        normVersion: String,
        allowedHosts: Set<String>,
    ): ParsedManifestModel {
        val displayName = dto.displayName.trim()
        require(displayName.isNotEmpty()) { "Pole displayName nie może być puste" }
        val attributionName = dto.attribution.displayName.trim()
        require(attributionName.isNotEmpty()) { "Pole attribution.displayName nie może być puste" }
        dto.attribution.homepageUrl?.let { requireHttpOrHttpsUrl(it, "attribution.homepageUrl") }

        val hourlyRanges = dto.capabilities.supportedHourlyRanges
            .map { name -> parseEnum<HourlyRange>(name, "capabilities.supportedHourlyRanges") }
            .toSet()
            .ifEmpty { setOf(HourlyRange.DAY_1) }

        val airQualityScale = dto.capabilities.airQualityScale
            ?.takeIf { it.isNotBlank() }
            ?.let { parseEnum<AirQualityScale>(it, "capabilities.airQualityScale") }

        val mapLayers = dto.capabilities.mapLayers
            .map { name -> parseEnum<WeatherMapLayer>(name, "capabilities.mapLayers") }
            .distinct()

        val capabilities = BackendCapabilities(
            supportedHourlyRanges = hourlyRanges,
            supportsCoordinatesForecast = dto.capabilities.supportsCoordinatesForecast,
            supportsQuarters = dto.capabilities.supportsQuarters,
            supportsAirQuality = dto.capabilities.supportsAirQuality,
            airQualityScale = airQualityScale,
            supportsAlerts = dto.capabilities.supportsAlerts,
            supportsTwilight = dto.capabilities.supportsTwilight,
            supportsLocationSearch = dto.capabilities.supportsLocationSearch,
            supportsReverseGeocoding = dto.capabilities.supportsReverseGeocoding,
            mapLayers = mapLayers,
        )

        val fieldPatterns = linkedMapOf<String, FieldPatternRule>()
        val configSchema = mapConfigSchema(dto.configSchema, defaults, fieldPatterns)

        val descriptor = BackendDescriptor(
            id = backendId,
            displayName = displayName,
            description = dto.description?.toDomain(),
            attribution = BackendAttribution(
                displayName = attributionName,
                homepageUrl = dto.attribution.homepageUrl?.trim()?.takeIf { it.isNotEmpty() },
            ),
            capabilities = capabilities,
            configSchema = configSchema,
        )

        val tileHttpRule = dto.radar?.tileHttpRule?.let { ruleDto ->
            val suffixes = ruleDto.hostSuffixes
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()
            require(suffixes.isNotEmpty()) { "radar.tileHttpRule.hostSuffixes nie może być puste" }
            // Każda reguła kafelków wtyczki może dotyczyć wyłącznie hostów zadeklarowanych w allowedHosts.
            val forbidden = suffixes.filterNot { suffix -> allowedHosts.any { allowed -> hostMatchesAllowed(suffix, allowed) } }
            require(forbidden.isEmpty()) {
                "radar.tileHttpRule.hostSuffixes wykracza poza allowedHosts: ${forbidden.joinToString()}"
            }
            TileHttpRule(
                hostSuffixes = suffixes,
                shortCircuitNoContent = ruleDto.shortCircuitNoContent,
                headers = ruleDto.headers,
                collapseEmptyPngPathSegment = ruleDto.collapseEmptyPngPathSegment?.takeIf { it.isNotBlank() },
                emptyPngMaxBytes = ruleDto.emptyPngMaxBytes.coerceIn(0, 4096),
            )
        }

        val legends = dto.radar?.legends.orEmpty().entries.associate { (layerKey, legendDto) ->
            val layer = parseEnum<WeatherMapLayer>(layerKey, "radar.legends")
            layer to mapLegend(legendDto)
        }

        return ParsedManifestModel(
            backendId = backendId,
            manifestId = normId,
            version = normVersion,
            descriptor = descriptor,
            entryPath = dto.entry.trim(),
            allowedHosts = allowedHosts,
            supportsConnectionTest = dto.supportsConnectionTest,
            forecastUrlTemplate = dto.forecastUrlTemplate?.trim()?.takeIf { it.isNotEmpty() },
            fieldPatterns = fieldPatterns,
            tileHttpRule = tileHttpRule,
            legends = legends,
            defaultsValuesJson = defaultsValuesJson,
        )
    }

    private fun mapConfigSchema(
        dto: ConfigSchemaDto?,
        defaults: PluginDefaultsDto?,
        fieldPatterns: MutableMap<String, FieldPatternRule>,
    ): BackendConfigSchema {
        if (dto == null || dto.fields.isEmpty()) return BackendConfigSchema.Empty
        val defaultValues = defaults?.values.orEmpty()
        val seenKeys = hashSetOf<String>()
        val fields = dto.fields.map { field ->
            val key = field.key.trim()
            require(key.isNotEmpty()) { "Klucz pola konfiguracji nie może być pusty" }
            require(seenKeys.add(key)) { "Zduplikowany klucz pola konfiguracji: $key" }
            val defaultOverride = defaultValues[key]
            when (field.type.trim().lowercase()) {
                "text" -> {
                    field.helpUrl?.let { requireHttpOrHttpsUrl(it, "configSchema.fields[$key].helpUrl") }
                    if (!field.pattern.isNullOrBlank()) {
                        val regex = Regex(field.pattern)
                        val error = field.patternError?.toDomain() ?: LocalizedText.of(
                            en = "Invalid value format",
                            pl = "Nieprawidłowy format wartości",
                        )
                        fieldPatterns[key] = FieldPatternRule(regex = regex, error = error)
                    }
                    val resolvedDefault = defaultOverride?.let { requirePrimitiveString(it, key) }
                        ?: field.defaultValue.orEmpty()
                    ConfigField.Text(
                        key = key,
                        label = field.label.toDomain(),
                        description = field.description?.toDomain(),
                        placeholder = field.placeholder?.toDomain(),
                        defaultValue = resolvedDefault,
                        required = field.required,
                        secret = field.secret,
                        helpUrl = field.helpUrl?.trim()?.takeIf { it.isNotEmpty() },
                        helpLinkLabel = field.helpLinkLabel?.toDomain(),
                    )
                }
                "toggle" -> {
                    val resolvedBool = defaultOverride?.let { requirePrimitiveBoolean(it, key) }
                        ?: field.defaultBool
                        ?: field.defaultValue?.toBooleanStrictOrNull()
                        ?: false
                    ConfigField.Toggle(
                        key = key,
                        label = field.label.toDomain(),
                        description = field.description?.toDomain(),
                        defaultValue = resolvedBool,
                    )
                }
                "select" -> {
                    require(field.options.isNotEmpty()) { "Pole select '$key' musi mieć co najmniej jedną opcję" }
                    val options = field.options.map { opt ->
                        ConfigField.Select.Option(value = opt.value, label = opt.label.toDomain())
                    }
                    val defaultVal = if (defaultOverride != null) {
                        val candidate = requirePrimitiveString(defaultOverride, key)
                        require(options.any { it.value == candidate }) {
                            "Wartość domyślna '$candidate' z defaults.json dla pola '$key' nie istnieje na liście opcji"
                        }
                        candidate
                    } else {
                        field.defaultValue?.takeIf { def -> options.any { it.value == def } }
                            ?: options.first().value
                    }
                    ConfigField.Select(
                        key = key,
                        label = field.label.toDomain(),
                        description = field.description?.toDomain(),
                        options = options,
                        defaultValue = defaultVal,
                    )
                }
                "notice" -> {
                    field.linkUrl?.let { requireHttpOrHttpsUrl(it, "configSchema.fields[$key].linkUrl") }
                    ConfigField.Notice(
                        key = key,
                        label = field.label.toDomain(),
                        description = field.description?.toDomain(),
                        linkUrl = field.linkUrl?.trim()?.takeIf { it.isNotEmpty() },
                        linkLabel = field.linkLabel?.toDomain(),
                    )
                }
                else -> throw IllegalArgumentException("Nieznany typ pola konfiguracji '${field.type}' dla klucza '$key'")
            }
        }
        return BackendConfigSchema(
            fields = fields,
            allowUserEdit = defaults?.allowUserEdit ?: dto.allowUserEdit ?: fields.isNotEmpty(),
        )
    }

    private fun requirePrimitiveString(element: JsonElement, key: String): String {
        if (element is JsonNull || element !is JsonPrimitive) {
            throw IllegalArgumentException("Wartość w defaults.json dla pola '$key' musi być prymitywem JSON")
        }
        return element.content
    }

    private fun requirePrimitiveBoolean(element: JsonElement, key: String): Boolean {
        if (element is JsonNull || element !is JsonPrimitive) {
            throw IllegalArgumentException("Wartość w defaults.json dla pola toggle '$key' musi być typu logicznego")
        }
        return element.booleanOrNull
            ?: element.content.toBooleanStrictOrNull()
            ?: throw IllegalArgumentException("Nieprawidłowa wartość logiczna '${element.content}' w defaults.json dla pola '$key'")
    }

    private fun mapLegend(dto: MapLegendDto): MapLegendSpec {
        val leftMetric = dto.collapsedLeftMetric.toDomain()
        val rightMetric = dto.collapsedRightMetric?.toDomain()
        return MapLegendSpec(
            collapsedLeftMetric = leftMetric,
            collapsedLeftImperial = dto.collapsedLeftImperial?.toDomain() ?: leftMetric,
            collapsedRightMetric = rightMetric,
            collapsedRightImperial = dto.collapsedRightImperial?.toDomain() ?: rightMetric,
            miniStrips = dto.miniStrips.map { strip ->
                LegendMiniStripSpec(
                    colorsArgb = strip.colorsArgb.map(::parseArgbColor),
                    segmentWidthDp = strip.segmentWidthDp.coerceIn(1, 64),
                )
            },
            sections = dto.sections.map { section ->
                val metricTitle = section.metricTitle.toDomain()
                LegendSectionSpec(
                    metricTitle = metricTitle,
                    imperialTitle = section.imperialTitle?.toDomain() ?: metricTitle,
                    rows = section.rows.map { row ->
                        val metricLabel = row.metricLabel.toDomain()
                        LegendRowSpec(
                            colorArgb = parseArgbColor(row.colorArgb),
                            metricLabel = metricLabel,
                            imperialLabel = row.imperialLabel?.toDomain() ?: metricLabel,
                        )
                    },
                )
            },
        )
    }

    internal fun parseArgbColor(raw: String): Long {
        val cleaned = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        return when (cleaned.length) {
            6 -> 0xFF000000L or cleaned.toLong(16)
            8 -> cleaned.toLong(16)
            else -> throw IllegalArgumentException("Nieprawidłowy kolor ARGB: $raw")
        }
    }

    internal fun hostMatchesAllowed(host: String, allowedHost: String): Boolean {
        val h = host.lowercase()
        val a = allowedHost.lowercase()
        return h == a || h.endsWith(".$a")
    }

    private fun requireHttpOrHttpsUrl(raw: String, fieldName: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            "Pole $fieldName musi zaczynać się od https:// lub http://"
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String, fieldName: String): T =
        enumValues<T>().firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: throw IllegalArgumentException("Nieznana wartość '$raw' w polu $fieldName")
}
