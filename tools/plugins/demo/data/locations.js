// Katalog lokalizacji demonstracyjnych: miasta, duplikaty regionów, wzorniki scen nieba,
// wzorniki ostrzeżeń, wzorniki „Nadchodzące zmiany” oraz lokalizacja nieobsługiwana.

import { PROFILES, SAMPLE_ALERTS, TUSCANY_ALERTS } from "./profiles.js";

function poland(key, name, lat, lon, county, province, profileKey, overrides, extraTags) {
  const parts = [name];
  if (county) parts.push(county);
  parts.push(`województwo ${province}`, "Polska");
  return {
    id: `demo-${key}`,
    providerKey: key,
    name,
    latitude: lat,
    longitude: lon,
    address: parts.join(", "),
    adminDistrict: `województwo ${province}`,
    country: "Polska",
    countryCode: "PL",
    timeZone: "Europe/Warsaw",
    profileKey,
    profileOverrides: overrides || null,
    unsupported: false,
    tags: extraTags || [],
  };
}

let patternOffsetIndex = 0;

function patternLocation(key, namePl, nameEn, kindPl, kindEn, profileKey, overrides, extraTags) {
  patternOffsetIndex += 1;
  // Minimalne przesunięcie współrzędnych zapewnia unikalność także bez providerKey.
  const lat = Number((52.2297 + patternOffsetIndex * 0.0005).toFixed(4));
  const lon = Number((21.0122 + patternOffsetIndex * 0.0005).toFixed(4));
  return {
    id: `demo-${key}`,
    providerKey: key,
    name: namePl,
    nameEn,
    latitude: lat,
    longitude: lon,
    address: `${kindPl} · Warszawa, województwo mazowieckie, Polska`,
    addressEn: `${kindEn} · Warsaw, Masovian, Poland`,
    adminDistrict: "województwo mazowieckie",
    country: "Polska",
    countryCode: "PL",
    timeZone: "Europe/Warsaw",
    profileKey,
    profileOverrides: overrides || null,
    unsupported: false,
    tags: ["demo", "wzornik", "pattern", ...(extraTags || [])],
  };
}

function scenePair(key, labelPl, labelEn, baseKey, dayCond, nightCond, extraOverrides) {
  const baseOv = extraOverrides || {};
  return [
    patternLocation(
      `scene-${key}-day`,
      `${labelPl} — dzień`,
      `${labelEn} — day`,
      "Wzornik tła nieba",
      "Sky backdrop pattern",
      baseKey,
      {
        ...baseOv,
        dayCondition: dayCond,
        nightCondition: nightCond,
        conditionPl: labelPl,
        conditionEn: labelEn,
        fixedDayOrNight: "DAY",
      },
      ["niebo", "sky", "scena", "scene", "dzien", "day", key],
    ),
    patternLocation(
      `scene-${key}-night`,
      `${labelPl} — noc`,
      `${labelEn} — night`,
      "Wzornik tła nieba",
      "Sky backdrop pattern",
      baseKey,
      {
        ...baseOv,
        dayCondition: dayCond,
        nightCondition: nightCond,
        conditionPl: labelPl,
        conditionEn: labelEn,
        fixedDayOrNight: "NIGHT",
      },
      ["niebo", "sky", "scena", "scene", "noc", "night", key],
    ),
  ];
}

export const CATALOG_LOCATIONS = [
  // Największe polskie miasta — każde z odmiennym profilem pogodowym pokrywającym pełne GUI.
  poland("pl-warszawa", "Warszawa", 52.2297, 21.0122, null, "mazowieckie", "full_showcase", null, ["demo", "warsaw", "showcase", "pelny", "full"]),
  poland("pl-bialystok", "Białystok", 53.1325, 23.1688, null, "podlaskie", "drizzle", null, ["demo"]),
  poland("pl-wroclaw", "Wrocław", 51.1079, 17.0385, null, "dolnośląskie", "clear_day", { fixedDayOrNight: null, elevationMeters: 120 }, ["demo"]),
  poland("pl-poznan", "Poznań", 52.4064, 16.9252, null, "wielkopolskie", "cloudy", { elevationMeters: 85 }, ["demo"]),
  poland("pl-lodz", "Łódź", 51.7592, 19.4560, null, "łódzkie", "fog", { elevationMeters: 220 }, ["demo"]),
  poland("pl-szczecin", "Szczecin", 53.4285, 14.5528, null, "zachodniopomorskie", "rain", { elevationMeters: 25 }, ["demo"]),
  poland("pl-krakow", "Kraków", 50.0647, 19.9450, null, "małopolskie", "storm", { elevationMeters: 220, aqiKey: "poor" }, ["demo", "cracow"]),
  poland("pl-gdansk", "Gdańsk", 54.3520, 18.6466, null, "pomorskie", "snow", { elevationMeters: 25 }, ["demo"]),
  {
    id: "demo-ru-ojmiakon",
    providerKey: "ru-ojmiakon",
    name: "Ojmiakon",
    nameEn: "Oymyakon",
    latitude: 63.46,
    longitude: 142.79,
    address: "Ojmiakon, Jakucja, Rosja",
    addressEn: "Oymyakon, Yakutia, Russia",
    adminDistrict: "Jakucja",
    country: "Rosja",
    countryCode: "RU",
    timeZone: "Asia/Ust-Nera",
    profileKey: "frost",
    profileOverrides: null,
    unsupported: false,
    tags: ["demo", "mroz", "frost", "zima"],
  },
  {
    id: "demo-ru-wierchojansk",
    providerKey: "ru-wierchojansk",
    name: "Wierchojańsk",
    nameEn: "Verkhoyansk",
    latitude: 67.55,
    longitude: 133.39,
    address: "Wierchojańsk, Jakucja, Rosja",
    addressEn: "Verkhoyansk, Yakutia, Russia",
    adminDistrict: "Jakucja",
    country: "Rosja",
    countryCode: "RU",
    timeZone: "Asia/Vladivostok",
    profileKey: "snow",
    profileOverrides: { temperature: -28.0, dewPoint: -31.0 },
    unsupported: false,
    tags: ["demo", "snieg", "snow", "zima"],
  },
  {
    id: "demo-ae-al-ain",
    providerKey: "ae-al-ain",
    name: "Al Ain",
    nameEn: "Al Ain",
    latitude: 24.21,
    longitude: 55.76,
    address: "Al Ain, Abu Zabi, Zjednoczone Emiraty Arabskie",
    addressEn: "Al Ain, Abu Dhabi, United Arab Emirates",
    adminDistrict: "Abu Zabi",
    country: "Zjednoczone Emiraty Arabskie",
    countryCode: "AE",
    timeZone: "Asia/Dubai",
    profileKey: "desert",
    profileOverrides: null,
    unsupported: false,
    tags: ["demo", "pustynia", "upal", "aqi", "desert"],
  },
  {
    id: "demo-ar-san-antonio",
    providerKey: "ar-san-antonio",
    name: "San Antonio de los Cobres",
    nameEn: "San Antonio de los Cobres",
    latitude: -24.22,
    longitude: -66.32,
    address: "San Antonio de los Cobres, Salta, Argentyna",
    addressEn: "San Antonio de los Cobres, Salta, Argentina",
    adminDistrict: "Salta",
    country: "Argentyna",
    countryCode: "AR",
    timeZone: "America/Argentina/Salta",
    profileKey: "highland",
    profileOverrides: null,
    unsupported: false,
    tags: ["demo", "andy", "wiatr", "highland"],
  },

  // 14 wzorników tła nieba (7 scen × dzień i noc).
  ...scenePair("clear", "Bezchmurnie", "Clear", "clear_day", "CLEAR_DAY", "CLEAR_NIGHT", null),
  ...scenePair("partly", "Częściowe zachmurzenie", "Partly cloudy", "default", "PARTLY_CLOUDY_DAY", "PARTLY_CLOUDY_NIGHT", null),
  ...scenePair("cloudy", "Pochmurno", "Cloudy", "cloudy", "CLOUDY", "CLOUDY", null),
  ...scenePair("fog", "Mgła", "Fog", "fog", "FOG", "FOG", null),
  ...scenePair("rain", "Deszcz", "Rain", "rain", "RAIN", "RAIN", null),
  ...scenePair("snow", "Śnieg", "Snow", "snow", "SNOW", "SNOW", null),
  ...scenePair("storm", "Burza", "Thunderstorm", "storm", "THUNDERSTORM_DAY", "THUNDERSTORM_NIGHT", { alerts: [] }),

  // 5 wzorników ostrzeżeń (każdy stopień, 3 naraz w dzień i w nocy).
  patternLocation(
    "alert-yellow",
    "Ostrzeżenie — żółte",
    "Alert — yellow",
    "Wzornik ostrzeżeń",
    "Alert pattern",
    "cloudy",
    { alerts: [SAMPLE_ALERTS.yellowWind], fixedDayOrNight: "DAY" },
    ["alert", "ostrzezenie", "zolte", "yellow"],
  ),
  patternLocation(
    "alert-orange",
    "Ostrzeżenie — pomarańczowe",
    "Alert — orange",
    "Wzornik ostrzeżeń",
    "Alert pattern",
    "default",
    { alerts: [SAMPLE_ALERTS.orangeWind], fixedDayOrNight: "DAY" },
    ["alert", "ostrzezenie", "pomaranczowe", "orange"],
  ),
  patternLocation(
    "alert-red",
    "Ostrzeżenie — czerwone",
    "Alert — red",
    "Wzornik ostrzeżeń",
    "Alert pattern",
    "rain",
    { alerts: [SAMPLE_ALERTS.redRain], fixedDayOrNight: "DAY" },
    ["alert", "ostrzezenie", "czerwone", "red"],
  ),
  patternLocation(
    "alerts-three",
    "Trzy ostrzeżenia",
    "Three alerts",
    "Wzornik ostrzeżeń",
    "Alert pattern",
    "default",
    { alerts: TUSCANY_ALERTS, fixedDayOrNight: "DAY" },
    ["alert", "ostrzezenie", "trzy", "three"],
  ),
  patternLocation(
    "alerts-three-night",
    "Trzy ostrzeżenia — noc",
    "Three alerts — night",
    "Wzornik ostrzeżeń",
    "Alert pattern",
    "default",
    { alerts: TUSCANY_ALERTS, fixedDayOrNight: "NIGHT" },
    ["alert", "ostrzezenie", "trzy", "noc", "night"],
  ),

  // 10 wzorników „Nadchodzące zmiany” (każdy rodzaj trendu i kombinacja dwóch horyzontów).
  patternLocation("trend-cooling", "Zmiana — ochłodzenie (3 dni)", "Trend — cooling (3 days)", "Wzornik zmian", "Trend pattern", "default", { trend: "COOLING", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "ochlodzenie", "cooling"]),
  patternLocation("trend-cooling-week", "Zmiana — ochłodzenie (7 dni)", "Trend — cooling (7 days)", "Wzornik zmian", "Trend pattern", "default", { trend: "COOLING_WEEK", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "ochlodzenie", "cooling"]),
  patternLocation("trend-warming", "Zmiana — ocieplenie", "Trend — warming", "Wzornik zmian", "Trend pattern", "cloudy", { trend: "WARMING", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "ocieplenie", "warming"]),
  patternLocation("trend-rain", "Zmiana — ulewa", "Trend — heavy rain", "Wzornik zmian", "Trend pattern", "default", { trend: "HEAVY_RAIN", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "ulewa", "rain"]),
  patternLocation("trend-snow", "Zmiana — śnieg", "Trend — heavy snow", "Wzornik zmian", "Trend pattern", "cloudy", { trend: "HEAVY_SNOW", dailySnow: 0.0, fixedDayOrNight: "DAY" }, ["zmiana", "trend", "snieg", "snow"]),
  patternLocation("trend-freezing-rain", "Zmiana — marznący deszcz", "Trend — freezing rain", "Wzornik zmian", "Trend pattern", "cloudy", { trend: "FREEZING_RAIN", dailySnow: 0.0, fixedDayOrNight: "DAY" }, ["zmiana", "trend", "marznacy", "freezing"]),
  patternLocation("trend-storm", "Zmiana — burze", "Trend — thunderstorms", "Wzornik zmian", "Trend pattern", "default", { trend: "STORM", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "burze", "storm"]),
  patternLocation("trend-fog", "Zmiana — mgły", "Trend — fog", "Wzornik zmian", "Trend pattern", "cloudy", { trend: "FOG", dailySnow: 0.0, fixedDayOrNight: "DAY" }, ["zmiana", "trend", "mgly", "fog"]),
  patternLocation("trend-wind", "Zmiana — wiatr", "Trend — strong wind", "Wzornik zmian", "Trend pattern", "default", { trend: "STRONG_WIND", fixedDayOrNight: "DAY" }, ["zmiana", "trend", "wiatr", "wind"]),
  patternLocation("trend-several", "Zmiana — kilka naraz", "Trend — multiple changes", "Wzornik zmian", "Trend pattern", "cloudy", { trend: "SEVERAL", dailySnow: 0.0, fixedDayOrNight: "DAY" }, ["zmiana", "trend", "kilka", "multiple"]),

  // Lokalizacja celowo nieobsługiwana — testuje stan wyszarzonej, nieklikalnej karty „Brak danych”.
  {
    id: "demo-unsupported-south-pole",
    providerKey: "unsupported-south-pole",
    name: "Biegun Południowy (brak danych)",
    nameEn: "South Pole (no data)",
    latitude: -89.99,
    longitude: 0.0,
    address: "Biegun Południowy, Antarktyda · test LOCATION_NOT_SUPPORTED",
    addressEn: "South Pole, Antarctica · LOCATION_NOT_SUPPORTED test",
    adminDistrict: "Antarktyda",
    country: "Antarktyda",
    countryCode: "AQ",
    timeZone: "UTC",
    profileKey: "frost",
    profileOverrides: null,
    unsupported: true,
    tags: ["demo", "brak", "nodata", "unsupported", "disabled", "antarktyda", "antarctica", "biegun"],
  },
];

const BY_PROVIDER_KEY = {};
const BY_ID = {};
for (let i = 0; i < CATALOG_LOCATIONS.length; i++) {
  const item = CATALOG_LOCATIONS[i];
  BY_PROVIDER_KEY[item.providerKey] = item;
  BY_ID[item.id] = item;
}

export function haversineKm(lat1, lon1, lat2, lon2) {
  const toRad = Math.PI / 180;
  const dLat = (lat2 - lat1) * toRad;
  const dLon = (lon2 - lon1) * toRad;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(lat1 * toRad) * Math.cos(lat2 * toRad) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return 2 * 6371.0 * Math.asin(Math.sqrt(Math.min(1, Math.max(0, a))));
}

/** Rozpoznaje wpis katalogu po providerKey, id albo najbliższych współrzędnych (<= 50 km). */
export function findCatalogLocation(reqLocation) {
  if (!reqLocation) return null;
  if (reqLocation.providerKey && BY_PROVIDER_KEY[reqLocation.providerKey]) {
    return BY_PROVIDER_KEY[reqLocation.providerKey];
  }
  if (reqLocation.id && BY_ID[reqLocation.id]) {
    return BY_ID[reqLocation.id];
  }
  const lat = Number(reqLocation.latitude);
  const lon = Number(reqLocation.longitude);
  if (!Number.isFinite(lat) || !Number.isFinite(lon)) return null;

  let best = null;
  let bestDist = Infinity;
  // Wyszukujemy tylko wśród realnych miast i bieguna (pomijamy wzorniki skupione wokół Warszawy).
  for (let i = 0; i < CATALOG_LOCATIONS.length; i++) {
    const loc = CATALOG_LOCATIONS[i];
    if (loc.providerKey.startsWith("scene-") || loc.providerKey.startsWith("alert") || loc.providerKey.startsWith("trend-")) {
      continue;
    }
    const d = haversineKm(lat, lon, loc.latitude, loc.longitude);
    if (d < bestDist) {
      bestDist = d;
      best = loc;
    }
  }
  return bestDist <= 50.0 ? best : null;
}

export function resolveProfileForLocation(catalogEntry, scenarioPreset) {
  if (scenarioPreset && scenarioPreset !== "auto") {
    const forcedKey = scenarioPreset === "heatwave" ? "desert" : scenarioPreset;
    if (PROFILES[forcedKey]) {
      return { ...PROFILES[forcedKey] };
    }
  }
  if (catalogEntry) {
    const base = PROFILES[catalogEntry.profileKey] || PROFILES.full_showcase;
    return catalogEntry.profileOverrides ? { ...base, ...catalogEntry.profileOverrides } : { ...base };
  }
  // Dla dowolnej nieznanej lokalizacji (np. z innego backendu) serwujemy pełny profil pokazowy.
  return { ...PROFILES.full_showcase };
}

export function isInsidePoland(lat, lon) {
  return Number.isFinite(lat) && Number.isFinite(lon) && lat >= 49.0 && lat <= 54.9 && lon >= 14.1 && lon <= 24.2;
}
