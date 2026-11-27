// Generator kompletnego ForecastPayloadDto pokrywającego 100% pól modelu domenowego i GUI.

import { DEFAULT_TTL_SECONDS } from "../config.js";
import {
  ALERT_DISCLAIMER_EN,
  ALERT_DISCLAIMER_PL,
  ALL_LEVEL_ALERTS,
  SAMPLE_ALERTS,
  buildAirQualityDto,
  buildSynopticCommentary,
  isPolish,
  pickLang,
  uvDescription,
} from "../data/profiles.js";
import {
  formatLocalDate,
  formatOffsetDateTime,
  localMidnightEpochMs,
  localParts,
  nextFullHourEpochMs,
  nextQuarterEpochMs,
  resolveOffsetMinutes,
} from "./time.js";

const DAYS_COUNT = 15;
const QUARTERS_COUNT = 28;
const MAX_HOURS = 360;
const HOUR_MS = 3600000;
const MINUTE_MS = 60000;
const QUARTER_MS = 900000;
const TWILIGHT_MINUTES = 32;

function round1(value) {
  return Math.round(value * 10) / 10;
}

function round2(value) {
  return Math.round(value * 100) / 100;
}

function clamp(value, min, max) {
  return Math.max(min, Math.min(max, value));
}

function computeSurfacePressure(seaLevelHpa, elevationMeters) {
  const h = Math.max(25, Number(elevationMeters) || 110);
  const ratio = Math.pow(1 - (0.0065 * h) / 288.15, 5.255);
  return round1(seaLevelHpa * ratio);
}

function diurnalPhase(hour, minute) {
  return ((hour + minute / 60 - 9) / 24) * 2 * Math.PI;
}

function temperatureAt(epochMs, offsetMinutes, profile) {
  const p = localParts(epochMs, offsetMinutes);
  const phase = diurnalPhase(p.hour, p.minute);
  return Math.round(profile.temperature + profile.swing * Math.sin(phase));
}

function groundTempsAt(airTemp, hour, minute, profile, includeGround) {
  if (!includeGround) {
    return {
      groundTemperature: null,
      groundTemperatureMin: null,
      groundTemperatureMax: null,
    };
  }
  const phase = diurnalPhase(hour, minute);
  const dayFactor = (Math.sin(phase) + 1) / 2;
  const offset = profile.groundOffsetNight * (1 - dayFactor) + profile.groundOffsetDay * dayFactor;
  const avg = round1(airTemp + offset);
  const min = round1(avg - (1.4 + 0.8 * (1 - dayFactor)));
  const max = round1(avg + (1.2 + 1.8 * dayFactor));
  return {
    groundTemperature: avg,
    groundTemperatureMin: min,
    groundTemperatureMax: max,
  };
}

function isDayHour(hour) {
  return hour >= 6 && hour <= 17;
}

function resolveSunAndTwilight(nowMs, offsetMinutes, dayIndex, lat) {
  const midnightMs = localMidnightEpochMs(nowMs, offsetMinutes, dayIndex);
  // Delikatna zmienność wschodu/zachodu dzień po dniu oraz dla półkuli południowej.
  const southShiftMin = Number.isFinite(lat) && lat < 0 ? 15 : 0;
  const sunriseMinutes = 6 * 60 + 28 + southShiftMin + (dayIndex % 4);
  const sunsetMinutes = 18 * 60 + 12 - southShiftMin - (dayIndex % 4);
  const sunriseMs = midnightMs + sunriseMinutes * MINUTE_MS;
  const sunsetMs = midnightMs + sunsetMinutes * MINUTE_MS;
  const solarNoonMs = Math.round((sunriseMs + sunsetMs) / 2);
  const dawnMs = sunriseMs - TWILIGHT_MINUTES * MINUTE_MS;
  const duskMs = sunsetMs + TWILIGHT_MINUTES * MINUTE_MS;

  return {
    sun: {
      sunrise: formatOffsetDateTime(sunriseMs, offsetMinutes),
      sunset: formatOffsetDateTime(sunsetMs, offsetMinutes),
    },
    twilight: {
      date: formatLocalDate(midnightMs, offsetMinutes),
      dawn: formatOffsetDateTime(dawnMs, offsetMinutes),
      dusk: formatOffsetDateTime(duskMs, offsetMinutes),
      solarNoon: formatOffsetDateTime(solarNoonMs, offsetMinutes),
    },
  };
}

const MOON_PHASES = [
  { code: "N", pl: "Nów", en: "New Moon" },
  { code: "WXC", pl: "Księżyc w kształcie sierpu", en: "Waxing Crescent" },
  { code: "FQ", pl: "Pierwsza kwadra", en: "First Quarter" },
  { code: "WXG", pl: "Księżyc przybywający garbaty", en: "Waxing Gibbous" },
  { code: "F", pl: "Pełnia", en: "Full Moon" },
  { code: "WNG", pl: "Księżyc ubywający garbaty", en: "Waning Gibbous" },
  { code: "LQ", pl: "Ostatnia kwadra", en: "Last Quarter" },
  { code: "WNC", pl: "Księżyc ubywający sierp", en: "Waning Crescent" },
];

function buildMoon(nowMs, offsetMinutes, dayIndex, languageTag) {
  const midnightMs = localMidnightEpochMs(nowMs, offsetMinutes, dayIndex);
  const phaseDay = (4 + dayIndex) % 29;
  const bucket = Math.floor((phaseDay / 29) * MOON_PHASES.length) % MOON_PHASES.length;
  const spec = MOON_PHASES[bucket];
  const riseMin = (10 * 60 + 40 + dayIndex * 46) % (24 * 60);
  const setMin = (19 * 60 + 25 + dayIndex * 46) % (24 * 60);
  return {
    moonrise: formatOffsetDateTime(midnightMs + riseMin * MINUTE_MS, offsetMinutes),
    moonset: formatOffsetDateTime(midnightMs + setMin * MINUTE_MS, offsetMinutes),
    phase: pickLang(languageTag, spec.pl, spec.en),
    phaseCode: spec.code,
    phaseDay,
  };
}

// --- Modyfikatory trendów zgodne z ForecastTrends.kt ---

function trendTempShift(trend, dayIndex) {
  if (trend === "COOLING" && dayIndex >= 2) return -9.0;
  if ((trend === "COOLING_WEEK" || trend === "SEVERAL") && dayIndex >= 5) return -10.0;
  if (trend === "WARMING" && dayIndex >= 3) return 9.0;
  return 0.0;
}

function trendRain(trend, dayIndex) {
  if (trend === "HEAVY_RAIN" && dayIndex === 2) return 24.0;
  if (trend === "HEAVY_SNOW" && dayIndex === 1) return 12.0;
  if (trend === "SEVERAL" && dayIndex === 3) return 10.0;
  return null;
}

function trendSnow(trend, dayIndex) {
  if (trend === "HEAVY_SNOW" && dayIndex === 1) return 12.0;
  if (trend === "SEVERAL" && dayIndex === 3) return 10.0;
  return null;
}

function trendPrecipChance(trend, dayIndex) {
  if (trend === "HEAVY_RAIN" && dayIndex === 2) return 85;
  if (trend === "HEAVY_SNOW" && dayIndex === 1) return 85;
  if (trend === "FREEZING_RAIN" && dayIndex === 2) return 80;
  if (trend === "STORM" && dayIndex === 2) return 80;
  if (trend === "SEVERAL" && dayIndex === 3) return 85;
  return null;
}

function trendConditionKind(trend, dayIndex) {
  if (trend === "FREEZING_RAIN" && dayIndex === 2) return "FREEZING_RAIN";
  if (trend === "STORM" && dayIndex === 2) return "THUNDERSTORM";
  if (trend === "FOG" && dayIndex === 2) return "FOG";
  return null;
}

function trendThunderIndex(trend, dayIndex) {
  if (trend === "STORM" && dayIndex === 2) return 2;
  return null;
}

function trendVisibility(trend, dayIndex) {
  if (trend === "FOG" && dayIndex === 2) return 0.4;
  return null;
}

function trendWindSpeed(trend, dayIndex) {
  if ((trend === "STRONG_WIND" || trend === "SEVERAL") && dayIndex === 2) return 52.0;
  return null;
}

function trendWindGust(trend, dayIndex) {
  if (trend === "STRONG_WIND" && dayIndex === 2) return 82.0;
  if (trend === "SEVERAL" && dayIndex === 2) return 76.0;
  return null;
}

function buildWind(profile, speed, gust, languageTag) {
  const cardinal = pickLang(languageTag, profile.windCardinalPl, profile.windCardinalEn);
  const roundedSpeed = Math.round(speed);
  const phrase = isPolish(languageTag)
    ? `Wiatr ${cardinal} ${roundedSpeed} km/godz.`
    : `${cardinal} wind at ${roundedSpeed} km/h.`;
  return {
    speed: round1(speed),
    gust: gust !== null && gust !== undefined ? round1(gust) : null,
    directionCardinal: cardinal,
    directionDegrees: profile.windDegrees,
    phrase,
  };
}

function resolveAlerts(profile, alertMode, nowMs, offsetMinutes, languageTag) {
  let sourceList = [];
  if (alertMode === "none") {
    sourceList = [];
  } else if (alertMode === "single_yellow") {
    sourceList = [SAMPLE_ALERTS.yellowWind];
  } else if (alertMode === "all_levels") {
    sourceList = ALL_LEVEL_ALERTS;
  } else {
    sourceList = profile.alerts || [];
  }

  const baseHourMs = Math.floor(nowMs / HOUR_MS) * HOUR_MS;
  const disclaimer = pickLang(languageTag, ALERT_DISCLAIMER_PL, ALERT_DISCLAIMER_EN);
  return sourceList.map((item, idx) => ({
    id: `demo-alert-${item.key}-${idx}`,
    title: pickLang(languageTag, item.titlePl, item.titleEn),
    severity: item.severity,
    start: formatOffsetDateTime(baseHourMs + item.startHours * HOUR_MS, offsetMinutes),
    end: formatOffsetDateTime(baseHourMs + item.endHours * HOUR_MS, offsetMinutes),
    issuer: item.issuer,
    source: item.source,
    area: pickLang(languageTag, item.areaPl, item.areaEn),
    texts: item.texts,
    disclaimer,
  }));
}

function buildCurrent(nowMs, offsetMinutes, lat, profile, cfg, languageTag) {
  const p = localParts(nowMs, offsetMinutes);
  const day = profile.fixedDayOrNight ? profile.fixedDayOrNight === "DAY" : isDayHour(p.hour);
  const temp = temperatureAt(nowMs, offsetMinutes, profile);
  const feelsLike = round1(temp - (profile.windSpeed >= 15 ? 2.5 : profile.windSpeed >= 8 ? 1.0 : 0.0));
  const condText = pickLang(languageTag, profile.conditionPl, profile.conditionEn);
  const uv = day ? profile.uvMax : 0;
  const sunData = resolveSunAndTwilight(nowMs, offsetMinutes, 0, lat);
  const ground = groundTempsAt(temp, p.hour, p.minute, profile, cfg.includeGroundTemperature);
  const surfacePressure = cfg.includeSurfacePressure
    ? computeSurfacePressure(profile.pressure, profile.elevationMeters)
    : null;
  const precip1h = profile.dailyRain > 0 ? round1(Math.min(profile.dailyRain, profile.dailyRain / 6)) : 0.0;
  const precip6h = profile.dailyRain > 0 ? round1(Math.min(profile.dailyRain, profile.dailyRain * 0.5)) : 0.0;
  const snow1h = profile.dailySnow > 0 ? round1(Math.min(profile.dailySnow, profile.dailySnow / 6)) : 0.0;
  const snow6h = profile.dailySnow > 0 ? round1(Math.min(profile.dailySnow, profile.dailySnow * 0.5)) : 0.0;

  return {
    observedAt: formatOffsetDateTime(nowMs, offsetMinutes),
    temperature: temp,
    feelsLike,
    condition: condText,
    conditionKind: day ? profile.dayCondition : profile.nightCondition,
    dayOrNight: day ? "DAY" : "NIGHT",
    cloudCover: profile.cloudCover,
    cloudCoverPhrase: condText,
    cloudCeiling: profile.cloudCeiling,
    humidity: profile.humidity,
    dewPoint: profile.dewPoint,
    pressure: profile.pressure,
    pressureAltimeter: profile.pressure,
    pressureTrend: pickLang(languageTag, profile.pressureTrendPl, profile.pressureTrendEn),
    pressureChange: profile.pressureChange,
    visibility: profile.visibility,
    uvIndex: uv,
    uvDescription: uvDescription(uv, languageTag),
    wind: buildWind(profile, profile.windSpeed, profile.windGust, languageTag),
    precip: {
      last1h: precip1h,
      last6h: precip6h,
      last24h: round1(profile.dailyRain),
    },
    snow: {
      last1h: snow1h,
      last6h: snow6h,
      last24h: round1(profile.dailySnow),
    },
    temperature24h: {
      max: round1(profile.temperature + profile.swing),
      min: round1(profile.temperature - profile.swing),
      change: 1.2,
      maxSince7am: round1(profile.temperature + profile.swing - 0.5),
    },
    heatIndex: temp >= 26 ? round1(temp + 1.5) : temp,
    windChill: temp <= 10 ? feelsLike : temp,
    qualifier: pickLang(languageTag, profile.qualifierPl, profile.qualifierEn),
    sun: sunData.sun,
    surfacePressure,
    groundTemperature: ground.groundTemperature,
    groundTemperatureMin: ground.groundTemperatureMin,
    groundTemperatureMax: ground.groundTemperatureMax,
  };
}

function buildDayPart(name, dayOrNight, temp, profile, wind, overrides, languageTag) {
  const isDay = dayOrNight === "DAY";
  const condText = pickLang(languageTag, profile.conditionPl, profile.conditionEn);
  const condKind = overrides.conditionKind || (isDay ? profile.dayCondition : profile.nightCondition);
  const uv = isDay ? profile.uvMax : 0;
  const thunderIdx = overrides.thunderIndex !== null && overrides.thunderIndex !== undefined
    ? overrides.thunderIndex
    : profile.thunderIndex;
  const thunderCat = thunderIdx >= 2
    ? pickLang(languageTag, "Burze spodziewane", "Thunderstorms expected")
    : pickLang(languageTag, profile.thunderCategoryPl, profile.thunderCategoryEn);
  const rain = overrides.rain !== null && overrides.rain !== undefined ? overrides.rain : profile.dailyRain;
  const snow = overrides.snow !== null && overrides.snow !== undefined ? overrides.snow : profile.dailySnow;
  const snowRange = snow >= 5
    ? (isPolish(languageTag) ? "5–12 cm" : "5–12 cm")
    : (snow > 0 ? "1–3 cm" : "");
  const narrative = isPolish(languageTag)
    ? `${condText}. Temperatura ok. ${Math.round(temp)} °C. ${wind.phrase}`
    : `${condText}. Temperature around ${Math.round(temp)} °C. ${wind.phrase}`;

  return {
    name,
    dayOrNight,
    temperature: round1(temp),
    condition: condText,
    conditionKind: condKind,
    narrative,
    precipChance: overrides.precipChance !== null && overrides.precipChance !== undefined
      ? overrides.precipChance
      : profile.precipChance,
    precipType: snow > 0 ? "snow" : profile.precipType,
    precipAmount: round1(rain),
    snowAmount: round1(snow),
    snowRange,
    humidity: isDay ? profile.humidity : clamp(profile.humidity + 8, 5, 100),
    uvIndex: uv,
    uvDescription: uvDescription(uv, languageTag),
    cloudCover: profile.cloudCover,
    thunderCategory: thunderCat,
    qualifier: pickLang(languageTag, profile.qualifierPl, profile.qualifierEn),
    wind,
    heatIndex: temp >= 26 ? round1(temp + 1.5) : round1(temp),
    windChill: round1(temp - (wind.speed >= 15 ? 2.5 : 1.0)),
    thunderIndex: thunderIdx,
  };
}

function buildDay(nowMs, offsetMinutes, lat, dayIndex, profile, languageTag) {
  const sunAndTwilight = resolveSunAndTwilight(nowMs, offsetMinutes, dayIndex, lat);
  const drift = (dayIndex % 5) - 1.0;
  const shift = trendTempShift(profile.trend, dayIndex);
  const max = round1(profile.temperature + profile.swing + drift + shift);
  const min = round1(profile.temperature - profile.swing + drift * 0.5 + shift);

  const tSpeed = trendWindSpeed(profile.trend, dayIndex);
  const tGust = trendWindGust(profile.trend, dayIndex);
  const windSpeed = tSpeed !== null ? tSpeed : profile.windSpeed + (dayIndex % 4);
  const windGust = tGust !== null ? tGust : profile.windGust;
  const partWind = buildWind(profile, windSpeed, windGust, languageTag);

  const tChance = trendPrecipChance(profile.trend, dayIndex);
  const tCond = trendConditionKind(profile.trend, dayIndex);
  const tThunder = trendThunderIndex(profile.trend, dayIndex);
  const tRain = trendRain(profile.trend, dayIndex);
  const tSnow = trendSnow(profile.trend, dayIndex);

  const rainAmount = tRain !== null
    ? tRain
    : (dayIndex % 3 === 1 && profile.precipChance > 0
      ? round1(profile.dailyRain + 1.4)
      : round1(profile.dailyRain));
  const snowAmount = tSnow !== null ? tSnow : round1(profile.dailySnow);
  const precipChance = tChance !== null ? tChance : ((profile.precipChance + dayIndex * 5) % 95);
  const condText = pickLang(languageTag, profile.conditionPl, profile.conditionEn);
  const effectiveCondKind = tCond || profile.dayCondition;

  const dayLabel = isPolish(languageTag)
    ? (dayIndex === 0 ? "Dzisiaj" : `Dzień ${dayIndex + 1}`)
    : (dayIndex === 0 ? "Today" : `Day ${dayIndex + 1}`);
  const nightLabel = isPolish(languageTag)
    ? (dayIndex === 0 ? "Dziś w nocy" : `Noc ${dayIndex + 1}`)
    : (dayIndex === 0 ? "Tonight" : `Night ${dayIndex + 1}`);
  const narrative = isPolish(languageTag)
    ? `${condText}. Maks. temp. ${Math.round(max)} °C, min. temp. ${Math.round(min)} °C.`
    : `${condText}. High ${Math.round(max)} °C, low ${Math.round(min)} °C.`;

  const partOverrides = {
    conditionKind: tCond,
    precipChance,
    thunderIndex: tThunder,
    rain: rainAmount,
    snow: snowAmount,
  };

  return {
    date: sunAndTwilight.twilight.date,
    tempMax: max,
    tempMin: min,
    calendarDayTempMax: max,
    calendarDayTempMin: min,
    precipChance,
    precipAmount: rainAmount,
    snowAmount,
    wind: partWind,
    narrative,
    sun: sunAndTwilight.sun,
    moon: buildMoon(nowMs, offsetMinutes, dayIndex, languageTag),
    day: buildDayPart(dayLabel, "DAY", max, profile, partWind, partOverrides, languageTag),
    night: buildDayPart(nightLabel, "NIGHT", min, profile, partWind, partOverrides, languageTag),
    conditionKind: effectiveCondKind,
    conditionText: condText,
    uvIndex: profile.uvMax,
    humidity: profile.humidity,
  };
}

function buildTimeEntry(
  entryEpochMs,
  todayMidnightMs,
  offsetMinutes,
  profile,
  cfg,
  languageTag,
  granularity,
  detailSource,
) {
  const p = localParts(entryEpochMs, offsetMinutes);
  const dayIndex = Math.max(0, Math.floor((entryEpochMs - todayMidnightMs) / (24 * HOUR_MS)));
  const isDay = isDayHour(p.hour);
  const shift = trendTempShift(profile.trend, dayIndex);
  const temp = round1(temperatureAt(entryEpochMs, offsetMinutes, profile) + shift);
  const wave = Math.sin(((p.hour + p.minute / 60 - 3) / 24) * 2 * Math.PI);

  const tSpeed = trendWindSpeed(profile.trend, dayIndex);
  const tGust = trendWindGust(profile.trend, dayIndex);
  const speed = tSpeed !== null ? tSpeed : Math.max(0, Math.round(profile.windSpeed + 4 * wave));
  const gust = tGust !== null
    ? tGust
    : (profile.windGust !== null && profile.windGust !== undefined
      ? Math.max(speed + 10, Math.round(profile.windGust + 5 * wave))
      : (speed >= 24 ? speed + 12 : null));

  const tChance = trendPrecipChance(profile.trend, dayIndex);
  const chance = tChance !== null ? tChance : clamp(Math.round(profile.precipChance + 15 * wave), 0, 100);
  const uv = isDay ? Math.max(0, Math.round(profile.uvMax * Math.sin(((p.hour - 6) / 12) * Math.PI))) : 0;
  const pressure = round1(profile.pressure + 2.2 * wave);
  const surfacePressure = cfg.includeSurfacePressure
    ? computeSurfacePressure(pressure, profile.elevationMeters)
    : null;
  const ground = groundTempsAt(temp, p.hour, p.minute, profile, cfg.includeGroundTemperature);

  const isSnow = profile.precipType === "snow" || trendSnow(profile.trend, dayIndex) !== null;
  const precipAmount = chance >= 45 ? round1(0.4 + Math.max(0, wave) * 0.8) : 0.0;
  const snowAmount = isSnow && chance >= 30 ? round1(0.2 + Math.max(0, wave) * 0.4) : 0.0;
  const isQuarter = granularity === "QUARTER";
  const tCond = trendConditionKind(profile.trend, dayIndex);
  const tVis = trendVisibility(profile.trend, dayIndex);

  return {
    time: formatOffsetDateTime(entryEpochMs, offsetMinutes),
    granularity,
    detailSource,
    dayOrNight: isDay ? "DAY" : "NIGHT",
    temperature: temp,
    feelsLike: round1(temp - (speed >= 15 ? 2.5 : speed >= 8 ? 1.0 : 0.0)),
    condition: pickLang(languageTag, profile.conditionPl, profile.conditionEn),
    conditionKind: tCond || (isDay ? profile.dayCondition : profile.nightCondition),
    precipChance: chance,
    precipType: isSnow ? "snow" : profile.precipType,
    precipAmount,
    precipRate: isQuarter ? round2(precipAmount * 1.2) : null,
    snowAmount,
    snowRate: isQuarter ? round2(snowAmount * 1.2) : null,
    humidity: clamp(Math.round(profile.humidity - 6 * wave), 5, 100),
    dewPoint: round1(profile.dewPoint + shift * 0.6),
    cloudCover: clamp(Math.round(profile.cloudCover + 10 * wave), 0, 100),
    pressure,
    uvIndex: uv,
    uvDescription: uvDescription(uv, languageTag),
    visibility: tVis !== null ? tVis : round1(Math.max(0.4, profile.visibility - 1.5 * Math.max(0, wave))),
    wind: buildWind(profile, speed, gust, languageTag),
    surfacePressure,
    groundTemperature: ground.groundTemperature,
    groundTemperatureMin: ground.groundTemperatureMin,
    groundTemperatureMax: ground.groundTemperatureMax,
  };
}

export function generateForecast(req, locationEntry, profile, cfg) {
  const nowMs = Math.floor(host.nowEpochMs() / 1000) * 1000;
  const languageTag = req.languageTag || "pl-PL";
  const reqLoc = req.location || {};
  const lat = Number(reqLoc.latitude);
  const lon = Number(reqLoc.longitude);
  const timeZone = (locationEntry && locationEntry.timeZone) || reqLoc.timeZone || null;
  const offsetMinutes = resolveOffsetMinutes(timeZone, lat, lon, nowMs);
  const locationName = (reqLoc.name && String(reqLoc.name).trim()) ||
    (locationEntry && locationEntry.name) ||
    "Demo";

  const isSummary = String(req.scope || "FULL").toUpperCase() === "SUMMARY";
  const current = buildCurrent(nowMs, offsetMinutes, lat, profile, cfg, languageTag);
  const days = [];
  for (let i = 0; i < DAYS_COUNT; i++) {
    days.push(buildDay(nowMs, offsetMinutes, lat, i, profile, languageTag));
  }
  const alerts = resolveAlerts(profile, cfg.alertMode, nowMs, offsetMinutes, languageTag);

  const publishedBaseMs = localMidnightEpochMs(nowMs, offsetMinutes, 0) + 7 * HOUR_MS + 30 * MINUTE_MS;
  const synopticCommentary = cfg.includeSynopticCommentary
    ? buildSynopticCommentary(
      locationName,
      formatOffsetDateTime(publishedBaseMs, offsetMinutes),
      languageTag,
      cfg.commentaryTag,
    )
    : null;

  if (isSummary) {
    return {
      ttlSeconds: DEFAULT_TTL_SECONDS,
      fetchedParts: ["OBSERVATIONS", "DAILY", "ALERTS"],
      current,
      days,
      hours: [],
      quarters: [],
      airQuality: null,
      twilights: [],
      alerts,
      synopticCommentary,
    };
  }

  const todayMidnightMs = localMidnightEpochMs(nowMs, offsetMinutes, 0);
  const hoursCount = clamp(Number(req.hourlyRangeHours) || MAX_HOURS, 6, MAX_HOURS);
  const firstHourMs = nextFullHourEpochMs(nowMs);
  const hours = [];
  for (let h = 0; h < hoursCount; h++) {
    hours.push(
      buildTimeEntry(
        firstHourMs + h * HOUR_MS,
        todayMidnightMs,
        offsetMinutes,
        profile,
        cfg,
        languageTag,
        "HOUR",
        "SELF",
      ),
    );
  }

  const quarters = [];
  const wantQuarters = req.includeQuarters !== false && cfg.includeQuarters;
  if (wantQuarters) {
    const firstQuarterMs = nextQuarterEpochMs(nowMs);
    for (let q = 0; q < QUARTERS_COUNT; q++) {
      quarters.push(
        buildTimeEntry(
          firstQuarterMs + q * QUARTER_MS,
          todayMidnightMs,
          offsetMinutes,
          profile,
          cfg,
          languageTag,
          "QUARTER",
          q === 0 ? "NEAREST_HOUR" : "HOUR",
        ),
      );
    }
  }

  const twilights = [];
  for (let i = 0; i < DAYS_COUNT; i++) {
    twilights.push(resolveSunAndTwilight(nowMs, offsetMinutes, i, lat).twilight);
  }

  const airQuality = buildAirQualityDto(profile.aqiKey, cfg.aqiScale, languageTag);
  const fetchedParts = [
    "OBSERVATIONS",
    "DAILY",
    "HOURLY",
    "AIR_QUALITY",
    "ASTRONOMY",
    "ALERTS",
  ];
  if (quarters.length > 0) {
    fetchedParts.push("QUARTER_HOURLY");
  }

  return {
    ttlSeconds: DEFAULT_TTL_SECONDS,
    fetchedParts,
    current,
    days,
    hours,
    quarters,
    airQuality,
    twilights,
    alerts,
    synopticCommentary,
  };
}
