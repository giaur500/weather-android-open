// Wyszukiwarka lokalizacji demo (z normalizacją polskich znaków) oraz reverse geocoding offline.

import { CATALOG_LOCATIONS, haversineKm } from "../data/locations.js";
import { isPolish } from "../data/profiles.js";

const FOLD_MAP = {
  ą: "a", ć: "c", ę: "e", ł: "l", ń: "n", ó: "o", ś: "s", ź: "z", ż: "z",
  á: "a", à: "a", â: "a", ä: "a", é: "e", è: "e", ê: "e", ë: "e",
  í: "i", ì: "i", î: "i", ï: "i", ö: "o", ô: "o", ú: "u", ù: "u", û: "u", ü: "u",
};

export function foldText(text) {
  const lower = String(text || "").toLowerCase();
  let normalized = lower;
  try {
    normalized = lower.normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  } catch (_) {
    // Fallback poniżej.
  }
  let out = "";
  for (let i = 0; i < normalized.length; i++) {
    const ch = normalized[i];
    out += FOLD_MAP[ch] || ch;
  }
  return out.trim();
}

function toLocationDto(item, languageTag) {
  const pl = isPolish(languageTag);
  return {
    id: item.id,
    name: pl ? item.name : (item.nameEn || item.name),
    latitude: item.latitude,
    longitude: item.longitude,
    address: pl ? item.address : (item.addressEn || item.address),
    adminDistrict: item.adminDistrict,
    country: item.country,
    countryCode: item.countryCode,
    timeZone: item.timeZone,
    providerKey: item.providerKey,
  };
}

export function searchDemoLocations(req) {
  const query = foldText(req && req.query);
  if (!query) {
    return { locations: [] };
  }
  const languageTag = (req && req.languageTag) || "pl-PL";
  const matches = [];
  for (let i = 0; i < CATALOG_LOCATIONS.length; i++) {
    const item = CATALOG_LOCATIONS[i];
    const haystack = foldText(
      [
        item.name,
        item.nameEn || "",
        item.address || "",
        item.addressEn || "",
        item.adminDistrict || "",
        item.country || "",
        item.providerKey || "",
        ...(item.tags || []),
      ].join(" "),
    );
    if (haystack.indexOf(query) >= 0) {
      matches.push(toLocationDto(item, languageTag));
    }
  }
  return { locations: matches };
}

export function reverseGeocodeDemo(req) {
  const lat = Number(req && req.latitude);
  const lon = Number(req && req.longitude);
  if (!Number.isFinite(lat) || !Number.isFinite(lon)) {
    return { location: null };
  }
  const languageTag = (req && req.languageTag) || "pl-PL";

  let nearest = null;
  let nearestDist = Infinity;
  for (let i = 0; i < CATALOG_LOCATIONS.length; i++) {
    const item = CATALOG_LOCATIONS[i];
    if (item.unsupported) continue;
    if (item.providerKey.startsWith("scene-") || item.providerKey.startsWith("alert") || item.providerKey.startsWith("trend-")) {
      continue;
    }
    const d = haversineKm(lat, lon, item.latitude, item.longitude);
    if (d < nearestDist) {
      nearestDist = d;
      nearest = item;
    }
  }

  if (nearest && nearestDist <= 60.0) {
    const dto = toLocationDto(nearest, languageTag);
    return {
      location: {
        ...dto,
        id: "@current",
        latitude: lat,
        longitude: lon,
      },
    };
  }

  const pl = isPolish(languageTag);
  const latStr = lat.toFixed(2);
  const lonStr = lon.toFixed(2);
  return {
    location: {
      id: "@current",
      name: pl ? "Lokalizacja Demo" : "Demo Location",
      latitude: lat,
      longitude: lon,
      address: pl ? `Punkt demonstracyjny (${latStr}, ${lonStr})` : `Demo point (${latStr}, ${lonStr})`,
      adminDistrict: null,
      country: pl ? "Tryb Demo" : "Demo Mode",
      countryCode: "PL",
      timeZone: null,
      providerKey: `gps:${latStr},${lonStr}`,
    },
  };
}
