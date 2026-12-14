"use strict";
var __defProp = Object.defineProperty;
var __defProps = Object.defineProperties;
var __getOwnPropDescs = Object.getOwnPropertyDescriptors;
var __getOwnPropSymbols = Object.getOwnPropertySymbols;
var __hasOwnProp = Object.prototype.hasOwnProperty;
var __propIsEnum = Object.prototype.propertyIsEnumerable;
var __defNormalProp = (obj, key, value) => key in obj ? __defProp(obj, key, { enumerable: true, configurable: true, writable: true, value }) : obj[key] = value;
var __spreadValues = (a, b) => {
  for (var prop in b || (b = {}))
    if (__hasOwnProp.call(b, prop))
      __defNormalProp(a, prop, b[prop]);
  if (__getOwnPropSymbols)
    for (var prop of __getOwnPropSymbols(b)) {
      if (__propIsEnum.call(b, prop))
        __defNormalProp(a, prop, b[prop]);
    }
  return a;
};
var __spreadProps = (a, b) => __defProps(a, __getOwnPropDescs(b));
var __async = (__this, __arguments, generator) => {
  return new Promise((resolve, reject) => {
    var fulfilled = (value) => {
      try {
        step(generator.next(value));
      } catch (e) {
        reject(e);
      }
    };
    var rejected = (value) => {
      try {
        step(generator.throw(value));
      } catch (e) {
        reject(e);
      }
    };
    var step = (x) => x.done ? resolve(x.value) : Promise.resolve(x.value).then(fulfilled, rejected);
    step((generator = generator.apply(__this, __arguments)).next());
  });
};
var _a, _b, _c, _d, _e, _f, _g, _i, _j, _k;
const { PALETTES, KOI_SIZE, SEASONS, POND_MAP, weatherFromCode, seasonFromMonth, clamp, createFish, PondSimulation, sanitizeSave, randomSeed, koiAge } = PondCore;
const $ = (s) => document.querySelector(s);
const has = (object, key) => Object.prototype.hasOwnProperty.call(object, key);
const TEMPER_LABEL = { greedy: "\u8D2A", timid: "\u602F", loner: "\u72EC", tame: "\u4EB2" };
const TEMPER_NAME = { greedy: "\u8D2A\u5403 \xB7 \u603B\u7B2C\u4E00\u4E2A\u51B2\u5230\u98DF", timid: "\u80C6\u5C0F \xB7 \u4E00\u70B9\u52A8\u9759\u5C31\u8EB2\u5F00", loner: "\u72EC\u884C \xB7 \u559C\u6B22\u81EA\u5DF1\u5F85\u7740", tame: "\u4EB2\u4EBA \xB7 \u7231\u51D1\u5728\u9C7C\u7FA4\u91CC" };
const AGE_NAME = { young: "\u5E7C\u9C7C \xB7 \u521A\u6765\u4E0D\u4E45\uFF0C\u8FD8\u5728\u719F\u6089\u6C34\u8349", adult: "\u6210\u9C7C \xB7 \u6B63\u662F\u81EA\u5728\u7684\u65F6\u5019", old: "\u8001\u9C7C \xB7 \u966A\u4F60\u5F88\u4E45\u4E86\uFF0C\u6E38\u5F97\u6BD4\u4ECE\u524D\u6162\u4E00\u70B9" };
const ICONS = {
  fish: "M3 12c4-7 11-8 16-3l3-4v14l-3-4C14 20 7 19 3 12Z M8 11h.01 M13 6l-2-3 M13 18l-2 3",
  feed: "M5 13c0 5 3 8 7 8s7-3 7-8H5Z M3 13h18 M9 3v2 M15 5v2 M12 8v1",
  trophy: "M8 3h8v7a4 4 0 0 1-8 0V3Z M8 5H4v3a4 4 0 0 0 4 4 M16 5h4v3a4 4 0 0 1-4 4 M12 14v6 M8 21h8",
  sun: "M12 3V1 M12 23v-2 M3 12H1 M23 12h-2 M4 4l2 2 M18 18l2 2 M4 20l2-2 M18 6l2-2 M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0",
  cloudy: "M7 18a5 5 0 1 1 1-10 6 6 0 0 1 11 3 3.5 3.5 0 0 1 0 7H7Z",
  rain: "M5 15a4 4 0 0 1 1-8 6 6 0 0 1 11 1 4 4 0 0 1 2 7 M7 18l-1 3 M12 17l-1 3 M17 18l-1 3",
  snow: "M12 2v20 M3 7l18 10 M3 17 21 7 M9 4l3 3 3-3 M9 20l3-3 3 3 M3 10l4-1 1-4 M16 19l1-4 4-1 M3 14l4 1 1 4 M16 5l1 4 4 1",
  moon: "M20 14a8.5 8.5 0 1 1-10-11 7 7 0 0 0 10 11Z",
  sliders: "M5 3v4 M5 11v10 M12 3v10 M12 17v4 M19 3v3 M19 10v11 M2 7h6v4H2V7Z M9 13h6v4H9v-4Z M16 6h6v4h-6V6Z",
  "sound-off": "M11 4 5 9H2v6h3l6 5V4Z M16 9l6 6 M22 9l-6 6",
  sound: "M11 4 5 9H2v6h3l6 5V4Z M15 8a6 6 0 0 1 0 8 M18 5a10 10 0 0 1 0 14",
  expand: "M8 3H3v5 M16 3h5v5 M21 16v5h-5 M8 21H3v-5",
  collapse: "M3 8h5V3 M21 8h-5V3 M16 21v-5h5 M8 21v-5H3",
  // The folded card's way back out: it points the way the card unfolds, down and to the left.
  "chevron-down": "M5 9l7 7 7-7",
  // Immersive: a frame with a ripple in it — the pond, with everything else put away.
  zen: "M3 5h18v14H3z M6.6 12.5c2.3-2.3 4.8 2.3 7.1 0s3.9-2.3 5.6-.7",
  close: "M6 6l12 12 M18 6 6 18"
};
const icon = (n) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${ICONS[n] || ICONS.sun}"/></svg>`;
function icons(root = document) {
  root.querySelectorAll("[data-icon]").forEach((e) => e.innerHTML = icon(e.dataset.icon));
}
icons();
let saved = null;
try {
  saved = sanitizeSave(JSON.parse((_b = (_a = localStorage.getItem("bichi-pond-v1")) != null ? _a : localStorage.getItem("xitan-pond-v1")) != null ? _b : localStorage.getItem("bitan-pond-v1")));
} catch (e) {
}
const defaults = __spreadProps(__spreadValues({ season: "spring", weather: "sunny", speed: 1, turtles: false, crabs: true, butterflies: false, fireflies: false, names: false, chat: false, quality: "high", resolution: "1080", displayMode: "auto", screenMode: "single", screenModeSet: false, autoWeather: false, location: null, night: false, feedMode: true }, PondAudio.NATURE_DEFAULTS), { rainAmount: 0.5, snowAmount: 0.5, soundOn: false, cardCollapsed: false });
const settings = __spreadValues({}, defaults);
function readSettings(src) {
  for (const key of ["turtles", "crabs", "butterflies", "fireflies", "names", "chat", "autoWeather", "night", "feedMode", "sfx", "water", "weatherSound", "soundOn"]) if (typeof src[key] === "boolean") settings[key] = src[key];
  if (typeof src.cardCollapsed === "boolean") settings.cardCollapsed = src.cardCollapsed;
  if (PondAudio.MUSIC.includes(src.music)) settings.music = src.music;
  if (PondAudio.WATERS.includes(src.waterType)) settings.waterType = src.waterType;
  for (const key of ["volume", "waterVol", "weatherVol", "musicVol", "rainAmount", "snowAmount"]) if (Number.isFinite(src[key])) settings[key] = clamp(src[key], 0, 1);
  if (["sunny", "cloudy", "rain", "snow"].includes(src.weather)) settings.weather = src.weather;
  if (has(SEASONS, src.season)) settings.season = src.season;
  settings.speed = clamp(Number(src.speed) || 1, 0.3, 2);
  if (["high", "eco"].includes(src.quality)) settings.quality = src.quality;
  if (["720", "1080"].includes(src.resolution)) settings.resolution = src.resolution;
  if (["auto", "dual", "portrait"].includes(src.displayMode)) settings.displayMode = src.displayMode;
  if (src.screenModeSet === true) {
    settings.screenModeSet = true;
    if (["single", "multi", "shared"].includes(src.screenMode)) settings.screenMode = src.screenMode;
  }
  const l = src.location;
  if (l && typeof l.name === "string" && Number.isFinite(l.latitude) && Number.isFinite(l.longitude)) settings.location = { name: l.name.slice(0, 80), latitude: clamp(l.latitude, -90, 90), longitude: clamp(l.longitude, -180, 180) };
  PondAudio.applyNaturePreset(settings, src);
}
if (saved) readSettings(saved.settings);
let sunTimes = null, autoNightState = null;
const TWILIGHT = 40 * 60 * 1e3;
function twilightNightK(now = Date.now()) {
  if (!settings.autoWeather || !sunTimes) return settings.night ? 1 : 0;
  const half = TWILIGHT / 2, { rise, set } = sunTimes;
  if (now < rise + half) return clamp((rise + half - now) / TWILIGHT, 0, 1);
  if (now < set - half) return 0;
  if (now < set + half) return clamp((now - (set - half)) / TWILIGHT, 0, 1);
  return 1;
}
function syncAutoNight(now = Date.now()) {
  if (!settings.autoWeather || !settings.location || !sunTimes) {
    autoNightState = null;
    return;
  }
  const state = now < sunTimes.rise || now >= sunTimes.set;
  if (state === autoNightState) return;
  autoNightState = state;
  if (settings.night === state) return;
  settings.night = state;
  applyWeather();
  if (activePanel === "weather") {
    const box = $("#night");
    if (box) box.checked = state;
    updateWeatherInfo();
  }
  persist();
}
function dayKey() {
  return (/* @__PURE__ */ new Date()).toLocaleDateString("en-CA");
}
let daily = ((_c = saved == null ? void 0 : saved.daily) == null ? void 0 : _c.date) === dayKey() ? { date: dayKey(), count: clamp(Number(saved.daily.count) || 0, 0, 999999) } : { date: dayKey(), count: 0 };
const pageMode = new URLSearchParams(location.search).get("mode");
const wallpaperMode = pageMode === "wallpaper";
const cornerMode = pageMode === "corner";
const panelMode = pageMode === "panel";
const desktopHost = !!((_d = window.chrome) == null ? void 0 : _d.webview) || !!((_f = (_e = window.webkit) == null ? void 0 : _e.messageHandlers) == null ? void 0 : _f.pond);
const lightBackdrops = wallpaperMode || cornerMode || matchMedia("(pointer: coarse)").matches;
const budgetBackdrops = cornerMode && !!((_g = window.chrome) == null ? void 0 : _g.webview);
const BACKGROUND_BUDGET = 64 * 1024 * 1024;
if (wallpaperMode) document.body.classList.add("wallpaper");
if (panelMode) document.body.classList.add("panel-only");
const prefersReduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
if (prefersReduced && !saved) {
  settings.speed = 0.4;
  settings.quality = "eco";
  document.body.classList.add("reduced-motion");
}
const fish = (saved == null ? void 0 : saved.fish) || Array.from({ length: 6 }, (_, i) => __spreadProps(__spreadValues({}, createFish(i, randomSeed(i * 7 + 3))), { id: `koi-${i + 1}` }));
const sound = new PondAudio.PondAudio();
sound.configure(settings);
let canvas = $("#world");
const labels = $("#labels");
let labelCtx = null;
const simulation = new PondSimulation(fish, innerWidth, innerHeight, Math.random);
let width = innerWidth, height = innerHeight, dpr = 1, feedMode = settings.feedMode, zen = false, paused = !!window.__pondDesiredPaused, activePanel = "", last = 0, time = 0, lastFrame = 0, hostFps = 60;
let previewFish = null, previewCanvas = null, previewSprite = null, previewKey = "", weatherData = null, toastTimer = 0, persistTimer = 0, weatherRequest = 0, citySearchController = null, compareWith = null;
let renderer = null, scene = null, bedImage = null, force2D = false, pondFrameReady = false;
const sprites = PondArt.miscSprites(panelMode), spriteCache = /* @__PURE__ */ new Map(), PREVIEW_K = 4.6;
let backgroundSeason = null, pendingSeason = null, seasonRequest = 0, lotusArtworkReady = false;
const backgroundCache = /* @__PURE__ */ new Map();
const backgroundMasks = /* @__PURE__ */ new Map();
const backgroundSizes = /* @__PURE__ */ new Map();
function trimBackgroundCache() {
  if (!budgetBackdrops) return;
  let bytes = 0;
  for (const [season, size] of backgroundSizes) {
    const mask = backgroundMasks.get(season);
    bytes += size + (mask ? mask.width * mask.height * 4 : 0);
  }
  for (const season of backgroundCache.keys()) {
    if (season === backgroundSeason || season === pendingSeason) continue;
    if (bytes <= BACKGROUND_BUDGET && backgroundSizes.has(season)) continue;
    const mask = backgroundMasks.get(season);
    bytes -= (backgroundSizes.get(season) || 0) + (mask ? mask.width * mask.height * 4 : 0);
    backgroundCache.delete(season);
    backgroundSizes.delete(season);
    backgroundMasks.delete(season);
    if (mask) {
      mask.width = mask.height = 1;
    }
  }
}
let backgroundWarmGeneration = 0;
function backgroundMask(season, image) {
  if (!backgroundMasks.has(season)) backgroundMasks.set(season, PondScene.floatMask(image.naturalWidth, image.naturalHeight, season, image));
  return backgroundMasks.get(season);
}
const inIdle = (job) => window.requestIdleCallback ? requestIdleCallback(job, { timeout: 1500 }) : setTimeout(job, 120);
function warmBackgrounds() {
  if (lightBackdrops || panelMode) return;
  const generation = ++backgroundWarmGeneration;
  const remaining = Object.keys(SEASONS).filter((s) => s !== backgroundSeason);
  const next = () => inIdle(() => __async(this, null, function* () {
    if (generation !== backgroundWarmGeneration || !remaining.length) return;
    if (document.hidden || paused) {
      next();
      return;
    }
    const season = remaining.shift();
    try {
      const image = yield loadBackground(season);
      inIdle(() => {
        if (generation !== backgroundWarmGeneration) return;
        if (document.hidden || paused) {
          remaining.unshift(season);
          next();
          return;
        }
        renderer == null ? void 0 : renderer.prepareBackground(image, backgroundMask(season, image));
        next();
      });
    } catch (e) {
      next();
    }
  }));
  next();
}
const editSignature = () => JSON.stringify([settings, simulation.fish.map((f) => [f.id, f.name, f.palette, f.size, f.seed, marksHash(f.marks)])]);
let rev = Number(saved == null ? void 0 : saved.rev) || 0, editSig = editSignature();
function persist() {
  var _a2, _b2, _c2, _d2, _e2, _f2;
  const sig = editSignature();
  if (sig !== editSig) rev = Date.now();
  editSig = sig;
  if (simulation.bonds && simulation.bonds.size) for (const f of simulation.fish) {
    const b = simulation.bestFriend(f);
    f.friend = b ? b.id : null;
  }
  if (simulation.dayEaten) {
    if (!daily.eaten) daily.eaten = {};
    const today = dayKey();
    daily.eaten[today] = (daily.eaten[today] || 0) + simulation.dayEaten;
    simulation.dayEaten = 0;
    const keys = Object.keys(daily.eaten).sort().slice(-7), trim = {};
    for (const k of keys) trim[k] = daily.eaten[k];
    daily.eaten = trim;
  }
  const data = JSON.stringify({ rev, fish: simulation.fish.map(({ id, name, palette, temper, size, baseSize, growthBase, born, lastMeal, friend, seed, eaten, marks }) => ({ id, name, palette, temper, size, baseSize, growthBase, born, lastMeal, friend, seed, eaten, marks })), settings, daily });
  try {
    localStorage.setItem("bichi-pond-v1", data);
  } catch (e) {
    toast("\u6D4F\u89C8\u5668\u6682\u65F6\u65E0\u6CD5\u4FDD\u5B58\uFF0C\u4E0B\u6B21\u6253\u5F00\u53EF\u80FD\u65E0\u6CD5\u6062\u590D\u8BB0\u5F55");
  }
  try {
    (_c2 = (_b2 = (_a2 = window.webkit) == null ? void 0 : _a2.messageHandlers) == null ? void 0 : _b2.pond) == null ? void 0 : _c2.postMessage(data);
  } catch (e) {
  }
  try {
    (_d2 = window.PondHost) == null ? void 0 : _d2.postMessage(data);
  } catch (e) {
  }
  try {
    (_f2 = (_e2 = window.chrome) == null ? void 0 : _e2.webview) == null ? void 0 : _f2.postMessage(data);
  } catch (e) {
  }
}
function applyExternalSave(raw) {
  var _a2;
  let data;
  try {
    data = JSON.parse(raw);
  } catch (e) {
    return;
  }
  const s = sanitizeSave(data);
  if (!s) return;
  const newer = (Number(data.rev) || 0) > rev, byId = new Map(simulation.fish.map((f) => [f.id, f]));
  if (((_a2 = s.daily) == null ? void 0 : _a2.date) === daily.date) daily.count = Math.max(daily.count, clamp(Number(s.daily.count) || 0, 0, 999999));
  if (newer) {
    rev = Number(data.rev);
    const quality = settings.quality, resolution = settings.resolution, auto = settings.autoWeather;
    readSettings(s.settings);
    setFeedMode(settings.feedMode);
    const next = s.fish.map((src) => {
      const f = byId.get(src.id);
      if (!f) return src;
      const look = f.palette !== src.palette || f.seed !== src.seed || f.size !== src.size || marksHash(f.marks) !== marksHash(src.marks);
      Object.assign(f, { name: src.name, palette: src.palette, size: src.size, baseSize: src.baseSize, growthBase: src.growthBase || 0, seed: src.seed, marks: src.marks, friend: src.friend, eaten: Math.max(f.eaten, src.eaten) });
      if (look) f.spriteReady = false;
      return f;
    });
    for (const f of simulation.fish) if (!next.includes(f) && scene) {
      scene.drop(f.x * width, f.y * height, 12 * scene.scale, 0.8);
      scene.wakes.delete(f);
    }
    simulation.fish.splice(0, simulation.fish.length, ...next);
    simulation.fish.forEach((f, i) => {
      if (f.spriteCell !== i) f.spriteReady = false;
    });
    uploadSprites();
    if (settings.quality !== quality || settings.resolution !== resolution) resize();
    applyWeather();
    if (settings.autoWeather && !auto) fetchWeather();
    syncSound();
  } else for (const src of s.fish) {
    const f = byId.get(src.id);
    if (f) f.eaten = Math.max(f.eaten, src.eaten);
  }
  editSig = editSignature();
  updateMeta();
  if (panelMode && activePanel === "fish" && $("#fish-grid")) renderCollection();
}
window.__pondSync = applyExternalSave;
addEventListener("storage", (e) => {
  if (e.key === "bichi-pond-v1" && e.newValue) applyExternalSave(e.newValue);
});
function scheduleSave() {
  clearTimeout(persistTimer);
  persistTimer = setTimeout(persist, 500);
}
function toast(message) {
  var _a2;
  const panelOpen = !!((_a2 = document.querySelector("#panel")) == null ? void 0 : _a2.open);
  const el = document.querySelector(panelOpen ? "#panel-toast" : "#toast") || document.querySelector("#toast");
  const other = document.querySelector(panelOpen ? "#toast" : "#panel-toast");
  if (other) other.classList.remove("visible");
  if (!el) return;
  el.textContent = message;
  el.classList.add("visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("visible"), 3200);
}
const perf = { t: 0, n: 0, level: 0, scales: [1, 0.72, 0.5] };
const targetFps = () => Math.min(hostFps, settings.quality === "eco" ? 30 : 60);
function syncBackdrop() {
  const bed = $(".pond-bed");
  if (!renderer) {
    for (const key of ["width", "height", "transform", "transformOrigin", "backgroundSize"]) bed.style[key] = "";
    return;
  }
  const W = POND_MAP.width, H = POND_MAP.height, o = renderer.imageToScreen(0, 0);
  const x = renderer.imageToScreen(W, 0), y = renderer.imageToScreen(0, H);
  Object.assign(bed.style, {
    width: `${W}px`,
    height: `${H}px`,
    backgroundSize: "100% 100%",
    transformOrigin: "0 0",
    transform: `matrix(${(x[0] - o[0]) / W},${(x[1] - o[1]) / W},${(y[0] - o[0]) / H},${(y[1] - o[1]) / H},${o[0]},${o[1]})`
  });
}
let resizeHandle = 0, layoutKey = "", layoutRenderer = null;
function syncLabelCanvas(active = !panelMode && (settings.names || !!((_h) => (_h = scene == null ? void 0 : scene.chats) == null ? void 0 : _h.length)())) {
  const w = active ? Math.max(1, Math.round(width * dpr)) : 1, h = active ? Math.max(1, Math.round(height * dpr)) : 1;
  if (labels.width !== w) labels.width = w;
  if (labels.height !== h) labels.height = h;
  if (active && !labelCtx) labelCtx = labels.getContext("2d");
  if (!active) labels.dataset.on = "";
  return active;
}
function resize() {
  width = innerWidth;
  height = innerHeight;
  const baseDpr = settings.quality === "eco" ? 1 : Math.max(1, Math.min(devicePixelRatio || 1, 3) * perf.scales[perf.level]);
  // 独立画面精细度：720p 把渲染高度限制到 720px（1080 屏上 dpr≈0.667），1080p 不额外限制。
  // 跟 quality(30/60帧) 解耦：只压像素数，不改帧率。
  const resCap = settings.resolution === "720" ? 720 / Math.max(1, height) : 1080 / Math.max(1, height);
  dpr = Math.max(0.5, Math.min(baseDpr, resCap));
  simulation.width = width;
  simulation.height = height;
  simulation.scale = clamp(Math.min(width, height) / 720, 0.66, 1.25);
  syncLabelCanvas();
  if (renderer) {
    try {
      renderer.resize(width, height, dpr, settings.quality, settings.displayMode);
    } catch (error) {
      recoverRenderer(error);
      return;
    }
    const key = `${width}:${height}:${settings.displayMode}`;
    if (layoutKey !== key || layoutRenderer !== renderer) {
      layoutKey = key;
      layoutRenderer = renderer;
      syncBackdrop();
      scene.layout(width, height);
    }
  }
}
function requestResize() {
  if (resizeHandle) return;
  resizeHandle = requestAnimationFrame(() => {
    resizeHandle = 0;
    resize();
  });
}
addEventListener("resize", requestResize);
resize();
function marksHash(marks) {
  let h = marks ? marks.length : 0;
  if (marks) for (const m of marks) h = h * 31 + Math.round(m.x * 10) * 7 + Math.round(m.y * 10) * 13 + m.r * 17 + parseInt(m.color.slice(1), 16) | 0;
  return h;
}
const spriteKey = (f) => `${f.palette}:${f.seed}:${marksHash(f.marks)}`;
function spritePpu() {
  const memory = Number(navigator.deviceMemory || 0);
  const pixels = Math.max(1, width * height * dpr * dpr);
  const memoryScale = memory && memory <= 2 ? 0.72 : memory && memory <= 4 ? 0.86 : 1;
  const pixelScale = pixels > 5e6 ? 0.82 : pixels > 25e5 ? 0.92 : 1;
  const levelScale = perf.scales[perf.level] || 1;
  return Math.max(2, PondGL.FISH_PPU * Math.min(memoryScale, pixelScale, levelScale));
}
function fishCanvas(f) {
  const ppu = spritePpu();
  const key = `${spriteKey(f)}:${ppu.toFixed(2)}`;
  let c = spriteCache.get(key);
  if (!c) {
    c = PondArt.fishSprite(f, ppu);
    spriteCache.set(key, c);
    if (spriteCache.size > 120) spriteCache.delete(spriteCache.keys().next().value);
  }
  return c;
}
let spriteUploadHandle = 0;
let spriteUploadBudget = 6;
function uploadSprites() {
  if (!renderer) return;
  const started = performance.now();
  let uploaded = 0, pending = false;
  for (let i = 0; i < simulation.fish.length; i++) {
    const f = simulation.fish[i];
    if (!f.spriteReady || f.spriteCell !== i) {
      pending = true;
      if (performance.now() - started >= spriteUploadBudget && uploaded) continue;
      renderer.setFish(i, fishCanvas(f));
      f.spriteReady = true;
      f.spriteCell = i;
      uploaded++;
    }
  }
  const elapsed = performance.now() - started;
  if (uploaded) {
    spriteUploadBudget = elapsed > 10 ? Math.max(2, spriteUploadBudget * 0.75) : elapsed < 4 ? Math.min(12, spriteUploadBudget + 1) : spriteUploadBudget;
  }
  if (pending && !spriteUploadHandle) {
    spriteUploadHandle = requestAnimationFrame(() => {
      spriteUploadHandle = 0;
      uploadSprites();
    });
  }
}
function bindCanvas() {
  let press = null, longTimer = 0;
  const clearLong = () => {
    if (longTimer) {
      clearTimeout(longTimer);
      longTimer = 0;
    }
  };
  canvas.addEventListener("pointerdown", (e) => {
    if (e.pointerType === "mouse" && e.button !== 0) return;
    press = { x: e.clientX, y: e.clientY, lastX: e.clientX, lastY: e.clientY, drag: false, burst: false };
    try {
      canvas.setPointerCapture(e.pointerId);
    } catch (e2) {
    }
    clearLong();
    longTimer = setTimeout(() => {
      longTimer = 0;
      if (!press || press.drag) return;
      press.burst = true;
      if (!summonLureAt(press.x, press.y)) scatterFeed(press.x, press.y);
    }, 520);
  });
  canvas.addEventListener("pointermove", (e) => {
    if (!press) return;
    if (!press.drag && Math.hypot(e.clientX - press.x, e.clientY - press.y) > 12) {
      press.drag = true;
      clearLong();
    }
    if (!press.drag || press.burst) return;
    if (Math.hypot(e.clientX - press.lastX, e.clientY - press.lastY) < 26) return;
    press.lastX = e.clientX;
    press.lastY = e.clientY;
    stirWater(e.clientX, e.clientY);
  });
  const finish = () => {
    clearLong();
    press = null;
  };
  canvas.addEventListener("pointerup", (e) => {
    const p = press;
    clearLong();
    press = null;
    if (!p || p.burst || p.drag) return;
    feedAt(e.clientX, e.clientY);
  });
  canvas.addEventListener("pointercancel", finish);
  canvas.addEventListener("contextmenu", (e) => {
    e.preventDefault();
    scareBurst(e.clientX, e.clientY);
  });
  canvas.addEventListener("keydown", (e) => {
    if (e.code === "Space") {
      e.preventDefault();
      feedAt(width * 0.5, height * 0.5);
    }
  });
}
function scatterFeed(x, y) {
  if (!scene) return;
  scene.glimmer(x, y, 1.3);
  if (scene.touchSeasons(x, y)) {
    if (sound.active) sound.tap();
    return;
  }
  if (!simulation.isWater(x, y, 4)) return;
  if (!feedMode) {
    scene.startle(x, y);
    scene.drop(x, y, 16 * scene.scale, 0.9);
    simulation.scare(x, y, 220 * scene.scale);
    sound.tap();
    return;
  }
  let fed = 0;
  for (let i = 0; i < 4; i++) {
    const a = Math.random() * TAU, r = 14 + Math.random() * 30;
    let px = x + Math.cos(a) * r, py = y + Math.sin(a) * r;
    const q = simulation.habitat && simulation.habitat.project(px, py, 24 * scene.scale);
    if (q) {
      px = q[0];
      py = q[1];
    }
    if (simulation.feed(px, py, 4)) {
      scene.drop(px, py, 6 * scene.scale, 0.45);
      fed++;
    }
  }
  if (!fed) {
    toast("\u9C7C\u98DF\u8FD8\u6CA1\u5403\u5B8C\uFF0C\u8BA9\u5C0F\u9C7C\u6162\u6162\u4EAB\u7528\u5427");
    return;
  }
  if (daily.date !== dayKey()) daily = { date: dayKey(), count: 0 };
  daily.count++;
  updateMeta();
  scheduleSave();
  if (sound.active) sound.plop();
  toast("\u6492\u4E86\u4E00\u628A\u9C7C\u98DF");
}
function stirWater(x, y) {
  if (!scene) return;
  scene.drop(x, y, 7 * scene.scale, 0.3);
  scene.glimmer(x, y, 0.55);
  scene.disturbFlies(x, y, 90 * scene.scale);
  simulation.scare(x, y, 88 * scene.scale, 0.28);
}
function scareBurst(x, y) {
  if (!scene) return;
  scene.glimmer(x, y, 1.6);
  scene.startle(x, y);
  scene.disturbFlies(x, y, 160 * scene.scale);
  scene.drop(x, y, 14 * scene.scale, 0.8);
  simulation.scare(x, y, 240 * scene.scale, 1.15);
  sound.tap();
}
bindCanvas();
function recoverRenderer(error) {
  var _a2;
  console.warn("Pond renderer failed", error);
  const old = renderer, wasGL = (old == null ? void 0 : old.kind) === "webgl2";
  renderer = null;
  (_a2 = old == null ? void 0 : old.dispose) == null ? void 0 : _a2.call(old);
  document.body.classList.remove("gl");
  if (wasGL) {
    document.body.classList.add("gl-pending");
    force2D = true;
    createPond();
  }
}
function createPond() {
  var _a2;
  if (panelMode) return;
  const source = canvas;
  const next = PondGL.createRenderer(source, bedImage, sprites, () => {
    if ((renderer == null ? void 0 : renderer.canvas) === source) recoverRenderer("WebGL context lost");
  }, backgroundMask(backgroundSeason, bedImage), { width: POND_MAP.width, height: POND_MAP.height }, force2D);
  renderer = next;
  if (!next) {
    toast("\u5F53\u524D\u6D4F\u89C8\u5668\u65E0\u6CD5\u7ED8\u5236\u6C60\u5858");
    return;
  }
  if (next.canvas !== canvas) {
    canvas = next.canvas;
    bindCanvas();
  }
  document.body.classList.toggle("gl-pending", next.kind === "webgl2");
  if (scene) scene.R = next;
  else scene = new PondScene.PondScene(next, simulation);
  (_a2 = scene.setNightWindow) == null ? void 0 : _a2.call(scene, ...moonWindow() || []);
  scene.setSeason(backgroundSeason);
  resize();
  if (renderer !== next) return;
  scene.update(0, settings);
  scene.setLook(settings.weather, settings.night, void 0, settings, twilightNightK());
  simulation.fish.forEach((f) => f.spriteReady = false);
  uploadSprites();
  warmBackgrounds();
}
function drawLabels() {
  const chats = scene && scene.chats && scene.chats.length ? scene.chats : null;
  if (!syncLabelCanvas(!panelMode && (settings.names || !!chats))) return;
  labels.dataset.on = "1";
  labelCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  labelCtx.clearRect(0, 0, width, height);
  if (settings.names) {
    labelCtx.font = '11px "PingFang SC","Microsoft YaHei",sans-serif';
    labelCtx.textAlign = "center";
    labelCtx.textBaseline = "alphabetic";
    labelCtx.lineJoin = "round";
    labelCtx.lineWidth = 3;
    labelCtx.strokeStyle = "rgba(34,52,45,.55)";
    labelCtx.fillStyle = "#fbf9ec";
    for (const f of simulation.fish) {
      const x = f.x * width, y = f.y * height - 16 * f.size * simulation.scale;
      labelCtx.strokeText(f.name, x, y);
      labelCtx.fillText(f.name, x, y);
    }
  }
  if (chats) drawChats(chats);
}
function drawChats(chats) {
  labelCtx.font = '10px "PingFang SC","Microsoft YaHei",sans-serif';
  labelCtx.textAlign = "center";
  labelCtx.textBaseline = "middle";
  labelCtx.lineJoin = "round";
  for (const c of chats) {
    const a = c.a, b = c.b;
    if (!a || !b) continue;
    const x = (a.x + b.x) * 0.5 * width, y = (a.y + b.y) * 0.5 * height - 34 * simulation.scale;
    const tw = labelCtx.measureText(c.text).width, w = tw + 18, h = 20;
    labelCtx.beginPath();
    if (labelCtx.roundRect) labelCtx.roundRect(x - w / 2, y - h / 2, w, h, 10);
    else labelCtx.rect(x - w / 2, y - h / 2, w, h);
    labelCtx.fillStyle = "rgba(250,248,236,.9)";
    labelCtx.fill();
    labelCtx.strokeStyle = "rgba(88,110,88,.22)";
    labelCtx.lineWidth = 1;
    labelCtx.stroke();
    labelCtx.fillStyle = "#455840";
    labelCtx.fillText(c.text, x, y);
  }
}
function drawPreview(dt) {
  if (!previewCanvas || !previewFish || !dialog.open) return;
  const c = previewCanvas.getContext("2d"), key = spriteKey(previewFish);
  c.clearRect(0, 0, previewCanvas.width, previewCanvas.height);
  if (key !== previewKey) {
    previewSprite = PondArt.fishSprite(previewFish, 5, previewSprite);
    previewKey = key;
  }
  if (!previewFish.painting) previewFish.phase += dt * 4.2;
  PondScene.drawKoi2D(c, previewFish, previewSprite, sprites, previewCanvas.width * 0.53, previewCanvas.height * 0.5, 0, previewFish.size * PREVIEW_K, previewFish.painting ? 0 : 0.5);
}
let frameStarted = false, frameHandle = 0, nextFrameAt = 0, lastFrameInterval = 0, appDisposed = false;
let lastAutoSave = Date.now();
function frameDue(now, interval) {
  if (interval !== lastFrameInterval) {
    lastFrameInterval = interval;
    nextFrameAt = now;
  }
  if (now + 0.05 < nextFrameAt) return false;
  nextFrameAt += interval * Math.max(1, Math.floor((now - nextFrameAt) / interval) + 1);
  return true;
}
function ensureFrame() {
  if (frameStarted || appDisposed) return;
  frameStarted = true;
  last = 0;
  nextFrameAt = 0;
  frame(performance.now());
}
function frame(now) {
  var _a2, _b2, _c2;
  frameHandle = 0;
  if (appDisposed) {
    frameStarted = false;
    return;
  }
  if (panelMode && (!previewCanvas || !previewFish || !dialog.open || document.hidden || paused)) {
    frameStarted = false;
    last = 0;
    return;
  }
  if (!panelMode && (paused || document.hidden && pondFrameReady)) {
    frameStarted = false;
    last = 0;
    return;
  }
  frameHandle = requestAnimationFrame(frame);
  const frameInterval = 1e3 / (panelMode ? 30 : targetFps());
  if (!frameDue(now, frameInterval)) return;
  lastFrame = now;
  const elapsed = last ? (now - last) / 1e3 : 0.016, dt = Math.min(elapsed, 0.05);
  last = now;
  if (panelMode) {
    drawPreview(dt);
    return;
  }
  drawPreview(dt);
  if (paused || !renderer) return;
  if (document.hidden && pondFrameReady) return;
  time += dt;
  // 帧率一直统计（省电档 dpr=1 时降载那道门不成立，但帧率照样要报出来）。
  perf.t += elapsed;
  perf.n++;
  if (perf.t > 5) {
    perf.log = perf.n / perf.t;
    perf.t = perf.n = 0;
    // 降载只在还有余量可降时做：dpr=1 已经是最低，再降也没用。
    if (time > 4 && perf.level < 2 && dpr > 1 && perf.log < targetFps() * 0.75) {
      perf.level++;
      resize();
      if (!wallpaperMode) toast("\u5DF2\u81EA\u52A8\u8C03\u4F4E\u753B\u9762\u7CBE\u5EA6\uFF0C\u8BA9\u6C60\u5858\u4FDD\u6301\u6D41\u7545");
    }
  }
  if (time >= ((_a2 = perf.next) != null ? _a2 : 8)) {
    perf.next = time + 60;
    console.info(`[pond] ${Math.round(perf.log || 0)} fps \xB7 ${dpr.toFixed(2)}x \xB7 ${renderer.canvas.width}\xD7${renderer.canvas.height} \xB7 level ${perf.level}`);
  }
  const eaten = simulation.totalEaten;
  simulation.step(dt, settings.speed);
  if (eaten !== simulation.totalEaten) scheduleSave();
  const simEvents = simulation.events;
  for (let i = 0; i < simEvents.length; i++) {
    const e = simEvents[i];
    if (e.type === "eat") {
      scene.drop(e.x, e.y, 5 * scene.scale, 0.3);
      if (sound.active) sound.gulp();
    }
  }
  simEvents.length = 0;
  scene.setLook(settings.weather, settings.night, dt, settings, twilightNightK());
  scene.update(dt, settings);
  const sceneEvents = scene.events;
  for (let i = 0; i < sceneEvents.length; i++) {
    const e = sceneEvents[i];
    if (e.type === "thunder") {
      simulation.dive();
      sound.thunderAfter(e.delay, e.strength);
    }
  }
  sceneEvents.length = 0;
  let rendered;
  try {
    scene.draw(settings);
    rendered = renderer.render(time, dt, scene.look);
  } catch (error) {
    recoverRenderer(error);
    return;
  }
  if (rendered !== false) {
    if (document.body.classList.contains("gl-pending")) {
      document.body.classList.remove("gl-pending");
      document.body.classList.add("gl");
    }
    if (!pondFrameReady) {
      pondFrameReady = true;
      window.pondFrameReady = true;
      (_c2 = (_b2 = window.PondHost) == null ? void 0 : _b2.pondFrameReady) == null ? void 0 : _c2.call(_b2);
    }
    if (!window.PondHost) document.body.classList.remove("pond-loading");
  }
  drawLabels();
  if (Date.now() - lastAutoSave > 6e4) {
    lastAutoSave = Date.now();
    scheduleSave();
  }
}
function loadBackground(season) {
  var _a2;
  if (!backgroundCache.has(season)) {
    const path = SEASONS[season].image;
    const embedded = ((_a2 = window.POND_IMAGES) == null ? void 0 : _a2[season]) || (season === "spring" ? window.POND_IMAGE : null);
    const load = (src) => new Promise((resolve, reject) => {
      const image = new Image();
      image.decoding = "async";
      image.onload = () => __async(this, null, function* () {
        try {
          if (image.decode) yield image.decode();
          resolve(image);
        } catch (error) {
          reject(error);
        }
      });
      image.onerror = () => reject(Error("background"));
      image.src = src;
    });
    const request = (embedded ? load(embedded).catch(() => load(path)) : load(path)).then((image) => {
      image.onload = image.onerror = null;
      if (backgroundCache.get(season) === request) backgroundSizes.set(season, (image.naturalWidth || image.width) * (image.naturalHeight || image.height) * 4);
      return image;
    }).catch((error) => {
      if (backgroundCache.get(season) === request) {
        backgroundCache.delete(season);
        backgroundSizes.delete(season);
      }
      throw error;
    });
    backgroundCache.set(season, request);
  }
  return backgroundCache.get(season);
}
function syncSeason() {
  return __async(this, null, function* () {
    if (panelMode) {
      backgroundSeason = settings.season;
      pendingSeason = null;
      $("#season-label").textContent = SEASONS[settings.season].title;
      return;
    }
    if (!lotusArtworkReady) return;
    const season = settings.season;
    if (pendingSeason === season || backgroundSeason === season && !pendingSeason) return;
    const request = ++seasonRequest;
    pendingSeason = season;
    try {
      const image = yield loadBackground(season);
      if (appDisposed || request !== seasonRequest) {
        trimBackgroundCache();
        return;
      }
      bedImage = image;
      backgroundSeason = season;
      pendingSeason = null;
      $(".pond-bed").style.backgroundImage = `url("${SEASONS[season].image}")`;
      document.body.dataset.season = season;
      $("#season-label").textContent = SEASONS[season].title;
      if (renderer) {
        try {
          renderer.setBackground(image, backgroundMask(season, image), lightBackdrops);
        } catch (error) {
          recoverRenderer(error);
        }
        if (renderer) {
          syncBackdrop();
          scene.setSeason(season);
          scene.layout(width, height);
          syncShelters();
        }
      } else createPond();
      trimBackgroundCache();
      if (activePanel === "weather") updateSeasonOptions();
    } catch (e) {
      if (request !== seasonRequest) return;
      pendingSeason = null;
      trimBackgroundCache();
      settings.season = backgroundSeason || "spring";
      if (!renderer && season !== "spring") yield syncSeason();
      applyWeather(false);
      persist();
      if (activePanel === "weather") renderWeather();
      toast("\u666F\u8272\u52A0\u8F7D\u5931\u8D25\uFF0C\u5DF2\u4FDD\u7559\u539F\u9C7C\u6C60");
    }
  });
}
function selectSeason(season) {
  if (!has(SEASONS, season)) return;
  settings.season = season;
  settings.weather = SEASONS[season].weather;
  settings.autoWeather = false;
  weatherRequest++;
  applyWeather();
  scheduleSave();
  if (activePanel === "weather") updateSeasonOptions();
}
function updateSeasonOptions() {
  for (const [attribute, value] of [["season", settings.season], ["weather", settings.weather]]) {
    $("#panel-content").querySelectorAll(`[data-${attribute}]`).forEach((b) => {
      const selected = b.dataset[attribute] === value;
      b.classList.toggle("selected", selected);
      b.setAttribute("aria-pressed", selected);
    });
  }
  $("#season-note").textContent = pendingSeason ? "\u6B63\u5728\u5207\u6362\u666F\u8272\u2026" : "\u5207\u6362\u5B63\u8282\u4F1A\u6362\u4E0A\u5BF9\u5E94\u666F\u8272\u4E0E\u5929\u6C14\uFF0C\u6674\u96E8\u4ECD\u53EF\u5355\u72EC\u8C03\u6574\u3002";
  $("#auto-weather").checked = settings.autoWeather;
  updateWeatherInfo();
}
function loadOptionalScript(src) {
  return new Promise((resolve, reject) => {
    const script = document.createElement("script");
    script.async = true;
    script.onload = resolve;
    script.onerror = () => reject(Error(src));
    script.src = src;
    document.head.appendChild(script);
  });
}
function start() {
  return __async(this, null, function* () {
    if (panelMode) return;
    lotusArtworkReady = true;
    yield syncSeason();
    if (appDisposed) return;
    ensureFrame();
    const loadDeferredData = () => __async(this, null, function* () {
      try {
        yield loadOptionalScript("assets/pond-data.js");
        if (!appDisposed && scene) {
          scene.setSeason(settings.season);
          scene.layout(width, height);
        }
      } catch (e) {
        console.warn("Pond drifter data unavailable; using built-in floaters");
      }
      try {
        yield loadOptionalScript("assets/audio-data.js");
      } catch (e) {
        console.warn("Pond recordings unavailable; sound synthesis remains available");
      }
    });
    const loadDecorations = () => __async(this, null, function* () {
      var _a2;
      try {
        const image = new Image();
        image.decoding = "async";
        yield new Promise((resolve, reject) => {
          image.onload = resolve;
          image.onerror = reject;
          image.src = window.POND_LOTUS_IMAGE || "assets/lotus-original.png";
        });
        if (image.decode) yield image.decode();
        Object.assign(sprites, PondArt.originalLotusSprites(image));
      } catch (e) {
        console.warn("Original lotus artwork unavailable; using painted fallback plants");
      }
      try {
        const image = new Image();
        image.decoding = "async";
        yield new Promise((resolve, reject) => {
          image.onload = resolve;
          image.onerror = reject;
          image.src = window.POND_DRIFT_IMAGE || "assets/drifting-flora.png";
        });
        if (image.decode) yield image.decode();
        Object.assign(sprites, PondArt.driftingSprites(image, window.POND_DRIFTERS || {}));
      } catch (e) {
        console.warn("Drifting flowers and leaves unavailable");
      }
      if (!appDisposed && renderer) (_a2 = renderer.refreshSprites) == null ? void 0 : _a2.call(renderer, sprites);
    });
    if (!wallpaperMode) {
      const loadDeferred = () => __async(this, null, function* () {
        yield loadDeferredData();
        yield loadDecorations();
      });
      if (window.requestIdleCallback) requestIdleCallback(loadDeferred, { timeout: 1200 });
      else setTimeout(loadDeferred, 0);
    }
    if (desktopHost) persist();
  });
}
start();
function updateMeta() {
  if (daily.date !== dayKey()) daily = { date: dayKey(), count: 0 };
  $("#fish-count").textContent = `${simulation.fish.length} \u5C3E\u9526\u9CA4`;
  $("#fed-count").textContent = `\u4ECA\u65E5\u6295\u5582 ${daily.count} \u6B21`;
  const pillFish = $("#pill-fish-text");
  if (pillFish) pillFish.textContent = `${simulation.fish.length} \u5C3E`;
}
function fishAt(x, y) {
  let best = null, bd = Infinity;
  for (const f of simulation.fish) {
    const s = (f.size || 0.8) * simulation.scale, d = Math.hypot(f.x * width - x, f.y * height - y);
    if (d < 40 * s && d < bd) {
      bd = d;
      best = f;
    }
  }
  return best;
}
function feedAt(x, y) {
  if (!scene) return;
  if (scene.touchSeasons(x, y)) {
    if (sound.active) sound.tap();
    return;
  }
  if (lanternAt(x, y)) return;
  if (simulation.habitat) {
    const p = simulation.habitat.project(x, y, 26 * scene.scale);
    if (p) {
      x = p[0];
      y = p[1];
    }
  }
  if (!simulation.isWater(x, y, 4)) return;
  scene.glimmer(x, y);
  if (fishAt(x, y)) {
    scene.startle(x, y);
    scene.drop(x, y, 9 * scene.scale, 0.9);
    simulation.scare(x, y, 170 * scene.scale);
    if (sound.active) sound.tap();
    return;
  }
  scene.startle(x, y);
  if (!feedMode) {
    scene.drop(x, y, 9 * scene.scale, 0.9);
    simulation.scare(x, y, 170 * scene.scale);
    sound.tap();
    return;
  }
  const before = simulation.food.length;
  if (simulation.feed(x, y)) {
    scene.drop(x, y, 7 * scene.scale, 0.5);
    for (const p of simulation.food.slice(before)) scene.drop(p.x, p.y, 3 * scene.scale, 0.22);
    if (daily.date !== dayKey()) daily = { date: dayKey(), count: 0 };
    daily.count++;
    updateMeta();
    scheduleSave();
    if (sound.active) sound.plop();
  } else {
    scene.drop(x, y, 10 * scene.scale, 0.55);
    toast("\u9C7C\u98DF\u8FD8\u6CA1\u5403\u5B8C\uFF0C\u8BA9\u5C0F\u9C7C\u6162\u6162\u4EAB\u7528\u5427");
  }
}
function updatePondHint() {
  const hint = $("#pond-hint");
  if (!hint) return;
  // 萤火虫在不在，跟 scene.js 用同一套条件：夜里 + 晴/多云 + 非冬天。
  const fireflies = !!settings.night && settings.season !== "winter" &&
    (settings.weather === "sunny" || settings.weather === "cloudy");
  const moonlit = !!(settings.night && scene && scene.look.moon > 0.05);
  hint.textContent = moonlit ? fireflies ? "\u8F7B\u70B9\u6708\u4EAE\u5012\u5F71\u653E\u6CB3\u706F \xB7 \u957F\u6309\u6C34\u9762\u70B9\u4EAE\u8424\u706F" : "\u8F7B\u70B9\u6708\u4EAE\u5012\u5F71\uFF0C\u653E\u4E00\u76CF\u6CB3\u706F" : feedMode ? "\u8F7B\u70B9\u6C34\u9762\uFF0C\u6295\u4E0B\u4E00\u70B9\u6B22\u559C" : "\u8F7B\u70B9\u6C34\u9762\uFF0C\u6CDB\u8D77\u4E00\u5708\u6D9F\u6F2A";
}
let moonUp = false;
function syncMoonHint() {
  const up = !!(settings.night && scene && scene.look.moon > 0.05);
  if (up === moonUp) return;
  moonUp = up;
  updatePondHint();
}
function summonLureAt(x, y) {
  if (!scene || !scene.fireflyWeather(settings)) return false;
  const first = !scene.lures.length;
  scene.summonLure(x, y);
  if (first) toast("\u70B9\u4EAE\u4E00\u76CF\u8424\u706F\uFF0C\u8424\u706B\u866B\u4F1A\u5FAA\u5149\u805A\u6765");
  if (sound.active) sound.tap();
  return true;
}
function setFeedMode(on) {
  var _a2, _b2;
  feedMode = on;
  settings.feedMode = on;
  (_a2 = $("#feed-button")) == null ? void 0 : _a2.classList.toggle("active", on);
  (_b2 = $("#feed-button")) == null ? void 0 : _b2.setAttribute("aria-pressed", on);
  updatePondHint();
}
setFeedMode(feedMode);
function lanternAt(x, y) {
  if (!settings.night || !(scene == null ? void 0 : scene.moonLanternSpot(x, y))) return false;
  if (!scene.releaseLantern(x, y)) return false;
  if (scene.lanterns.length === 1) toast("\u653E\u4E0B\u4E00\u76CF\u6CB3\u706F\uFF0C\u968F\u6C34\u6F02\u8D70");
  if (sound.active) sound.tap();
  return true;
}
const card = $(".weather-card");
const cardBody = $(".card-body");
const cardTip = $("#card-tip");
function measureCard() {
  if (!card || !cardBody) return;
  const limit = Math.max(160, Math.round(innerHeight - card.offsetTop - 24));
  card.style.setProperty("--card-h-limit", `${limit}px`);
  const open = Math.min(limit, cardBody.getBoundingClientRect().height);
  if (open > 0) card.style.setProperty("--card-h", `${Math.ceil(open) + 2}px`);
}
const CARD_IDLE = 3e4;
let cardIdleTimer = 0, cardFolded = false, tipTimer = 0, arriveTimer = 0;
function armCardIdle() {
  clearTimeout(cardIdleTimer);
  cardIdleTimer = 0;
  if (cardFolded || zen || activePanel || panelMode || document.hidden) return;
  cardIdleTimer = setTimeout(() => {
    cardIdleTimer = 0;
    if (!cardFolded && !zen && !activePanel && !panelMode && !document.hidden) {
      setCardCollapsed(true, false, true);
      showCardTip();
    }
  }, CARD_IDLE);
}
const cardAwake = () => {
  if (!cardFolded && !zen && !activePanel) armCardIdle();
};
for (const type of ["pointerdown", "pointermove", "keydown", "wheel", "touchstart"]) addEventListener(type, cardAwake, { passive: true });
function showCardTip() {
  if (!cardTip) return;
  cardTip.classList.add("visible");
  clearTimeout(tipTimer);
  tipTimer = setTimeout(() => cardTip.classList.remove("visible"), 2800);
}
function hideCardTip() {
  clearTimeout(tipTimer);
  tipTimer = 0;
  cardTip == null ? void 0 : cardTip.classList.remove("visible");
}
function setCardCollapsed(value, remember = true, auto = false) {
  const folded = !!value, changed = folded !== cardFolded;
  cardFolded = folded;
  if (remember) settings.cardCollapsed = cardFolded;
  card.classList.toggle("collapsed", cardFolded);
  document.body.classList.toggle("card-folded", cardFolded);
  const button = $("#card-toggle");
  if (button) {
    const name = cardFolded ? "chevron-down" : "collapse", label = cardFolded ? "\u5C55\u5F00\u5361\u7247" : "\u6536\u8D77\u5361\u7247";
    button.dataset.icon = name;
    button.innerHTML = icon(name);
    button.setAttribute("aria-label", label);
    button.setAttribute("title", label);
    button.setAttribute("aria-expanded", String(!cardFolded));
  }
  clearTimeout(arriveTimer);
  card.classList.toggle("auto-fold", cardFolded && auto);
  if (cardFolded && auto) arriveTimer = setTimeout(() => card.classList.remove("auto-fold"), 900);
  if (!cardFolded) hideCardTip();
  if (changed) measureCard();
  armCardIdle();
}
$("#card-toggle").addEventListener("click", () => {
  setCardCollapsed(!cardFolded);
  persist();
});
$("#pill-expand").addEventListener("click", () => {
  setCardCollapsed(false);
  persist();
});
$("#pill-clock").addEventListener("click", () => {
  setCardCollapsed(false);
  persist();
});
if ("ResizeObserver" in window && cardBody) new ResizeObserver(measureCard).observe(cardBody);
addEventListener("resize", measureCard, { passive: true });
setCardCollapsed(settings.cardCollapsed);
if ((_i = document.fonts) == null ? void 0 : _i.ready) document.fonts.ready.then(measureCard).catch(() => {
});
(_j = $("#feed-button")) == null ? void 0 : _j.addEventListener("click", () => {
  setFeedMode(!feedMode);
  persist();
  toast(feedMode ? "\u6295\u5582\u5DF2\u5F00\u542F\uFF0C\u8F7B\u70B9\u6C34\u9762\u8BD5\u8BD5" : "\u89C2\u9C7C\u6A21\u5F0F \xB7 \u8F7B\u70B9\u6C34\u9762\uFF0C\u9C7C\u513F\u4F1A\u53D7\u60CA\u6E38\u5F00");
});
function syncPillWeather(glyph, label, temperature) {
  const box = $("#pill-weather-icon"), text = $("#pill-weather-text");
  if (box) {
    box.dataset.icon = glyph;
    box.innerHTML = icon(glyph);
  }
  if (text) text.textContent = temperature.endsWith("\xB0C") ? temperature.replace("\xB0C", "\xB0") : label;
}
function applyWeather(syncBackground = true) {
  var _a2;
  updatePondHint();
  document.body.classList.remove("sunny", "cloudy", "rain", "snow", "night");
  document.body.classList.add(settings.weather);
  document.body.classList.toggle("night", settings.night);
  const labels2 = { sunny: "\u6674\u65E5", cloudy: "\u591A\u4E91", rain: rainLabel(), snow: snowLabel() };
  const notes = { sunny: "\u98CE\u8F7B\u6C34\u6696\uFF0C\u6B63\u5B9C\u89C2\u9C7C", cloudy: "\u4E91\u5F71\u60A0\u60A0\uFF0C\u5077\u5F97\u6D6E\u751F\u95F2", rain: settings.rainAmount > 0.67 ? "\u9AA4\u96E8\u6253\u8377\uFF0C\u6EE1\u6C60\u98DE\u73E0" : "\u4E00\u6C60\u7EC6\u96E8\uFF0C\u6EE1\u5858\u6E05\u6B22", snow: settings.snowAmount > 0.67 ? "\u5927\u96EA\u7EB7\u98DE\uFF0C\u4E00\u6C60\u7D20\u767D" : "\u843D\u96EA\u65E0\u58F0\uFF0C\u5C81\u6708\u5B89\u7136" };
  const weatherGlyph = settings.night ? "moon" : settings.weather === "sunny" ? "sun" : settings.weather, temperatureText = settings.autoWeather && weatherData ? `${Math.round(weatherData.temperature_2m)}\xB0C` : "\u968F\u5FC3\u5929\u6C14";
  $("#weather-symbol").innerHTML = icon(weatherGlyph);
  $("#weather-label").textContent = labels2[settings.weather];
  $("#temperature").textContent = temperatureText;
  syncPillWeather(weatherGlyph, labels2[settings.weather], temperatureText);
  $("#weather-location").textContent = settings.autoWeather && settings.location ? settings.location.name : "\u6C60\u7554\u65F6\u5149";
  $("#weather-note").textContent = settings.night && settings.weather !== "rain" ? `\u6708\u8272\u5982\u6C34 \xB7 \u4ECA\u591C${PondScene.moonPhase().name}` : notes[settings.weather];
  sound.configure(settings);
  if (syncBackground) syncSeason();
  syncShelters();
  if (scene) (_a2 = scene.setNightWindow) == null ? void 0 : _a2.call(scene, ...moonWindow() || []);
}
function syncShelters() {
  if (!scene) return;
  simulation.setShelters(settings.weather === "rain" ? scene.shelterPoints() : null);
}
function rainLabel() {
  return settings.rainAmount < 0.34 ? "\u5C0F\u96E8" : settings.rainAmount < 0.67 ? "\u4E2D\u96E8" : "\u5927\u96E8";
}
function snowLabel() {
  return settings.snowAmount < 0.34 ? "\u5C0F\u96EA" : settings.snowAmount < 0.67 ? "\u4E2D\u96EA" : "\u5927\u96EA";
}
function clockTick() {
  const date = /* @__PURE__ */ new Date();
  $("#clock").textContent = date.toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit", hour12: false });
  $("#clock").dateTime = date.toISOString();
  $("#calendar").textContent = date.toLocaleDateString("zh-CN", { month: "long", day: "numeric", weekday: "long" });
  updateMeta();
  const pillTime = $("#pill-time");
  if (pillTime) pillTime.textContent = $("#clock").textContent;
  syncAutoNight();
  syncMoonHint();
}
clockTick();
const clockTimer = setInterval(clockTick, 1e3);
applyWeather();
const dialog = $("#panel");
const requestedPanel = new URLSearchParams(location.search).get("panel");
if (["fish", "weather", "settings"].includes(requestedPanel)) requestAnimationFrame(() => openPanel(requestedPanel));
document.querySelectorAll("[data-panel]").forEach((b) => b.addEventListener("click", () => openPanel(b.dataset.panel)));
$(".close-panel").addEventListener("click", () => {
  var _a2, _b2;
  if (panelMode) {
    try {
      (_b2 = (_a2 = window.chrome) == null ? void 0 : _a2.webview) == null ? void 0 : _b2.postMessage("panel-close");
    } catch (e) {
    }
    return;
  }
  dialog.close();
});
dialog.addEventListener("click", (e) => {
  if (e.target === dialog) {
    const r = dialog.getBoundingClientRect();
    if (e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom) dialog.close();
  }
});
dialog.addEventListener("close", () => {
  var _a2;
  document.body.classList.remove("panel-scrim");
  activePanel = "";
  previewCanvas = null;
  previewFish = null;
  previewSprite = null;
  previewKey = "";
  compareWith = null;
  citySearchController == null ? void 0 : citySearchController.abort();
  (_a2 = $("#panel-toast")) == null ? void 0 : _a2.classList.remove("visible");
  armCardIdle();
});
function openPanel(type) {
  activePanel = type;
  previewCanvas = null;
  previewFish = null;
  const names = { fish: ["\u6211\u7684\u9526\u9CA4", "MEET YOUR LITTLE FRIENDS"], weather: ["\u6C60\u5858\u5929\u6C14", "EVERY WEATHER HAS ITS POETRY"], settings: ["\u6C60\u5858\u8BBE\u7F6E", "MAKE YOURSELF AT HOME"] };
  $("#panel-title").textContent = names[type][0];
  $("#panel-eyebrow").textContent = names[type][1];
  ({ fish: renderFish, weather: renderWeather, settings: renderSettings })[type]();
  if (!dialog.open) {
    if (panelMode || typeof dialog.showModal !== "function") dialog.show();
    else try {
      dialog.showModal();
    } catch (e) {
      document.body.classList.add("panel-scrim");
      dialog.show();
    }
  }
  if (type === "fish") ensureFrame();
}
function thumbnail(f, width2 = 120, height2 = 60) {
  const c = document.createElement("canvas");
  c.width = width2 * 2;
  c.height = height2 * 2;
  c.style.width = `${width2}px`;
  c.style.height = `${height2}px`;
  const context = c.getContext("2d");
  context.scale(2, 2);
  const s = Math.min(f.size * 0.95, width2 * 0.86 / 96);
  PondScene.drawKoi2D(context, __spreadProps(__spreadValues({}, f), { phase: 1 }), fishCanvas(f), sprites, width2 * 0.5 + 12 * s, height2 * 0.5 - 1.4 * s, -0.12, s, 0.35);
  return c;
}
function renderFish() {
  var _a2, _b2;
  const content = $("#panel-content");
  content.innerHTML = `<p class="description">\u4E3A\u4F60\u7684\u6C60\u5858\u6DFB\u4E00\u5C3E\u9526\u9CA4\u3002\u9009\u4E00\u79CD\u82B1\u8272\uFF0C\u53D6\u4E00\u4E2A\u597D\u540D\u5B57\u3002</p><div class="fish-preview"><canvas id="preview" width="880" height="290" aria-label="\u9526\u9CA4\u5916\u89C2\u9884\u89C8"></canvas><span class="preview-label">\u4E00\u9C7C\u4E00\u8272 \xB7 \u5404\u6709\u6B22\u559C</span><span class="preview-temper" id="preview-temper"></span></div><div class="form-row"><label>\u9526\u9CA4\u82B1\u8272</label><div class="palette">${PALETTES.map((p, i) => `<button type="button" class="swatch ${i === 0 ? "selected" : ""}" style="background:${p.spot}" data-palette="${i}" aria-label="${p.name}" aria-pressed="${i === 0}"></button>`).join("")}</div><span id="palette-name" class="small-note">\u7EA2\u767D</span></div><div class="form-row"><label for="fish-size">\u9526\u9CA4\u5927\u5C0F</label><input id="fish-size" type="range" min="${KOI_SIZE.min}" max="${KOI_SIZE.max}" step="0.05" value="${KOI_SIZE.initial}"/><button id="new-pattern" class="edit-fish">\u6362\u4E2A\u82B1\u7EB9 \u21BB</button></div><p class="small-note">\u9ED8\u8BA4\u5C55\u793A\u4E3A\u6700\u5927\u5C3A\u5BF8\uFF0C\u53EF\u5411\u5DE6\u8C03\u5C0F\u3002</p><div class="form-row paint-tools"><label for="paint-toggle">\u624B\u7ED8\u82B1\u7EB9</label><input id="paint-toggle" type="checkbox" aria-label="\u624B\u7ED8\u82B1\u7EB9"/><span class="small-note">\u5F00\u542F\u540E\u5728\u9C7C\u8EAB\u6D82\u753B</span><input id="paint-color" type="color" value="#bc5036" aria-label="\u753B\u7B14\u989C\u8272"/><button id="clear-paint" type="button" class="edit-fish">\u6E05\u9664</button></div><form id="add-fish-form"><div class="form-row"><label for="fish-name">\u7ED9\u5B83\u8D77\u540D</label><input id="fish-name" type="text" maxlength="12" placeholder="\u4F8B\u5982\uFF1A\u5C0F\u6EE1\u3001\u5982\u610F\u3001\u542C\u96E8" autocomplete="off"/></div><div class="form-actions"><span class="small-note">\u5B83\u4F1A\u8BB0\u4F4F\u4F60\u6295\u4E0B\u7684\u6BCF\u4E00\u7C92\u9C7C\u98DF</span><button class="primary" type="submit">\u653E\u5165\u6C60\u5858 \uFF0B</button></div></form><div class="collection-head"><h3>\u6211\u7684\u5C0F\u4F19\u4F34 <span id="collection-count" class="small-note"></span></h3><button class="edit-fish" id="restore-all" title="\u9526\u9CA4\u56DE\u5230\u521A\u6765\u65F6\u7684\u4F53\u578B">\u5168\u90E8\u8FD8\u539F\u4F53\u578B</button></div><p class="temper-legend"><span><b>\u8D2A</b>\u8D2A\u5403 \xB7 \u603B\u7B2C\u4E00\u4E2A\u51B2\u5230\u98DF</span><span><b>\u602F</b>\u80C6\u5C0F \xB7 \u4E00\u70B9\u52A8\u9759\u5C31\u8EB2\u5F00</span><span><b>\u72EC</b>\u72EC\u884C \xB7 \u559C\u6B22\u81EA\u5DF1\u5F85\u7740</span><span><b>\u4EB2</b>\u4EB2\u4EBA \xB7 \u7231\u51D1\u5728\u9C7C\u7FA4\u91CC</span></p><div class="fish-grid" id="fish-grid"></div><div class="collection-foot"><span class="small-note" id="week-eaten"></span><button class="edit-fish" id="open-memorial">\u66FE\u7ECF\u7684\u4F19\u4F34</button></div>`;
  previewFish = __spreadProps(__spreadValues({}, createFish(0)), { temper: createFish(simulation.fish.length).temper, palette: 0, angle: 0, size: KOI_SIZE.initial, marks: [] });
  previewCanvas = $("#preview");
  content.querySelectorAll("[data-palette]").forEach((b) => b.addEventListener("click", () => {
    previewFish.palette = Number(b.dataset.palette);
    content.querySelectorAll("[data-palette]").forEach((s) => {
      s.classList.toggle("selected", s === b);
      s.setAttribute("aria-pressed", s === b);
    });
    $("#palette-name").textContent = PALETTES[previewFish.palette].name;
  }));
  let painting = false;
  $("#paint-toggle").addEventListener("change", (e) => {
    previewFish.painting = e.target.checked;
    previewCanvas.style.cursor = previewFish.painting ? "crosshair" : "default";
  });
  $("#clear-paint").addEventListener("click", () => {
    previewFish.marks = [];
  });
  function brush(e) {
    if (!(previewFish == null ? void 0 : previewFish.painting) || !painting) return;
    const box = previewCanvas.getBoundingClientRect(), scale = previewFish.size * PREVIEW_K;
    const x = ((e.clientX - box.left) * previewCanvas.width / box.width - previewCanvas.width * 0.53) / scale, y = ((e.clientY - box.top) * previewCanvas.height / box.height - previewCanvas.height * 0.5) / scale;
    if (x < -32 || x > 32 || Math.abs(y) > 12) return;
    const mark = { x, y, r: 3, color: $("#paint-color").value };
    if (previewFish.marks.length < 400) previewFish.marks.push(mark);
  }
  previewCanvas.addEventListener("pointerdown", (e) => {
    painting = true;
    previewCanvas.setPointerCapture(e.pointerId);
    brush(e);
  });
  previewCanvas.addEventListener("pointermove", brush);
  previewCanvas.addEventListener("pointerup", () => painting = false);
  previewCanvas.addEventListener("pointercancel", () => painting = false);
  $("#fish-size").addEventListener("input", (e) => previewFish.size = clamp(Number(e.target.value), KOI_SIZE.min, KOI_SIZE.max));
  $("#new-pattern").addEventListener("click", () => previewFish.seed = Math.floor(Math.random() * 1e5));
  (_a2 = $("#open-memorial")) == null ? void 0 : _a2.addEventListener("click", () => renderMemorial());
  (_b2 = $("#restore-all")) == null ? void 0 : _b2.addEventListener("click", () => {
    const off = (f) => Math.abs(f.size - restoreTarget(f)) > 5e-3, grown = simulation.fish.filter(off);
    if (!grown.length) return toast("\u6240\u6709\u9C7C\u90FD\u5DF2\u56DE\u5230\u8FD8\u539F\u540E\u7684\u4F53\u578B");
    for (const f of grown) restoreBuild(f);
    persist();
    renderCollection();
    toast(`\u5DF2\u8FD8\u539F ${grown.length} \u5C3E\u9526\u9CA4\u7684\u4F53\u578B\uFF0C\u5403\u98DF\u8BB0\u5F55\u90FD\u8FD8\u5728`);
  });
  $("#add-fish-form").addEventListener("submit", (e) => {
    e.preventDefault();
    if (simulation.fish.length >= 60) return toast("\u6C60\u5858\u6700\u591A\u5BB9\u7EB3 60 \u5C3E\u9526\u9CA4");
    const f = __spreadProps(__spreadValues({}, createFish(simulation.fish.length)), { palette: previewFish.palette, size: clamp(previewFish.size, KOI_SIZE.min, KOI_SIZE.max), seed: previewFish.seed, marks: previewFish.marks.map((m) => __spreadValues({}, m)) });
    f.name = $("#fish-name").value.trim().slice(0, 12) || f.name;
    simulation.fish.push(f);
    simulation.confineFish(f);
    uploadSprites();
    $("#fish-name").value = "";
    updateMeta();
    persist();
    renderCollection();
    toast(`${f.name} \u5DF2\u6E38\u5165\u6C60\u5858`);
  });
  renderCollection();
  ensureFrame();
}
function syncPreviewTemper() {
  const el = $("#preview-temper");
  if (!el || !previewFish) return;
  el.textContent = `\u6027\u5B50\uFF1A${TEMPER_NAME[previewFish.temper] || "\u968F\u7F18"}`;
}
function renderCollection() {
  const grid = $("#fish-grid");
  if (!grid) return;
  const week = $("#week-eaten");
  if (week) week.textContent = `\u672C\u5468\u6C60\u4E2D\u5171\u5403\u4E86 ${weeklyEaten()} \u7C92`;
  $("#collection-count").textContent = `/ ${simulation.fish.length} \u5C3E`;
  if (previewFish) previewFish.temper = createFish(simulation.fish.length).temper;
  syncPreviewTemper();
  while (grid.firstChild) grid.removeChild(grid.firstChild);
  for (const f of simulation.fish) {
    const tile = document.createElement("div");
    tile.className = "fish-tile";
    const thumb = document.createElement("div");
    thumb.className = "fish-thumb";
    thumb.append(thumbnail(f));
    const since = f.lastMeal ? Date.now() - f.lastMeal : Infinity;
    const dot = document.createElement("b");
    dot.className = "state-dot";
    dot.dataset.state = since < 3e5 ? "fed" : since < 18e5 ? "ok" : "hungry";
    dot.title = since < 3e5 ? "\u521A\u5403\u8FC7" : since < 18e5 ? "\u8FD8\u4E0D\u592A\u997F" : "\u6709\u70B9\u997F\u4E86\uFF0C\u53BB\u5582\u4E00\u53E3\u5427";
    thumb.append(dot);
    thumb.title = "\u770B\u770B\u8FD9\u5C3E\u9C7C\u7684\u5C0F\u4F20";
    thumb.addEventListener("click", () => {
      if (compareWith && compareWith !== f) renderCompare(compareWith, f);
      else renderFishDetail(f);
    });
    const grow = document.createElement("div");
    grow.className = "grow-bar";
    grow.innerHTML = `<i style="width:${(Math.min(1, Math.log1p(Math.max(0, f.eaten - (f.growthBase || 0))) * 0.055 / 0.42) * 100).toFixed(1)}%"></i>`;
    grow.title = `\u5403\u8FC7 ${f.eaten} \u7C92`;
    const foot = document.createElement("div");
    foot.className = "fish-tile-foot";
    const name = document.createElement("span");
    name.textContent = f.name;
    const edit = document.createElement("button");
    edit.className = "edit-fish";
    edit.textContent = "\u6539\u540D";
    edit.setAttribute("aria-label", `\u7ED9${f.name}\u6539\u540D`);
    edit.addEventListener("click", () => {
      const input = document.createElement("input");
      input.type = "text";
      input.value = f.name;
      input.maxLength = 12;
      input.setAttribute("aria-label", "\u9526\u9CA4\u65B0\u540D\u5B57");
      input.style.cssText = "padding:5px;min-width:0;font-size:10px";
      name.replaceWith(input);
      edit.textContent = "\u4FDD\u5B58";
      edit.setAttribute("aria-label", `\u4FDD\u5B58${f.name}\u7684\u65B0\u540D\u5B57`);
      let done = false;
      const commit = () => {
        if (done) return;
        done = true;
        f.name = input.value.trim().slice(0, 12) || f.name;
        persist();
        renderCollection();
        toast("\u540D\u5B57\u5DF2\u4FDD\u5B58");
      };
      edit.onclick = commit;
      input.addEventListener("keydown", (e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          commit();
        }
        if (e.key === "Escape") {
          e.stopPropagation();
          renderCollection();
        }
      });
      input.focus();
      input.select();
    }, { once: true });
    const release = document.createElement("button");
    release.className = "edit-fish release-fish";
    release.textContent = "\u653E\u751F";
    release.setAttribute("aria-label", `\u653E\u751F${f.name}`);
    let armed = 0;
    release.addEventListener("click", () => {
      if (simulation.fish.length <= 1) return toast("\u6C60\u5858\u91CC\u81F3\u5C11\u7559\u4E00\u5C3E\u9526\u9CA4");
      if (!armed) {
        release.textContent = "\u786E\u8BA4\u653E\u751F";
        release.classList.add("armed");
        armed = setTimeout(() => {
          armed = 0;
          release.textContent = "\u653E\u751F";
          release.classList.remove("armed");
        }, 3e3);
        return;
      }
      clearTimeout(armed);
      releaseFish(f);
    });
    const temper = document.createElement("b");
    temper.className = "temper";
    temper.textContent = TEMPER_LABEL[f.temper] || "";
    temper.title = TEMPER_NAME[f.temper] || "";
    const label = document.createElement("span");
    label.className = "fish-tile-name";
    label.append(name, temper);
    const actions = document.createElement("span");
    actions.className = "fish-actions";
    actions.append(edit, release);
    foot.append(label, actions);
    tile.append(thumb, grow, foot);
    grid.append(tile);
  }
}
function weeklyEaten() {
  if (!daily || !daily.eaten) return 0;
  return Object.keys(daily.eaten).reduce((n, k) => n + (daily.eaten[k] || 0), 0);
}
function readMemorial() {
  try {
    const v = JSON.parse(localStorage.getItem("bichi-pond-memorial"));
    return Array.isArray(v) ? v : [];
  } catch (e) {
    return [];
  }
}
function addMemorial(entry) {
  const list = readMemorial();
  list.unshift(entry);
  try {
    localStorage.setItem("bichi-pond-memorial", JSON.stringify(list.slice(0, 50)));
  } catch (e) {
  }
}
function renderFishDetail(f) {
  previewCanvas = null;
  previewFish = null;
  previewSprite = null;
  previewKey = "";
  const born = f.born || null;
  const days = born ? Math.max(1, Math.ceil((Date.now() - born) / 864e5)) : null;
  const grew = f.baseSize > 0 ? Math.max(0, (f.size / f.baseSize - 1) * 100) : 0;
  const friend = f.friend ? simulation.fish.find((o) => o.id === f.friend) : null;
  const age = koiAge(f);
  $("#panel-title").textContent = f.name;
  $("#panel-eyebrow").textContent = "A KOI YOU RAISED";
  $("#panel-content").innerHTML = `<div class="koi-profile"><div class="profile-fish" id="profile-fish"></div><p class="profile-line">${PALETTES[f.palette].name} \xB7 ${TEMPER_NAME[f.temper] || "\u968F\u7F18"}</p><ul class="profile-stats">${days ? `<li><span>\u966A\u4F34</span><strong>${days} \u5929</strong></li>` : ""}${age ? `<li><span>\u5E74\u7EAA</span><strong>${AGE_NAME[age.stage]}</strong></li>` : ""}<li><span>\u5403\u4E0B</span><strong>${f.eaten} \u7C92</strong></li><li><span>\u4F53\u578B</span><strong>${grew >= 1 ? `\u6BD4\u6765\u65F6\u5927 ${grew.toFixed(0)}%` : "\u521A\u6765\u65F6\u7684\u6837\u5B50"}</strong></li>${friend ? `<li><span>\u5E38\u548C</span><strong>${friend.name} \u4E00\u8D77\u6E38</strong></li>` : '<li><span>\u5E38\u548C</span><strong class="muted">\u8FD8\u6CA1\u770B\u51FA\u6765\uFF0C\u591A\u966A\u5B83\u4EEC\u6E38\u4E00\u4F1A\u513F</strong></li>'}${f.marks && f.marks.length ? "<li><span>\u8EAB\u4E0A</span><strong>\u6709\u4F60\u753B\u7684\u7EB9</strong></li>" : ""}</ul><div class="profile-actions"><button class="edit-fish" id="profile-back">\u2190 \u56DE\u5230\u5C0F\u4F19\u4F34</button><button class="edit-fish" id="profile-find">\u5728\u6C60\u4E2D\u627E\u5B83</button><button class="edit-fish" id="profile-compare">\u548C\u4E00\u5C3E\u6BD4\u4E00\u6BD4</button><button class="edit-fish" id="profile-restore">\u8FD8\u539F\u4F53\u578B</button><button class="edit-fish release-fish" id="profile-release">\u653E\u751F</button></div></div>`;
  $("#profile-fish").append(thumbnail(f, 300, 168));
  $("#profile-back").addEventListener("click", () => {
    $("#panel-title").textContent = "\u6211\u7684\u9526\u9CA4";
    $("#panel-eyebrow").textContent = "MEET YOUR LITTLE FRIENDS";
    renderFish();
  });
  $("#profile-find").addEventListener("click", () => {
    var _a2, _b2, _c2;
    if (panelMode && ((_a2 = window.chrome) == null ? void 0 : _a2.webview)) {
      try {
        window.chrome.webview.postMessage("panel-find:" + f.id);
      } catch (e) {
      }
    } else if (scene) {
      scene.highlight = { id: f.id, until: scene.time + 5 };
    }
    if (panelMode) {
      try {
        (_c2 = (_b2 = window.chrome) == null ? void 0 : _b2.webview) == null ? void 0 : _c2.postMessage("panel-close");
      } catch (e) {
      }
    } else dialog.close();
  });
  $("#profile-compare").addEventListener("click", () => {
    compareWith = f;
    renderFish();
    toast(`\u518D\u70B9\u4E00\u5C3E\u9C7C\uFF0C\u548C\u300C${f.name}\u300D\u6BD4\u4E00\u6BD4`);
  });
  $("#profile-restore").addEventListener("click", () => {
    if (f.size <= f.baseSize + 5e-3) return toast(`\u300C${f.name}\u300D\u5DF2\u7ECF\u662F\u521A\u6765\u65F6\u7684\u4F53\u578B`);
    restoreBuild(f);
    persist();
    renderFishDetail(f);
    toast(`\u300C${f.name}\u300D\u56DE\u5230\u4E86\u521A\u6765\u65F6\u7684\u6837\u5B50\uFF0C\u4E4B\u540E\u5403\u98DF\u4F1A\u91CD\u65B0\u8BA9\u5B83\u957F\u5927`);
  });
  $("#profile-release").addEventListener("click", () => {
    if (simulation.fish.length <= 1) return toast("\u6C60\u5858\u91CC\u81F3\u5C11\u7559\u4E00\u5C3E\u9526\u9CA4");
    releaseFish(f);
  });
}
function restoreTarget(f) {
  return f.baseSize;
}
function restoreBuild(f) {
  f.size = restoreTarget(f);
  f.growthBase = f.eaten;
}
function renderCompare(a, b) {
  previewCanvas = null;
  previewFish = null;
  previewSprite = null;
  previewKey = "";
  const grew = (f) => {
    const g = f.baseSize > 0 ? (f.size / f.baseSize - 1) * 100 : 0;
    return g >= 1 ? "+" + g.toFixed(0) + "%" : "\u521A\u6765";
  };
  const ageOf = (f) => {
    const g = koiAge(f);
    return g ? g.days + " \u5929" : null;
  };
  $("#panel-title").textContent = "\u6BD4\u4E00\u6BD4";
  $("#panel-eyebrow").textContent = "SIDE BY SIDE";
  $("#panel-content").innerHTML = `<div class="koi-compare"><div class="cmp-head"><span>${a.name}</span><span>${b.name}</span></div><div class="cmp-fish"><span id="cmp-a"></span><span id="cmp-b"></span></div><ul class="cmp-stats"><li><span>${PALETTES[a.palette].name}</span><em>\u82B1\u8272</em><span>${PALETTES[b.palette].name}</span></li><li><span>${TEMPER_LABEL[a.temper] || "\u2014"}</span><em>\u6027\u5B50</em><span>${TEMPER_LABEL[b.temper] || "\u2014"}</span></li><li><span>${a.eaten} \u7C92</span><em>\u5403\u4E0B</em><span>${b.eaten} \u7C92</span></li><li><span>${grew(a)}</span><em>\u4F53\u578B</em><span>${grew(b)}</span></li><li><span>${ageOf(a) || "\u2014"}</span><em>\u5E74\u7EAA</em><span>${ageOf(b) || "\u2014"}</span></li></ul><div class="profile-actions"><button class="edit-fish" id="cmp-back">\u2190 \u56DE\u5230\u5C0F\u4F19\u4F34</button></div></div>`;
  $("#cmp-a").append(thumbnail(a, 150, 84));
  $("#cmp-b").append(thumbnail(b, 150, 84));
  $("#cmp-back").addEventListener("click", () => {
    compareWith = null;
    $("#panel-title").textContent = "\u6211\u7684\u9526\u9CA4";
    $("#panel-eyebrow").textContent = "MEET YOUR LITTLE FRIENDS";
    renderFish();
  });
}
function renderMemorial() {
  previewCanvas = null;
  previewFish = null;
  previewSprite = null;
  previewKey = "";
  const list = readMemorial();
  $("#panel-title").textContent = "\u66FE\u7ECF\u7684\u4F19\u4F34";
  $("#panel-eyebrow").textContent = "THOSE WHO SWAM ON";
  const back = '<div class="profile-actions"><button class="edit-fish" id="mem-back">\u2190 \u56DE\u5230\u5C0F\u4F19\u4F34</button></div>';
  $("#panel-content").innerHTML = list.length ? `<p class="description">\u4ECE\u8FD9\u91CC\u6E38\u8D70\u7684\u9C7C\uFF0C\u90FD\u7559\u4E86\u4E2A\u540D\u5B57\u3002</p><ul class="memorial-list">${list.map((m) => `<li><span class="mem-name">${m.name}</span><span class="mem-meta">${m.palette !== void 0 && PALETTES[m.palette] ? PALETTES[m.palette].name + " \xB7 " : ""}${m.days ? `\u966A\u4F34 ${m.days} \u5929 \xB7 ` : ""}\u5403\u4E86 ${m.eaten || 0} \u7C92${m.marks ? " \xB7 \u8EAB\u4E0A\u6709\u4F60\u7684\u7EB9" : ""}</span></li>`).join("")}</ul>${back}` : `<p class="description">\u8FD8\u6CA1\u6709\u9C7C\u79BB\u5F00\u8FC7\u3002</p>${back}`;
  $("#mem-back").addEventListener("click", () => {
    $("#panel-title").textContent = "\u6211\u7684\u9526\u9CA4";
    $("#panel-eyebrow").textContent = "MEET YOUR LITTLE FRIENDS";
    renderFish();
  });
}
function releaseFish(f) {
  const i = simulation.fish.indexOf(f);
  if (i < 0 || simulation.fish.length <= 1) return;
  if (scene) {
    scene.drop(f.x * width, f.y * height, 26 * scene.scale, 0.85);
    scene.wakes.delete(f);
  }
  addMemorial({ name: f.name, palette: f.palette, temper: f.temper, days: (() => {
    const a = koiAge(f);
    return a ? a.days : null;
  })(), eaten: f.eaten, marks: !!(f.marks && f.marks.length), at: Date.now() });
  simulation.fish.splice(i, 1);
  simulation.fish.forEach((g, j) => {
    if (j >= i) g.spriteReady = false;
  });
  uploadSprites();
  updateMeta();
  persist();
  if ($("#fish-grid")) renderCollection();
  else {
    $("#panel-title").textContent = "\u6211\u7684\u9526\u9CA4";
    $("#panel-eyebrow").textContent = "MEET YOUR LITTLE FRIENDS";
    renderFish();
  }
  toast(`\u300C${f.name}\u300D\u6E38\u5411\u4E86\u66F4\u8FDC\u7684\u6C34\u9762`);
}
function renderWeather() {
  $("#panel-content").innerHTML = `<p class="description">\u6625\u770B\u7E41\u82B1\uFF0C\u590F\u542C\u8749\u9E23\uFF0C\u79CB\u8D4F\u7EA2\u53F6\uFF0C\u51AC\u5019\u843D\u96EA\u3002</p><h3 class="season-heading">\u6C60\u5858\u56DB\u5B63</h3><div class="season-options" role="group" aria-label="\u6C60\u5858\u5B63\u8282">${Object.entries(SEASONS).map(([v, s]) => `<button type="button" class="season-option ${settings.season === v ? "selected" : ""}" data-season="${v}" aria-label="${s.name}\u5B63" aria-pressed="${settings.season === v}"><img src="${s.thumbnail}" alt="" decoding="sync"/><span>${s.name}</span><small>${s.title}</small></button>`).join("")}</div><p class="small-note season-note" id="season-note" role="status">${pendingSeason ? "\u6B63\u5728\u5207\u6362\u666F\u8272\u2026" : "\u5207\u6362\u5B63\u8282\u4F1A\u6362\u4E0A\u5BF9\u5E94\u666F\u8272\u4E0E\u5929\u6C14\uFF0C\u6674\u96E8\u4ECD\u53EF\u5355\u72EC\u8C03\u6574\u3002"}</p><h3>\u6B64\u523B\u5929\u6C14</h3><div class="weather-options">${[["sunny", "\u6674\u65E5", "sun"], ["cloudy", "\u591A\u4E91", "cloudy"], ["rain", "\u4E0B\u96E8", "rain"], ["snow", "\u843D\u96EA", "snow"]].map(([v, n, i]) => `<button class="weather-option ${settings.weather === v ? "selected" : ""}" data-weather="${v}" aria-pressed="${settings.weather === v}">${icon(i)}<span>${n}</span></button>`).join("")}</div><div class="setting-row"><div>\u96E8\u91CF<small id="rain-note">${rainLabel()} \xB7 \u4E0B\u96E8\u65F6\u751F\u6548\uFF0C\u8DDF\u968F\u57CE\u5E02\u5929\u6C14\u65F6\u81EA\u52A8\u8C03\u6574</small></div><input id="rain-amount" type="range" aria-label="\u96E8\u91CF" min="0" max="1" step="0.05" value="${settings.rainAmount}"/></div><div class="setting-row"><div>\u96EA\u91CF<small id="snow-note">${snowLabel()} \xB7 \u843D\u96EA\u65F6\u751F\u6548\uFF0C\u5CB8\u8FB9\u4F1A\u6E10\u6E10\u79EF\u96EA</small></div><input id="snow-amount" type="range" aria-label="\u96EA\u91CF" min="0" max="1" step="0.05" value="${settings.snowAmount}"/></div><div class="setting-row"><div>\u6708\u4E0B\u89C2\u9C7C<small>\u591C\u8272\u91CC\uFF0C\u6C60\u4E2D\u5012\u6620\u4ECA\u591C\u7684\u6708\u4EAE\uFF1B\u8DDF\u968F\u57CE\u5E02\u5929\u6C14\u65F6\uFF0C\u6309\u5F53\u5730\u65E5\u843D\u6162\u6162\u5165\u591C</small></div><input id="night" type="checkbox" aria-label="\u6708\u4E0B\u89C2\u9C7C" ${settings.night ? "checked" : ""}/></div><div class="setting-row"><div>\u8DDF\u968F\u57CE\u5E02\u5929\u6C14<small>\u6BCF 15 \u5206\u949F\u540C\u6B65\u5F53\u5730\u5B63\u8282\u3001\u6674\u96E8\u96EA\u4E0E\u65E5\u51FA\u65E5\u843D</small></div><input id="auto-weather" type="checkbox" aria-label="\u8DDF\u968F\u57CE\u5E02\u5929\u6C14" ${settings.autoWeather ? "checked" : ""}/></div><h3>\u57CE\u5E02\u5929\u6C14</h3><form id="city-form" class="form-row"><input id="city-input" aria-label="\u57CE\u5E02\u540D\u79F0" type="text" maxlength="80" placeholder="\u8F93\u5165\u57CE\u5E02\uFF0C\u5982\u5317\u4EAC\u3001\u676D\u5DDE\u3001Shanghai" required/><button class="secondary" type="submit">\u67E5\u8BE2</button></form><div id="city-results" class="city-results" aria-live="polite"></div><div class="weather-info" id="weather-info"></div><div class="weather-retry-row"><button type="button" class="edit-fish" id="weather-retry" hidden>\u91CD\u65B0\u83B7\u53D6\u5929\u6C14</button></div><p class="dialog-footer">\u57CE\u5E02\u67E5\u8BE2\u4EC5\u53D1\u9001\u57CE\u5E02\u540D\u79F0\uFF0C\u5929\u6C14\u67E5\u8BE2\u4F7F\u7528\u6240\u9009\u57CE\u5E02\u5750\u6807\u3002<br>\u5929\u6C14\u6570\u636E\u7531 <a href="https://open-meteo.com/" target="_blank" rel="noopener">Open-Meteo</a> \u63D0\u4F9B\uFF0C\u65E0\u9700 API \u5BC6\u94A5\u3002</p>`;
  updateWeatherInfo();
  $("#panel-content").querySelectorAll("[data-season]").forEach((b) => b.addEventListener("click", () => selectSeason(b.dataset.season)));
  $("#panel-content").querySelectorAll("[data-weather]").forEach((b) => b.addEventListener("click", () => {
    settings.weather = b.dataset.weather;
    settings.autoWeather = false;
    weatherRequest++;
    persist();
    applyWeather();
    renderWeather();
  }));
  $("#night").addEventListener("change", (e) => {
    settings.night = e.target.checked;
    applyWeather();
    persist();
    if (settings.autoWeather && sunTimes) toast(e.target.checked ? "\u5DF2\u624B\u52A8\u8FDB\u5165\u6708\u4E0B\u89C2\u9C7C\uFF1B\u4E0B\u4E00\u6B21\u65E5\u51FA\u540E\u4F1A\u81EA\u52A8\u56DE\u5230\u767D\u5929" : "\u5DF2\u624B\u52A8\u56DE\u5230\u767D\u5929\uFF1B\u4E0B\u4E00\u6B21\u65E5\u843D\u65F6\u4F1A\u81EA\u52A8\u5165\u591C");
  });
  $("#rain-amount").addEventListener("input", (e) => {
    settings.rainAmount = Number(e.target.value);
    $("#rain-note").firstChild.textContent = `${rainLabel()} \xB7 \u4E0B\u96E8\u65F6\u751F\u6548\uFF0C\u8DDF\u968F\u57CE\u5E02\u5929\u6C14\u65F6\u81EA\u52A8\u8C03\u6574`;
    applyWeather();
    scheduleSave();
  });
  $("#snow-amount").addEventListener("input", (e) => {
    settings.snowAmount = Number(e.target.value);
    $("#snow-note").firstChild.textContent = `${snowLabel()} \xB7 \u843D\u96EA\u65F6\u751F\u6548\uFF0C\u5CB8\u8FB9\u4F1A\u6E10\u6E10\u79EF\u96EA`;
    applyWeather();
    scheduleSave();
  });
  $("#auto-weather").addEventListener("change", (e) => {
    if (e.target.checked && !settings.location) {
      e.target.checked = false;
      toast("\u5148\u67E5\u8BE2\u5E76\u9009\u62E9\u4E00\u4E2A\u57CE\u5E02");
      $("#city-input").focus();
      return;
    }
    settings.autoWeather = e.target.checked;
    if (!settings.autoWeather) weatherRequest++;
    else {
      weatherFailures = 0;
      weatherError = null;
      clearTimeout(weatherRetryTimer);
      weatherRetryTimer = 0;
    }
    persist();
    applyWeather();
    if (settings.autoWeather) fetchWeather(true);
    updateWeatherInfo();
  });
  $("#city-form").addEventListener("submit", searchCity);
  $("#weather-retry").addEventListener("click", () => {
    clearTimeout(weatherRetryTimer);
    weatherRetryTimer = 0;
    weatherFailures = 0;
    fetchWeather(true);
  });
}
const WEATHER_TIMEOUT = 2e4, CITY_TIMEOUT = 2e4, WEATHER_RETRY = [6e4, 15e4, 6e5];
const WEATHER_FRESH = 15 * 6e4, WEATHER_CACHE = "bichi-pond-sky-v1";
const WEATHER_REASON = { timeout: "\u5929\u6C14\u670D\u52A1\u6CA1\u5E94\u7B54", busy: "\u5929\u6C14\u670D\u52A1\u6B64\u523B\u8BF7\u6C42\u592A\u591A", data: "\u5929\u6C14\u6570\u636E\u4E0D\u5B8C\u6574", bad: "\u8FD9\u6B21\u67E5\u8BE2\u88AB\u56DE\u7EDD\u4E86", http: "\u5929\u6C14\u670D\u52A1\u6682\u65F6\u51FA\u9519", network: "\u7F51\u7EDC\u6CA1\u8FDE\u4E0A" };
let weatherError = null, weatherUpdatedAt = 0, weatherLoading = false, weatherAttempt = 0, weatherFailures = 0, weatherRetryTimer = 0, weatherInFlight = false;
function timeLabel(stamp) {
  return stamp ? new Date(stamp).toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit", hour12: false }) : "";
}
function timeoutSignal(ms) {
  if (typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function") return AbortSignal.timeout(ms);
  if (typeof AbortController === "undefined") return void 0;
  const controller = new AbortController();
  setTimeout(() => controller.abort(), ms);
  return controller.signal;
}
function cancellable() {
  return typeof AbortController !== "undefined" ? new AbortController() : { signal: void 0, abort() {
  } };
}
function weatherKind(error) {
  const status = Number(error == null ? void 0 : error.status) || 0;
  if (status === 429) return "busy";
  if (status >= 500) return "http";
  if (status >= 400) return "bad";
  if ((error == null ? void 0 : error.name) === "TimeoutError" || (error == null ? void 0 : error.name) === "AbortError") return "timeout";
  if ((error == null ? void 0 : error.message) === "shape") return "data";
  return "network";
}
function readSky() {
  try {
    const sky = JSON.parse(localStorage.getItem(WEATHER_CACHE));
    if (!sky || !Number.isFinite(sky.at) || !sky.current || !Number.isFinite(sky.current.temperature_2m)) return null;
    if (Date.now() - sky.at > 12 * 36e5) return null;
    return sky;
  } catch (e) {
    return null;
  }
}
function writeSky(data, location2, at) {
  try {
    localStorage.setItem(WEATHER_CACHE, JSON.stringify({ at, name: location2.name, latitude: location2.latitude, longitude: location2.longitude, current: data.current, daily: data.daily, utc_offset_seconds: data.utc_offset_seconds }));
  } catch (e) {
  }
}
function hydrateSky() {
  if (!settings.autoWeather || !settings.location) return false;
  const sky = readSky();
  if (!sky || Math.abs(sky.latitude - settings.location.latitude) > 1e-4 || Math.abs(sky.longitude - settings.location.longitude) > 1e-4) return false;
  weatherData = sky.current;
  weatherUpdatedAt = sky.at;
  weatherError = null;
  sunTimes = sunStamps(sky.daily, sky.utc_offset_seconds);
  syncAutoNight();
  applyWeather(false);
  return true;
}
function updateWeatherInfo() {
  var _a2;
  const box = $("#weather-info");
  if (!box) return;
  const retry = $("#weather-retry");
  if (retry) retry.hidden = !(settings.location && settings.autoWeather);
  if (!settings.location) {
    box.textContent = "\u5F53\u524D\u4E3A\u624B\u52A8\u5929\u6C14\u3002\u67E5\u8BE2\u57CE\u5E02\u540E\uFF0C\u9009\u62E9\u641C\u7D22\u7ED3\u679C\u5373\u53EF\u5F00\u542F\u5B9E\u65F6\u8054\u52A8\u3002";
    return;
  }
  const name = settings.location.name, temperature = weatherData ? `${Math.round(weatherData.temperature_2m)}\xB0C` : "";
  if (!settings.autoWeather) {
    box.textContent = weatherData ? `${name} \xB7 ${temperature} \xB7 \u672A\u5F00\u542F\u5929\u6C14\u8054\u52A8` : `\u5DF2\u9009\u62E9 ${name} \xB7 \u5929\u6C14\u8054\u52A8\u672A\u5F00\u542F`;
    return;
  }
  if (weatherLoading) {
    box.textContent = `${name} \xB7 ${temperature ? `${temperature} \xB7 ` : ""}\u6B63\u5728\u83B7\u53D6\u5B9E\u65F6\u5929\u6C14${weatherAttempt > 1 ? `\uFF08\u7B2C ${weatherAttempt} \u6B21\u5C1D\u8BD5\uFF09` : ""}\u2026`;
    return;
  }
  if (weatherError) {
    const kept = weatherData ? ` \xB7 \u5148\u7559\u7740 ${timeLabel(weatherUpdatedAt)} \u7684\u5929\u6C14` : "";
    box.textContent = `${name} \xB7 ${WEATHER_REASON[weatherError] || "\u540C\u6B65\u5931\u8D25"}${kept} \xB7 \u7A0D\u540E\u81EA\u52A8\u91CD\u8BD5`;
    return;
  }
  if (!weatherData) {
    box.textContent = `\u5DF2\u9009\u62E9 ${name} \xB7 \u6B63\u5728\u83B7\u53D6\u5B9E\u65F6\u5929\u6C14\u2026`;
    return;
  }
  const sun = ((_a2 = sunTimes == null ? void 0 : sunTimes.label) == null ? void 0 : _a2.set) ? ` \xB7 \u65E5\u51FA ${sunTimes.label.rise} \xB7 \u65E5\u843D ${sunTimes.label.set}` : "";
  box.textContent = `${name} \xB7 ${temperature} \xB7 \u98CE\u901F ${weatherData.wind_speed_10m} km/h${sun} \xB7 ${timeLabel(weatherUpdatedAt)} \u540C\u6B65`;
}
function sunStamps(daily2, offsetSeconds) {
  var _a2, _b2, _c2;
  const offset = (Number(offsetSeconds) || 0) * 1e3, toTime = (value) => {
    const stamp = Date.parse(value + "Z");
    return Number.isFinite(stamp) ? stamp - offset : null;
  };
  const rises = ((daily2 == null ? void 0 : daily2.sunrise) || []).map(toTime).filter(Number.isFinite), sets = ((daily2 == null ? void 0 : daily2.sunset) || []).map(toTime).filter(Number.isFinite);
  return rises.length && sets.length ? { rise: rises[0], set: sets[0], nextRise: (_a2 = rises[1]) != null ? _a2 : null, label: { rise: (((_b2 = daily2 == null ? void 0 : daily2.sunrise) == null ? void 0 : _b2[0]) || "").slice(11, 16), set: (((_c2 = daily2 == null ? void 0 : daily2.sunset) == null ? void 0 : _c2[0]) || "").slice(11, 16) } } : null;
}
function moonWindow() {
  if (!sunTimes) return null;
  const now = Date.now(), set = sunTimes.set, rise = sunTimes.rise, next = sunTimes.nextRise;
  if (!Number.isFinite(set) || !Number.isFinite(rise)) return null;
  if (now >= set) return Number.isFinite(next) && next > set ? [set, next] : null;
  if (now < rise) return [set - 864e5, rise];
  return null;
}
function applyWeatherData(data, location2, at = Date.now()) {
  writeSky(data, location2, at);
  sunTimes = sunStamps(data.daily, data.utc_offset_seconds);
  weatherData = data.current;
  weatherError = null;
  weatherUpdatedAt = at;
  weatherFailures = 0;
  clearTimeout(weatherRetryTimer);
  weatherRetryTimer = 0;
  settings.weather = weatherFromCode(weatherData.weather_code);
  const localTime = new Date(weatherData.time), season = seasonFromMonth(localTime.getMonth(), location2.latitude < 0);
  if (Object.prototype.hasOwnProperty.call(SEASONS, season) && settings.season !== season) {
    settings.season = season;
    settings.weather = SEASONS[season].weather;
  }
  if (settings.weather === "rain" && Number.isFinite(weatherData.precipitation)) settings.rainAmount = clamp(0.15 + weatherData.precipitation / 8, 0.15, 1);
  if (settings.weather === "snow" && Number.isFinite(weatherData.snowfall)) settings.snowAmount = clamp(0.2 + weatherData.snowfall / 1.5, 0.2, 1);
  syncAutoNight();
  applyWeather();
  persist();
}
function searchCity(e) {
  return __async(this, null, function* () {
    var _a2;
    e.preventDefault();
    const query = $("#city-input").value.trim();
    if (!query) return;
    const results = $("#city-results"), button = $("#city-form button");
    citySearchController == null ? void 0 : citySearchController.abort();
    const controller = cancellable();
    citySearchController = controller;
    const current = () => citySearchController === controller;
    let timedOut = false;
    const timeout = setTimeout(() => {
      timedOut = true;
      controller.abort();
    }, CITY_TIMEOUT);
    button.disabled = true;
    button.textContent = "\u67E5\u8BE2\u4E2D";
    results.textContent = "\u6B63\u5728\u5BFB\u627E\u57CE\u5E02\u2026";
    try {
      const response = yield fetch(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(query)}&count=5&language=zh&format=json`, { signal: controller.signal, cache: "no-store" });
      if (!response.ok) throw Object.assign(Error(`http ${response.status}`), { status: response.status });
      const data = yield response.json();
      if (!current() || !results.isConnected) return;
      while (results.firstChild) results.removeChild(results.firstChild);
      if (!((_a2 = data.results) == null ? void 0 : _a2.length)) {
        results.textContent = "\u6CA1\u6709\u627E\u5230\u8FD9\u4E2A\u57CE\u5E02\uFF0C\u8BD5\u8BD5\u57CE\u5E02\u62FC\u97F3\u6216\u82F1\u6587\u540D\u79F0\u3002";
        return;
      }
      for (const place of data.results) {
        const b = document.createElement("button");
        b.className = "city-result";
        b.textContent = `${place.name} \xB7 ${place.admin1 || ""} ${place.country || ""}`;
        b.addEventListener("click", () => {
          settings.location = { name: place.name, latitude: place.latitude, longitude: place.longitude };
          settings.autoWeather = true;
          weatherData = null;
          sunTimes = null;
          autoNightState = null;
          weatherError = null;
          weatherFailures = 0;
          clearTimeout(weatherRetryTimer);
          weatherRetryTimer = 0;
          weatherRequest++;
          persist();
          applyWeather();
          renderWeather();
          fetchWeather(true);
        });
        results.append(b);
      }
    } catch (error) {
      if (!current() || !results.isConnected) return;
      results.textContent = timedOut ? "\u67E5\u8BE2\u8D85\u65F6\u4E86\uFF0C\u7F51\u7EDC\u4F3C\u4E4E\u4E0D\u592A\u901A\u7545\uFF0C\u7A0D\u540E\u518D\u8BD5\u4E00\u6B21\u3002" : (error == null ? void 0 : error.status) === 429 ? "\u67E5\u8BE2\u592A\u9891\u7E41\u4E86\uFF0C\u7B49\u4E00\u4F1A\u513F\u518D\u8BD5\u3002" : "\u57CE\u5E02\u67E5\u8BE2\u5931\u8D25\uFF0C\u8BF7\u68C0\u67E5\u7F51\u7EDC\u540E\u91CD\u8BD5\u3002\u4ECD\u53EF\u4F7F\u7528\u4E0A\u65B9\u7684\u624B\u52A8\u5929\u6C14\u3002";
    } finally {
      clearTimeout(timeout);
      if (current() && button.isConnected) {
        button.disabled = false;
        button.textContent = "\u67E5\u8BE2";
      }
    }
  });
}
function weatherCall(location2) {
  return __async(this, null, function* () {
    var _a2, _b2, _c2;
    const response = yield fetch(`https://api.open-meteo.com/v1/forecast?latitude=${location2.latitude}&longitude=${location2.longitude}&current=temperature_2m,weather_code,wind_speed_10m,precipitation,snowfall&daily=sunrise,sunset&forecast_days=2&timezone=auto`, { signal: timeoutSignal(WEATHER_TIMEOUT), cache: "no-store" });
    if (!response.ok) {
      let reason = "";
      try {
        reason = (yield response.text()).slice(0, 120);
      } catch (e) {
      }
      throw Object.assign(Error(`http ${response.status}`), { status: response.status, reason });
    }
    const data = yield response.json();
    if (!Number.isFinite((_a2 = data == null ? void 0 : data.current) == null ? void 0 : _a2.temperature_2m) || !Number.isFinite((_b2 = data == null ? void 0 : data.current) == null ? void 0 : _b2.weather_code) || !((_c2 = data == null ? void 0 : data.current) == null ? void 0 : _c2.time)) throw Error("shape");
    return data;
  });
}
function fetchWeather(force = false) {
  return __async(this, null, function* () {
    if (!settings.autoWeather || !settings.location) return false;
    if (weatherInFlight && !force) return false;
    const request = ++weatherRequest, location2 = __spreadValues({}, settings.location);
    weatherLoading = true;
    weatherInFlight = true;
    updateWeatherInfo();
    let kind = "network";
    try {
      for (let attempt = 0; attempt < 3; attempt++) {
        if (request !== weatherRequest || !settings.autoWeather) return false;
        weatherAttempt = attempt + 1;
        if (attempt > 0) updateWeatherInfo();
        try {
          const data = yield weatherCall(location2);
          if (request !== weatherRequest || !settings.autoWeather) return false;
          weatherLoading = false;
          weatherAttempt = 0;
          try {
            applyWeatherData(data, location2);
            if (activePanel === "weather") renderWeather();
          } catch (error) {
            console.warn("\u5929\u6C14\u5DF2\u53D6\u56DE\uFF0C\u754C\u9762\u66F4\u65B0\u65F6\u51FA\u9519", error);
          }
          return true;
        } catch (error) {
          if (request !== weatherRequest || !settings.autoWeather) return false;
          kind = weatherKind(error);
          if (error == null ? void 0 : error.reason) console.info("\u5929\u6C14\u670D\u52A1\u56DE\u7EDD\u4E86\u8FD9\u6B21\u8BF7\u6C42\uFF1A", error.reason);
          if (kind === "busy" || kind === "bad" || kind === "data") break;
          if (attempt < 2) yield new Promise((resolve) => setTimeout(resolve, 700 * (attempt + 1)));
        }
      }
      if (request !== weatherRequest) return false;
      weatherLoading = false;
      weatherAttempt = 0;
      weatherError = kind;
      weatherFailures++;
      const note = $("#weather-note");
      if (note) note.textContent = "\u5929\u6C14\u540C\u6B65\u5931\u8D25 \xB7 \u4FDD\u7559\u5F53\u524D\u5929\u6C14";
      updateWeatherInfo();
      if (weatherFailures === 1) toast(kind === "timeout" ? "\u5929\u6C14\u670D\u52A1\u6CA1\u5E94\u7B54\uFF0C\u5148\u7559\u7740\u5F53\u524D\u5929\u6C14\uFF0C\u7A0D\u540E\u81EA\u52A8\u91CD\u8BD5" : kind === "bad" ? "\u8FD9\u6B21\u5929\u6C14\u67E5\u8BE2\u6CA1\u88AB\u63A5\u53D7\uFF0C\u6362\u4E00\u4E2A\u57CE\u5E02\u518D\u8BD5\u8BD5" : "\u5B9E\u65F6\u5929\u6C14\u6682\u4E0D\u53EF\u7528\uFF0C\u5DF2\u4FDD\u7559\u5F53\u524D\u5929\u6C14\uFF0C\u7A0D\u540E\u81EA\u52A8\u91CD\u8BD5");
      clearTimeout(weatherRetryTimer);
      weatherRetryTimer = kind === "bad" ? 0 : setTimeout(() => {
        weatherRetryTimer = 0;
        fetchWeather();
      }, WEATHER_RETRY[Math.min(weatherFailures - 1, WEATHER_RETRY.length - 1)]);
      return false;
    } finally {
      weatherInFlight = false;
      if (!settings.autoWeather) {
        weatherLoading = false;
        weatherAttempt = 0;
      }
    }
  });
}
function weatherWake(minGap = 0) {
  if (!settings.autoWeather || !settings.location || document.hidden) return false;
  if (minGap && weatherUpdatedAt && Date.now() - weatherUpdatedAt < minGap) return false;
  weatherFailures = 0;
  weatherError = null;
  clearTimeout(weatherRetryTimer);
  weatherRetryTimer = 0;
  fetchWeather();
  return true;
}
hydrateSky();
const weatherTimer = setInterval(fetchWeather, 15 * 60 * 1e3);
if (settings.autoWeather) fetchWeather();
addEventListener("online", () => weatherWake(0));
addEventListener("focus", () => weatherWake(WEATHER_FRESH));
addEventListener("pageshow", (event) => {
  if (event.persisted) weatherWake(WEATHER_FRESH);
});
document.addEventListener("visibilitychange", () => {
  if (!document.hidden) weatherWake(WEATHER_FRESH);
});
function renderSettings() {
  var _a2, _b2, _c2;
  $("#panel-content").innerHTML = `<p class="description">\u628A\u8FD9\u65B9\u5C0F\u5929\u5730\uFF0C\u8C03\u6210\u4F60\u559C\u6B22\u7684\u6A21\u6837\u3002</p><div class="setting-row"><div>\u6E38\u52A8\u901F\u5EA6<small>\u6162\u4E00\u70B9\uFF0C\u4E5F\u662F\u4E00\u79CD\u751F\u6D3B</small></div><input id="swim-speed" type="range" aria-label="\u6E38\u52A8\u901F\u5EA6" min="0.3" max="2" step="0.1" value="${settings.speed}"/></div>${[["turtles", "\u5C0F\u4E4C\u9F9F", "\u4E24\u4F4D\u6162\u60A0\u60A0\u7684\u6C60\u5858\u4F4F\u5BA2"], ["crabs", "\u5C0F\u8783\u87F9", "\u5728\u6C60\u8FB9\u77F3\u5934\u4E0A\u6A2A\u7740\u8D70\uFF0C\u4E00\u6709\u52A8\u9759\u5C31\u94BB\u8FDB\u6C34\u91CC"], ["butterflies", "\u8774\u8776\u4E0E\u873B\u8713", "\u6625\u590F\u79CB\u968F\u5B63\u8282\u51FA\u73B0\uFF0C\u51AC\u5B63\u9690\u85CF\uFF1B\u590F\u591C\u8424\u706B\u70B9\u70B9"], ["names", "\u663E\u793A\u9526\u9CA4\u540D\u5B57", "\u5728\u6C34\u9762\u8BA4\u51FA\u4F60\u7684\u6BCF\u4E00\u4F4D\u670B\u53CB"], ["chat", "\u597D\u53CB\u5BF9\u8BDD", "\u4E24\u5C3E\u5E38\u5728\u4E00\u5904\u7684\u9C7C\u9760\u8FD1\u65F6\uFF0C\u4F1A\u5C0F\u58F0\u804A\u4E0A\u4E00\u53E5"]].map(([k, n, d]) => `<div class="setting-row"><div>${n}<small>${d}</small></div><input data-setting="${k}" type="checkbox" aria-label="${n}" ${settings[k] ? "checked" : ""}/></div>`).join("")}<div class="setting-row"><div>\u753B\u9762\u54C1\u8D28<small>\u8282\u80FD\u6A21\u5F0F\u9650\u5236\u81F3 30 \u5E27</small></div><select id="quality" aria-label="\u753B\u9762\u54C1\u8D28"><option value="high" ${settings.quality === "high" ? "selected" : ""}>\u7EC6\u817B \xB7 60 \u5E27</option><option value="eco" ${settings.quality === "eco" ? "selected" : ""}>\u8282\u80FD \xB7 30 \u5E27</option></select></div><h3>\u58F0\u97F3</h3><div class="setting-row"><div>\u603B\u97F3\u91CF<small>\u5361\u7247\u9876\u90E8\u7684\u58F0\u97F3\u56FE\u6807\u53EF\u968F\u65F6\u5F00\u5173\u5168\u90E8\u58F0\u97F3</small></div><input id="volume" type="range" aria-label="\u603B\u97F3\u91CF" min="0" max="1" step="0.05" value="${settings.volume}"/></div>${[["water", "waterVol", "\u6C60\u6C34\u8F7B\u6F3E", "\u8F7B\u67D4\u6C60\u6C34\u4F5C\u80CC\u666F\uFF0C\u97F3\u91CF\u53EF\u4EE5\u5355\u72EC\u8C03\u6574"], ["weatherSound", "weatherVol", "\u56DB\u5B63\u73AF\u5883\u97F3", "\u6625\u542C\u9E1F\u9E23\uFF0C\u590F\u542C\u8749\u9E23\uFF0C\u79CB\u542C\u53F6\u54CD\uFF0C\u51AC\u542C\u8F7B\u98CE\uFF1B\u96E8\u96EA\u968F\u5929\u6C14\u53D8\u5316"]].map(([k, v, n, d]) => `<div class="setting-row"><div>${n}<small>${d}</small></div><div class="sound-ctl"><input data-vol="${v}" type="range" aria-label="${n}\u97F3\u91CF" min="0" max="1" step="0.05" value="${settings[v]}"/><input data-sound="${k}" type="checkbox" aria-label="${n}" ${settings[k] ? "checked" : ""}/></div></div>`).join("")}<div class="setting-row"><div>\u4E92\u52A8\u6C34\u58F0<small>\u6295\u5582\u3001\u541E\u98DF\u4E0E\u8F7B\u70B9\u6C34\u9762\u7684\u58F0\u97F3</small></div><input data-sound="sfx" type="checkbox" aria-label="\u4E92\u52A8\u6C34\u58F0" ${settings.sfx ? "checked" : ""}/></div>${window.PondHost ? `<div class="setting-row"><div>\u624B\u673A\u52A8\u6001\u58C1\u7EB8<small id="wallpaper-note">${PondHost.isWallpaperActive() ? "\u6C60\u5858\u5DF2\u5728\u684C\u9762\u4E0A \xB7 \u8F7B\u70B9\u684C\u9762\u7A7A\u767D\u5904\u6295\u5582" : "\u628A\u6C60\u5858\u8BBE\u4E3A\u624B\u673A\u684C\u9762\u80CC\u666F"}${((_a2 = PondHost.wallpaperStatus) == null ? void 0 : _a2.call(PondHost)) ? `<br>\u58C1\u7EB8\u72B6\u6001\uFF1A${PondHost.wallpaperStatus().replace(/[<>&]/g, "")}` : ""}</small></div><button id="set-wallpaper" class="secondary">\u8BBE\u4E3A\u58C1\u7EB8</button></div>` : ""}`;
  const layoutRow = `<div class="setting-row"><div>\u663E\u793A\u5E03\u5C40<small>\u5E95\u56FE\u65B9\u5411\uFF1A\u81EA\u52A8\u9002\u914D\u5728\u7AD6\u5C4F\u7A97\u53E3\u91CC\u65CB\u8F6C\uFF0C\u53CC\u5C4F\u72EC\u7ACB\u4FDD\u6301\u6A2A\u5411</small></div><select id="display-mode" aria-label="\u663E\u793A\u5E03\u5C40"><option value="auto" ${settings.displayMode === "auto" ? "selected" : ""}>\u81EA\u52A8\u9002\u914D</option><option value="dual" ${settings.displayMode === "dual" ? "selected" : ""}>\u53CC\u5C4F\u72EC\u7ACB</option><option value="portrait" ${settings.displayMode === "portrait" ? "selected" : ""}>\u7AD6\u5C4F\u9002\u914D</option></select></div>`;
  const screenRow = desktopHost ? `<div class="setting-row"><div>\u5C4F\u5E55\u663E\u793A<small>\u5355\u5C4F\u53EA\u5728\u4E3B\u5C4F\u663E\u793A\u6C60\u5858\uFF1B\u591A\u5C4F\u6BCF\u5757\u5C4F\u5E55\u5404\u81EA\u4E00\u4E2A\u6C60\u5858\uFF1B\u5171\u7528\u628A\u6240\u6709\u5C4F\u5E55\u62FC\u6210\u4E00\u4E2A\u6C60\u5858</small></div><select id="screen-mode" aria-label="\u5C4F\u5E55\u663E\u793A"><option value="single" ${settings.screenMode === "single" ? "selected" : ""}>\u5355\u5C4F\u5E55\u663E\u793A</option><option value="multi" ${settings.screenMode === "multi" ? "selected" : ""}>\u591A\u5C4F\u5E55\u663E\u793A</option><option value="shared" ${settings.screenMode === "shared" ? "selected" : ""}>\u591A\u5C4F\u5171\u7528\u663E\u793A</option></select></div>` : "";
  $("#panel-content").insertAdjacentHTML("afterbegin", screenRow + layoutRow);
  $("#display-mode").addEventListener("change", (e) => {
    settings.displayMode = e.target.value;
    resize();
    persist();
    toast(e.target.value === "dual" ? "\u5DF2\u5207\u6362\u4E3A\u53CC\u5C4F\u72EC\u7ACB\u5E03\u5C40" : e.target.value === "portrait" ? "\u5DF2\u5207\u6362\u4E3A\u7AD6\u5C4F\u9002\u914D" : "\u5DF2\u5207\u6362\u4E3A\u81EA\u52A8\u9002\u914D");
  });
  (_b2 = $("#screen-mode")) == null ? void 0 : _b2.addEventListener("change", (e) => {
    settings.screenMode = e.target.value;
    settings.screenModeSet = true;
    persist();
    toast(e.target.value === "single" ? "\u53EA\u5728\u4E3B\u5C4F\u5E55\u663E\u793A\u6C60\u5858" : e.target.value === "shared" ? "\u6240\u6709\u5C4F\u5E55\u62FC\u6210\u4E00\u4E2A\u6C60\u5858" : "\u6BCF\u5757\u5C4F\u5E55\u5404\u81EA\u663E\u793A\u6C60\u5858");
  });
  ;
  (_c2 = $("#set-wallpaper")) == null ? void 0 : _c2.addEventListener("click", () => PondHost.setWallpaper());
  $("#swim-speed").addEventListener("input", (e) => {
    settings.speed = Number(e.target.value);
    scheduleSave();
  });
  document.querySelectorAll("[data-setting]").forEach((input) => input.addEventListener("change", () => {
    settings[input.dataset.setting] = input.checked;
    persist();
  }));
  $("#quality").addEventListener("change", (e) => {
    settings.quality = e.target.value;
    resize();
    persist();
  });
  const hint = () => {
    if (!sound.active) toast("\u70B9\u51FB\u53F3\u4E0A\u89D2\u58F0\u97F3\u6309\u94AE\u5373\u53EF\u8BD5\u542C");
  };
  document.querySelectorAll("[data-sound]").forEach((input) => input.addEventListener("change", () => {
    settings[input.dataset.sound] = input.checked;
    sound.configure(settings);
    persist();
    hint();
  }));
  document.querySelectorAll("[data-vol]").forEach((input) => input.addEventListener("input", () => {
    settings[input.dataset.vol] = Number(input.value);
    sound.configure(settings);
    scheduleSave();
  }));
  $("#volume").addEventListener("input", (e) => {
    settings.volume = Number(e.target.value);
    sound.configure(settings);
    scheduleSave();
  });
}
function setZen(value) {
  var _a2;
  zen = value;
  document.body.classList.toggle("zen", zen);
  document.querySelectorAll(".ui").forEach((el) => el.inert = zen);
  $("#exit-zen").hidden = !zen;
  (_a2 = $("#zen-button")) == null ? void 0 : _a2.setAttribute("aria-label", zen ? "\u9000\u51FA\u6C89\u6D78\u6A21\u5F0F" : "\u8FDB\u5165\u6C89\u6D78\u6A21\u5F0F");
  armCardIdle();
}
$("#zen-button").addEventListener("click", () => setZen(true));
addEventListener("keydown", (e) => {
  if (e.key === "Escape" && zen && !dialog.open) setZen(false);
});
$("#exit-zen").addEventListener("click", () => {
  setZen(false);
  if (document.fullscreenElement) document.exitFullscreen().catch(() => {
  });
});
document.addEventListener("keydown", (e) => {
  if (["INPUT", "SELECT", "TEXTAREA"].includes(e.target.tagName)) return;
  if (e.key === "Escape" && dialog.open) {
    dialog.close();
    return;
  }
  if (e.key.toLowerCase() === "h" && !dialog.open) setZen(!zen);
});
document.addEventListener("fullscreenchange", () => {
  if (!document.fullscreenElement) setZen(false);
});
function updateSoundButton(on) {
  const b = $("#sound-button");
  if (!b) return;
  b.dataset.icon = on ? "sound" : "sound-off";
  b.innerHTML = icon(on ? "sound" : "sound-off");
  b.setAttribute("aria-pressed", on);
  b.setAttribute("aria-label", on ? "\u5173\u95ED\u58F0\u97F3" : "\u5F00\u542F\u58F0\u97F3");
  b.classList.toggle("active", on);
}
let soundSyncing = false;
function syncAudioVisibility() {
  if (sound.context && sound.active) {
    if (panelMode || paused || document.hidden) sound.context.suspend().catch(() => {
    });
    else sound.context.resume().catch(() => {
    });
  }
}
function syncSound() {
  return __async(this, null, function* () {
    if (panelMode) {
      updateSoundButton(settings.soundOn);
      return false;
    }
    if (soundSyncing) return sound.active;
    soundSyncing = true;
    try {
      const on = yield sound.setActive(settings.soundOn);
      syncAudioVisibility();
      updateSoundButton(on);
      return on;
    } catch (e) {
      return false;
    } finally {
      soundSyncing = false;
    }
  });
}
function toggleSound() {
  return __async(this, null, function* () {
    try {
      settings.soundOn = !settings.soundOn;
      const on = panelMode ? settings.soundOn : yield sound.setActive(settings.soundOn);
      syncAudioVisibility();
      updateSoundButton(on);
      toast(on ? "\u58F0\u97F3\u5DF2\u5F00\u542F\uFF0C\u53EF\u5728\u8BBE\u7F6E\u91CC\u5206\u522B\u8C03\u8282\u6C60\u6C34\u548C\u56DB\u5B63\u73AF\u5883\u97F3" : "\u58F0\u97F3\u5DF2\u5173\u95ED");
      persist();
    } catch (e) {
      toast("\u5F53\u524D\u6D4F\u89C8\u5668\u65E0\u6CD5\u64AD\u653E\u58F0\u97F3");
    }
  });
}
$("#sound-button").addEventListener("click", toggleSound);
(_k = $("#panel-expand")) == null ? void 0 : _k.addEventListener("click", (e) => {
  var _a2, _b2;
  const b = e.currentTarget, big = b.dataset.big !== "1";
  b.dataset.big = big ? "1" : "0";
  b.dataset.icon = big ? "collapse" : "expand";
  b.innerHTML = icon(big ? "collapse" : "expand");
  b.setAttribute("aria-label", big ? "\u8FD8\u539F\u9762\u677F" : "\u7F29\u653E\u9762\u677F");
  try {
    (_b2 = (_a2 = window.chrome) == null ? void 0 : _a2.webview) == null ? void 0 : _b2.postMessage("panel-expand");
  } catch (e2) {
  }
});
if (settings.soundOn) syncSound();
document.addEventListener("visibilitychange", () => {
  last = 0;
  nextFrameAt = 0;
  syncAudioVisibility();
  if (document.hidden) persist();
  else if (renderer || panelMode && previewCanvas) ensureFrame();
  armCardIdle();
});
addEventListener("pagehide", (event) => {
  persist();
  if (!event.persisted) disposePage();
});
function disposePage() {
  var _a2, _b2, _c2;
  if (appDisposed) return;
  appDisposed = true;
  seasonRequest++;
  backgroundWarmGeneration++;
  cancelAnimationFrame(frameHandle);
  cancelAnimationFrame(resizeHandle);
  frameStarted = false;
  (_a2 = renderer == null ? void 0 : renderer.dispose) == null ? void 0 : _a2.call(renderer);
  renderer = null;
  scene = null;
  bedImage = null;
  backgroundCache.clear();
  backgroundSizes.clear();
  for (const mask of backgroundMasks.values()) mask.width = mask.height = 1;
  backgroundMasks.clear();
  spriteCache.clear();
  previewSprite = null;
  previewCanvas = null;
  previewFish = null;
  labels.width = labels.height = 1;
  clearInterval(clockTimer);
  clearInterval(weatherTimer);
  clearTimeout(weatherRetryTimer);
  clearTimeout(persistTimer);
  clearTimeout(cardIdleTimer);
  clearTimeout(tipTimer);
  clearTimeout(arriveTimer);
  clearTimeout(toastTimer);
  citySearchController == null ? void 0 : citySearchController.abort();
  (_c2 = (_b2 = sound.context) == null ? void 0 : _b2.close) == null ? void 0 : _c2.call(_b2).catch(() => {
  });
}
function setPausedState(value) {
  paused = !!value;
  last = 0;
  nextFrameAt = 0;
  syncAudioVisibility();
  if (!paused && (renderer || panelMode && previewCanvas)) ensureFrame();
}
window.pondControl = {
  set(o = {}) {
    // 季节先定：selectSeason 会连带把天气改成这个季节的默认值
    //（app.js:852），所以手选的天气要放在它后面再设一次，才不会被盖掉。
    if (has(SEASONS, o.season)) selectSeason(o.season);
    if (["sunny", "cloudy", "rain", "snow"].includes(o.weather)) {
      settings.weather = o.weather;
      settings.autoWeather = false;
      weatherRequest++;
    }
    if (typeof o.night === "boolean") settings.night = o.night;
    if (typeof o.feedMode === "boolean") setFeedMode(o.feedMode);
    // 龟/蟹/蝶三个独立开关。
    if (typeof o.turtles === "boolean") settings.turtles = o.turtles;
    if (typeof o.crabs === "boolean") settings.crabs = o.crabs;
    if (typeof o.butterflies === "boolean") settings.butterflies = o.butterflies;
    // 萤火虫单独一个通道：跟着「月下观鱼」（夜晚）走，白天不飞。
    if (typeof o.fireflies === "boolean") settings.fireflies = o.fireflies;
    // 雨雪量：跟着天气档走，页面自己的公式要用。
    if (Number.isFinite(o.rainAmount)) settings.rainAmount = clamp(o.rainAmount, 0, 1);
    if (Number.isFinite(o.snowAmount)) settings.snowAmount = clamp(o.snowAmount, 0, 1);
    if (Number.isFinite(o.speed)) settings.speed = clamp(o.speed, 0.3, 2);
    if (["high", "eco"].includes(o.quality)) settings.quality = o.quality;
    // 音量三项：总音量 / 池水声 / 四季环境音。
    if (Number.isFinite(o.volume)) settings.volume = clamp(o.volume, 0, 1);
    if (Number.isFinite(o.waterVol)) settings.waterVol = clamp(o.waterVol, 0, 1);
    if (Number.isFinite(o.weatherVol)) settings.weatherVol = clamp(o.weatherVol, 0, 1);
    // 必须认这个版本号：页面 audio.js 里只要 soundscapeVersion 不是 2，
    // 每次收到设置就把池水声砸回 0.2、环境音砸回 0.8（听感上就是"声音变了"）。
    if (o.soundscapeVersion === 2) settings.soundscapeVersion = 2;
    if (typeof o.soundOn === "boolean") {
      // 只在真的翻转时才重建音频图：每次改任何设置都重建会有"咔哒"的重启动感。
      const turned = settings.soundOn !== o.soundOn;
      settings.soundOn = o.soundOn;
      if (turned) syncSound();
    }
    if (typeof o.zen === "boolean") setZen(o.zen);
    if (typeof o.find === "string" && scene) scene.highlight = { id: o.find, until: scene.time + 5 };
    applyWeather();
    // 音量已经由 applyWeather 里的 sound.configure(settings) 调过了（用 setTargetAtTime
    // 改增益，不重建音频图），这里不用再调一次。
    persist();
    if (activePanel === "weather") renderWeather();
    if (activePanel === "settings") renderSettings();
    return this.state();
  },
  pause(value) {
    setPausedState(value);
    return this.state();
  },
  state() {
    return { season: settings.season, weather: settings.weather, night: settings.night, autoWeather: settings.autoWeather, feedMode, soundOn: panelMode ? settings.soundOn : sound.active, paused };
  }
};
// 宿主（桌面右上角「喂鱼」按钮）的撒食入口：往水面随机几处各投一小撮。
// 不看 feedMode——桌面一直把投喂模式关着（点水面只起涟漪），喂鱼必须走这条通道。
// 遥控器点不到水面，所以位置不跟指针走，随机撒在水域中下部。
window.pondFeedHost = function () {
  if (!scene || !simulation) return "no scene";
  var fed = 0;
  for (var t = 0; t < 16 && fed < 5; t++) {
    var x = width * (0.2 + Math.random() * 0.6);
    var y = height * (0.4 + Math.random() * 0.45);
    if (!simulation.isWater(x, y, 4)) continue;
    var q = simulation.habitat && simulation.habitat.project(x, y, 24 * scene.scale);
    var px = q ? q[0] : x;
    var py = q ? q[1] : y;
    if (simulation.feed(px, py, 4)) {
      scene.glimmer(px, py, 1);
      scene.drop(px, py, 6 * scene.scale, 0.45);
      fed++;
    }
  }
  if (fed) {
    if (daily.date !== dayKey()) daily = { date: dayKey(), count: 0 };
    daily.count++;
    updateMeta();
    toast("\u6492\u4E86\u4E00\u628A\u9C7C\u98DF");
    return "ok:" + fed;
  }
  return "no water";
};
window.__pondReady = true;
window.dispatchEvent(new Event("pond-ready"));
window.pondTapDevice = (x, y, controlsOnly) => {
  const d = devicePixelRatio || 1;
  window.pondTap(x / d, y / d, controlsOnly);
};
window.pondHoldDevice = (x, y) => {
  const d = devicePixelRatio || 1;
  window.pondHold(x / d, y / d);
};
window.pondDoubleTapDevice = (x, y) => {
  const d = devicePixelRatio || 1;
  window.pondDoubleTap(x / d, y / d);
};
window.pondHold = (x, y) => {
  if (!summonLureAt(x, y)) scatterFeed(x, y);
};
window.pondDoubleTap = (x, y) => {
  if (feedMode) feedAt(x, y);
  else scareBurst(x, y);
};
window.pondTap = (x, y, controlsOnly) => {
  var _a2;
  if (!scene) return;
  cardAwake();
  if (cornerMode) {
    const hit = document.elementFromPoint(x, y), control = hit == null ? void 0 : hit.closest("button");
    if (control) {
      if (control.dataset.panel) {
        if ((_a2 = window.chrome) == null ? void 0 : _a2.webview) {
          try {
            window.chrome.webview.postMessage("panel:" + control.dataset.panel);
          } catch (e) {
          }
        } else openPanel(control.dataset.panel);
      } else control.click();
      return;
    }
    if (controlsOnly) return;
  }
  if (scene.touchSeasons(x, y)) {
    if (sound.active) sound.tap();
    return;
  }
  if (lanternAt(x, y)) return;
  if (!simulation.isWater(x, y, 4)) return;
  if (feedMode && simulation.food.length <= 160) feedAt(x, y);
  else {
    scene.startle(x, y);
    scene.drop(x, y, 9 * scene.scale, 0.9);
    simulation.scare(x, y, 170 * scene.scale);
    if (sound.active) sound.tap();
  }
};
window.wallpaperPropertyListener = { applyGeneralProperties(properties) {
  if (properties.fps) hostFps = clamp(Number(properties.fps) || 60, 1, 144);
}, applyUserProperties(properties) {
  if (properties.weather && ["sunny", "cloudy", "rain", "snow"].includes(properties.weather.value)) {
    settings.weather = properties.weather.value;
    settings.autoWeather = false;
    weatherRequest++;
  }
  if (properties.speed) settings.speed = clamp(Number(properties.speed.value) || 1, 0.3, 2);
  if (properties.showui) setZen(!properties.showui.value);
  for (const [p, k] of [["water", "water"], ["weathersound", "weatherSound"]]) if (properties[p]) settings[k] = !!properties[p].value;
  if (properties.rainamount) settings.rainAmount = clamp(Number(properties.rainamount.value) || 0, 0, 1);
  if (properties.snowamount) settings.snowAmount = clamp(Number(properties.snowamount.value) || 0, 0, 1);
  for (const [p, k] of [["watervolume", "waterVol"], ["weathervolume", "weatherVol"]]) if (properties[p]) settings[k] = clamp(Number(properties[p].value) || 0, 0, 1);
  if (properties.volume) settings.volume = clamp(Number(properties.volume.value) || 0, 0, 1);
  applyWeather();
  if (properties.sound && !!properties.sound.value !== sound.active) toggleSound();
}, setPaused: setPausedState };
