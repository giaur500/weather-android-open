// Zewnętrzna wtyczka demonstracyjna offline (.wplug) — pokrywa wszystkie pola GUI aplikacji.

import { readDemoConfig } from "./config.js";
import {
  findCatalogLocation,
  isInsidePoland,
  resolveProfileForLocation,
} from "./data/locations.js";
import { generateForecast } from "./generators/forecast.js";
import { reverseGeocodeDemo, searchDemoLocations } from "./generators/geocoding.js";
import { generateRadarTimeline } from "./generators/radar.js";

const weatherPlugin = {
  async refreshForecast(req) {
    const cfg = readDemoConfig(req && req.config);
    const reqLoc = (req && req.location) || {};
    const catalogEntry = findCatalogLocation(reqLoc);

    if (catalogEntry && catalogEntry.unsupported) {
      throw host.error(
        "LOCATION_NOT_SUPPORTED",
        "Demo: ta lokalizacja celowo nie jest obsługiwana (test stanu Brak danych).",
      );
    }

    if (cfg.rejectOutsidePoland && !isInsidePoland(Number(reqLoc.latitude), Number(reqLoc.longitude))) {
      throw host.error(
        "LOCATION_NOT_SUPPORTED",
        "Demo: lokalizacja spoza Polski została odrzucona zgodnie z ustawieniem wtyczki.",
      );
    }

    const profile = resolveProfileForLocation(catalogEntry, cfg.scenarioPreset);
    return generateForecast(req || {}, catalogEntry, profile, cfg);
  },

  async searchLocations(req) {
    return searchDemoLocations(req || {});
  },

  async reverseGeocode(req) {
    return reverseGeocodeDemo(req || {});
  },

  async loadRadarTimeline(req) {
    return generateRadarTimeline(req || {});
  },

  async testConnection(config) {
    const cfg = readDemoConfig(config);
    const token = cfg.testToken.toLowerCase();
    if (token === "invalid") {
      return { ok: false, error: { code: "API_KEY_REJECTED", message: "Demo: nieprawidłowy token testowy." } };
    }
    if (token === "offline") {
      return { ok: false, error: { code: "NO_CONNECTION", message: "Demo: symulowany brak połączenia." } };
    }
    if (token === "server") {
      return { ok: false, error: { code: "HTTP", httpCode: 503, message: "Demo: symulowany błąd serwera 503." } };
    }
    return { ok: true };
  },
};

export default weatherPlugin;
