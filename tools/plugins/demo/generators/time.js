// Obsługa stref czasowych i formatowanie ISO-8601 bez zależności od Intl (QuickJS).

const FIXED_ZONE_OFFSETS_MIN = {
  "Asia/Ust-Nera": 600,
  "Asia/Vladivostok": 600,
  "Asia/Dubai": 240,
  "America/Argentina/Salta": -180,
  "Asia/Tokyo": 540,
  "UTC": 0,
};

const EU_CET_ZONES = {
  "Europe/Warsaw": true,
  "Europe/Berlin": true,
  "Europe/Prague": true,
  "Europe/Rome": true,
  "Europe/Paris": true,
};

function lastSundayUtcMs(year, monthIndex) {
  const d = new Date(Date.UTC(year, monthIndex + 1, 0, 1, 0, 0));
  return Date.UTC(year, monthIndex, d.getUTCDate() - d.getUTCDay(), 1, 0, 0);
}

function euCentralOffsetMinutes(epochMs) {
  const year = new Date(epochMs).getUTCFullYear();
  const dstStart = lastSundayUtcMs(year, 2); // ostatnia niedziela marca 01:00 UTC
  const dstEnd = lastSundayUtcMs(year, 9);   // ostatnia niedziela października 01:00 UTC
  return epochMs >= dstStart && epochMs < dstEnd ? 120 : 60;
}

export function resolveOffsetMinutes(timeZone, lat, lon, epochMs) {
  if (timeZone) {
    if (EU_CET_ZONES[timeZone]) {
      return euCentralOffsetMinutes(epochMs);
    }
    if (Object.prototype.hasOwnProperty.call(FIXED_ZONE_OFFSETS_MIN, timeZone)) {
      return FIXED_ZONE_OFFSETS_MIN[timeZone];
    }
  }
  if (Number.isFinite(lat) && Number.isFinite(lon) && lat >= 47 && lat <= 56 && lon >= 13 && lon <= 25) {
    return euCentralOffsetMinutes(epochMs);
  }
  if (Number.isFinite(lon)) {
    return Math.round(lon / 15) * 60;
  }
  return euCentralOffsetMinutes(epochMs);
}

function pad2(n) {
  return n < 10 ? "0" + n : String(n);
}

export function formatOffset(offsetMinutes) {
  const sign = offsetMinutes >= 0 ? "+" : "-";
  const abs = Math.abs(Math.round(offsetMinutes));
  const h = Math.floor(abs / 60);
  const m = abs % 60;
  return `${sign}${pad2(h)}:${pad2(m)}`;
}

/** Zwraca składowe czasu lokalnego dla chwili epochMs i przesunięcia offsetMinutes. */
export function localParts(epochMs, offsetMinutes) {
  const shifted = new Date(epochMs + offsetMinutes * 60000);
  return {
    year: shifted.getUTCFullYear(),
    month: shifted.getUTCMonth() + 1,
    day: shifted.getUTCDate(),
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
    second: shifted.getUTCSeconds(),
  };
}

/** Formatuje chwilę epochMs jako OffsetDateTime ISO-8601 w lokalnym przesunięciu. */
export function formatOffsetDateTime(epochMs, offsetMinutes) {
  const p = localParts(epochMs, offsetMinutes);
  return (
    `${p.year}-${pad2(p.month)}-${pad2(p.day)}` +
    `T${pad2(p.hour)}:${pad2(p.minute)}:${pad2(p.second)}` +
    formatOffset(offsetMinutes)
  );
}

/** Formatuje datę kalendarzową YYYY-MM-DD w lokalnym przesunięciu. */
export function formatLocalDate(epochMs, offsetMinutes) {
  const p = localParts(epochMs, offsetMinutes);
  return `${p.year}-${pad2(p.month)}-${pad2(p.day)}`;
}

/** Zwraca epochMs północy lokalnej (00:00:00) dla dnia przesuniętego o dayOffset od epochMs. */
export function localMidnightEpochMs(epochMs, offsetMinutes, dayOffset) {
  const p = localParts(epochMs, offsetMinutes);
  const localZeroUtc = Date.UTC(p.year, p.month - 1, p.day + dayOffset, 0, 0, 0);
  return localZeroUtc - offsetMinutes * 60000;
}

/** Najbliższa pełna godzina ściśle po epochMs. */
export function nextFullHourEpochMs(epochMs) {
  const hourMs = 3600000;
  return (Math.floor(epochMs / hourMs) + 1) * hourMs;
}

/** Najbliższy pełny kwadrans ściśle po epochMs. */
export function nextQuarterEpochMs(epochMs) {
  const quarterMs = 900000;
  return (Math.floor(epochMs / quarterMs) + 1) * quarterMs;
}
