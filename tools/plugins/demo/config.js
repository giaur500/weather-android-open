const D = host.defaults || {};

export const DEFAULT_TTL_SECONDS = Number(D.ttlSeconds) || 600;

const VALID_SCENARIOS = [
  "auto",
  "full_showcase",
  "clear_day",
  "storm",
  "snow",
  "fog",
  "heatwave",
];

const VALID_ALERT_MODES = [
  "by_location",
  "all_levels",
  "single_yellow",
  "none",
];

const VALID_AQI_SCALES = ["EAQI", "US_EPA"];

function readBool(config, key, fallback) {
  if (config && config[key] !== undefined && config[key] !== null) {
    const raw = String(config[key]).trim().toLowerCase();
    if (raw === "true") return true;
    if (raw === "false") return false;
  }
  if (D[key] !== undefined && D[key] !== null) {
    const def = String(D[key]).trim().toLowerCase();
    if (def === "true") return true;
    if (def === "false") return false;
  }
  return fallback;
}

function readEnum(config, key, allowed, fallback) {
  const raw = config && config[key] !== undefined && config[key] !== null
    ? String(config[key]).trim()
    : (D[key] !== undefined && D[key] !== null ? String(D[key]).trim() : "");
  for (let i = 0; i < allowed.length; i++) {
    if (allowed[i].toLowerCase() === raw.toLowerCase()) {
      return allowed[i];
    }
  }
  return fallback;
}

function readString(config, key) {
  if (config && config[key] !== undefined && config[key] !== null) {
    return String(config[key]).trim();
  }
  if (D[key] !== undefined && D[key] !== null) {
    return String(D[key]).trim();
  }
  return "";
}

export function readDemoConfig(config) {
  return {
    scenarioPreset: readEnum(config, "scenario_preset", VALID_SCENARIOS, "auto"),
    alertMode: readEnum(config, "alert_mode", VALID_ALERT_MODES, "by_location"),
    aqiScale: readEnum(config, "aqi_scale", VALID_AQI_SCALES, "EAQI"),
    includeSynopticCommentary: readBool(config, "include_synoptic_commentary", true),
    includeGroundTemperature: readBool(config, "include_ground_temperature", true),
    includeSurfacePressure: readBool(config, "include_surface_pressure", true),
    includeQuarters: readBool(config, "include_quarters", true),
    rejectOutsidePoland: readBool(config, "reject_outside_poland", false),
    commentaryTag: readString(config, "commentary_tag"),
    testToken: readString(config, "test_token"),
  };
}
