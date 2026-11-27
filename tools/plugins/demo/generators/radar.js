// Generator osi czasu dla wszystkich 11 warstw WeatherMapLayer (offline przez demo.invalid).

const QUARTER_HOUR_SEC = 900;
const HOUR_SEC = 3600;
const PAST_QUARTERS = 8;
const FUTURE_QUARTERS = 27;
const OBS_ONLY_STEPS = 8;
const SNOW_FORECAST_HOURS = 48;

const OBS_ONLY_LAYERS = {
  WIND_GUST: true,
  TEMP_CHANGE: true,
  PRECIP_24H: true,
  SNOW_24H: true,
  ROAD_WEATHER: true,
};

const SUPPORTED_LAYERS = {
  PRECIPITATION: true,
  CLOUDS_AND_PRECIPITATION: true,
  TEMPERATURE: true,
  WIND: true,
  UV: true,
  WIND_GUST: true,
  TEMP_CHANGE: true,
  PRECIP_24H: true,
  SNOW_24H: true,
  SNOW_FORECAST: true,
  ROAD_WEATHER: true,
};

export function generateRadarTimeline(req) {
  const layer = String((req && req.layer) || "PRECIPITATION").trim().toUpperCase();
  if (!SUPPORTED_LAYERS[layer]) {
    return null;
  }

  const nowSec = Math.floor(host.nowEpochMs() / 1000);
  const anchorSec = Math.floor(nowSec / QUARTER_HOUR_SEC) * QUARTER_HOUR_SEC;
  const tag = layer.toLowerCase();

  if (layer === "SNOW_FORECAST") {
    const firstHourSec = (Math.floor(nowSec / HOUR_SEC) + 1) * HOUR_SEC;
    const runSec = firstHourSec - HOUR_SEC;
    const frames = [];
    for (let h = 0; h < SNOW_FORECAST_HOURS; h++) {
      const fts = firstHourSec + h * HOUR_SEC;
      frames.push({
        timestampEpochSec: fts,
        tileUrlTemplate: `https://demo.invalid/tiles/${tag}_fcst?ts=${runSec}&fts=${fts}&xyz={x}:{y}:{z}`,
        isForecast: true,
        maxZoom: 13,
      });
    }
    return { frames, initialFrameIndex: 0 };
  }

  if (OBS_ONLY_LAYERS[layer]) {
    const frames = [];
    for (let step = -(OBS_ONLY_STEPS - 1); step <= 0; step++) {
      const ts = anchorSec + step * QUARTER_HOUR_SEC;
      frames.push({
        timestampEpochSec: ts,
        tileUrlTemplate: `https://demo.invalid/tiles/${tag}_obs?ts=${ts}&xyz={x}:{y}:{z}`,
        isForecast: false,
        maxZoom: 13,
      });
    }
    return { frames, initialFrameIndex: frames.length - 1 };
  }

  const frames = [];
  for (let step = -PAST_QUARTERS; step <= FUTURE_QUARTERS; step++) {
    const ts = anchorSec + step * QUARTER_HOUR_SEC;
    const isForecast = step > 0;
    const url = isForecast
      ? `https://demo.invalid/tiles/${tag}_fcst?ts=${anchorSec}&fts=${ts}&xyz={x}:{y}:{z}`
      : `https://demo.invalid/tiles/${tag}_obs?ts=${ts}&xyz={x}:{y}:{z}`;
    frames.push({
      timestampEpochSec: ts,
      tileUrlTemplate: url,
      isForecast,
      maxZoom: isForecast && layer === "PRECIPITATION" ? 15 : 13,
    });
  }
  return { frames, initialFrameIndex: PAST_QUARTERS };
}
