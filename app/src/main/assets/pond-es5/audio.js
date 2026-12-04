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
(function(root) {
  "use strict";
  const TAU = Math.PI * 2;
  const rand = (a, b) => a + Math.random() * (b - a);
  const MUSIC = ["off"];
  const NATURE_DEFAULTS = Object.freeze({ water: true, waterType: "lapping", waterVol: 0.2, weatherSound: true, weatherVol: 0.8, music: "off", musicVol: 0, sfx: true, volume: 0.45, soundscapeVersion: 2 });
  function applyNaturePreset(settings, stored = {}) {
    if (stored.soundscapeVersion !== NATURE_DEFAULTS.soundscapeVersion) {
      settings.waterVol = NATURE_DEFAULTS.waterVol;
      settings.weatherVol = NATURE_DEFAULTS.weatherVol;
      settings.soundscapeVersion = NATURE_DEFAULTS.soundscapeVersion;
    }
    settings.waterType = "lapping";
    settings.music = "off";
    settings.musicVol = 0;
  }
  const SEASON_SOUNDS = {
    spring: { wind: 0.4, insects: 0.3, birds: [9, 18] },
    summer: { wind: 0.3, insects: 0.75, birds: [14, 26] },
    autumn: { wind: 0.68, insects: 0.2, birds: [20, 38] },
    winter: { wind: 0.18, insects: 0, birds: null }
  };
  const noise = (n) => {
    const d = new Float32Array(n);
    for (let i = 0; i < n; i++) d[i] = Math.random() * 2 - 1;
    return d;
  };
  function onePole(data, cutoff, sr, high = false) {
    const a = Math.exp(-TAU * cutoff / sr);
    let y = 0;
    for (let pass = 0; pass < 2; pass++) for (let i = 0; i < data.length; i++) {
      const x = data[i];
      y = (1 - a) * x + a * y;
      if (pass) data[i] = high ? x - y : y;
    }
    return data;
  }
  const band = (d, lo, hi, sr) => onePole(onePole(d, hi, sr), lo, sr, true);
  function mixInto(L, R, src, gain, pan = 0, lfo) {
    const gl = Math.cos((pan + 1) * Math.PI / 4) * gain, gr = Math.sin((pan + 1) * Math.PI / 4) * gain;
    for (let i = 0; i < src.length; i++) {
      const k = lfo ? lfo(i) : 1;
      L[i] += src[i] * gl * k;
      R[i] += src[i] * gr * k;
    }
  }
  function bubble(L, R, sr, t0, f0, dur, amp, pan, rise) {
    const n = Math.floor(dur * sr * 3), start = Math.floor(t0 * sr), len = L.length, gl = Math.cos((pan + 1) * Math.PI / 4) * amp, gr = Math.sin((pan + 1) * Math.PI / 4) * amp;
    let ph = 0;
    for (let i = 0; i < n; i++) {
      const t = i / sr, f = f0 * (1 + rise * Math.min(1, t / dur));
      ph += TAU * f / sr;
      const v = Math.sin(ph) * Math.min(1, t / 12e-4) * Math.exp(-t / (dur * 0.35)), k = (start + i) % len;
      L[k] += v * gl;
      R[k] += v * gr;
    }
  }
  function normalize(L, R, peak) {
    let m = 1e-6;
    for (let i = 0; i < L.length; i++) m = Math.max(m, Math.abs(L[i]), Math.abs(R[i]));
    const k = peak / m;
    for (let i = 0; i < L.length; i++) {
      L[i] *= k;
      R[i] *= k;
    }
  }
  const loopLfo = (n, parts) => (i) => parts.reduce((v, [cycles, depth, ph]) => v + depth * Math.sin(TAU * cycles * i / n + ph), 1);
  const AMBIENT_SYNTH = {
    // Rain on the pond: a hiss, a low body of water noise and a crackle of drops; density sets light or heavy.
    rain(sr, density) {
      const n = sr * 10, L = new Float32Array(n), R = new Float32Array(n);
      for (const pan of [-0.7, 0.7]) mixInto(L, R, band(noise(n), 900, 6500, sr), 0.06 + 0.14 * density, pan, loopLfo(n, [[3, 0.1, pan]]));
      const gap = 0.025 - 0.021 * density;
      for (let t = 0; t < 10; t += rand(gap * 0.2, gap)) {
        const f0 = 900 * Math.pow(2, rand(0, 2.2));
        bubble(L, R, sr, t, f0, rand(3e-3, 8e-3), 0.09 * Math.pow(Math.random(), 1.6), rand(-0.9, 0.9), rand(0, 0.3));
        if (Math.random() < 0.08) {
          const f1 = 500 * Math.pow(2, rand(0, 1.6));
          bubble(L, R, sr, t, f1, 12 / f1 + 0.01, 0.14 * Math.random(), rand(-0.8, 0.8), rand(0.5, 1.2));
        }
      }
      normalize(L, R, 0.45 + 0.3 * density);
      return [L, R];
    },
    night(sr) {
      const n = sr * 8, L = new Float32Array(n), R = new Float32Array(n);
      // 2600-3800Hz：原来 3900-5100 太高，电视小喇叭在 3kHz 以上响应断崖，等于白叫。
      for (let c = 0; c < 4; c++) {
        const f = rand(2600, 3800), per = 8 / Math.round(8 / rand(0.5, 0.95)), pulses = 3 + c % 2, amp = rand(0.06, 0.12), pan = rand(-0.85, 0.85), off = rand(0, per);
        const gl = Math.cos((pan + 1) * Math.PI / 4) * amp, gr = Math.sin((pan + 1) * Math.PI / 4) * amp;
        for (let t0 = off; t0 < 8 + per; t0 += per) for (let p = 0; p < pulses; p++) {
          const s = Math.floor((t0 + p * 0.03) * sr), m = Math.floor(0.016 * sr);
          for (let i = 0; i < m; i++) {
            const env = Math.sin(Math.PI * i / m) ** 2, v = Math.sin(TAU * f * (s + i) / sr) * env, k = (s + i) % n;
            L[k] += v * gl;
            R[k] += v * gr;
          }
        }
      }
      mixInto(L, R, band(noise(n), 3600, 6500, sr), 0.03, 0, loopLfo(n, [[48, 0.6, 0]]));
      normalize(L, R, 0.85);
      return [L, R];
    },
    // 夏夜池塘边的蛙声：低频「咕呱」声带（120-240Hz，电视喇叭出得来），
    // 每声带 22-34Hz 的鸣囊颤动，五只蛙错开位置和时间叫，此起彼伏。
    // 只合成声音，不放青蛙出场。第一版三只蛙两三秒叫一声，电视上基本听不见，这版加重加密。
    frogs(sr) {
      const n = sr * 10, L = new Float32Array(n), R = new Float32Array(n);
      for (let c = 0; c < 5; c++) {
        const f = rand(120, 240), wobble = rand(22, 34), pan = rand(-0.9, 0.9), per = rand(1.4, 2.4), off = rand(0, per);
        const gl = Math.cos((pan + 1) * Math.PI / 4) * rand(0.8, 1), gr = Math.sin((pan + 1) * Math.PI / 4) * rand(0.8, 1);
        for (let t0 = off; t0 < 10 + per; t0 += per) {
          const croaks = 2 + Math.floor(rand(0, 2.4));
          for (let k = 0; k < croaks; k++) {
            const s0 = Math.floor((t0 + k * rand(0.24, 0.38)) * sr), dur = rand(0.16, 0.3), m = Math.floor(dur * sr);
            let ph = 0;
            for (let i = 0; i < m; i++) {
              const t = i / sr, env = Math.min(1, t / 0.02) * Math.exp(-t / (dur * 0.7)), am = 0.55 + 0.45 * Math.sin(TAU * wobble * t);
              ph += TAU * (f * (1 + 0.08 * Math.sin(TAU * 5 * t))) / sr;
              const v = Math.sin(ph) * am * env * 0.5, kk = (s0 + i) % n;
              L[kk] += v * gl;
              R[kk] += v * gr;
            }
          }
        }
      }
      normalize(L, R, 0.75);
      return [L, R];
    },
    // Still pond water lapping at the stones: slow swells with a soft plop at each.
    lapping(sr) {
      const n = sr * 12, L = new Float32Array(n), R = new Float32Array(n), laps = [];
      for (let t = rand(0, 0.5); t < 12; t += rand(1.5, 3)) laps.push([t, rand(0.6, 1), rand(-0.6, 0.6)]);
      for (const pan of [-0.4, 0.4]) {
        const d = band(noise(n), 90, 700, sr);
        mixInto(L, R, d, 0.7, pan, (i) => {
          const t = i / sr;
          let e = 0.06;
          for (const [t0, a] of laps) {
            const u = ((t - t0) % 12 + 12) % 12;
            e += a * (u < 0.3 ? u / 0.3 : Math.exp(-(u - 0.3) / 0.7));
          }
          return e;
        });
      }
      for (const [t0, a, pan] of laps) for (let k = 0; k < 3; k++) {
        const f0 = rand(260, 620);
        bubble(L, R, sr, t0 + 0.25 + k * rand(0.05, 0.2), f0, 14 / f0 + 0.03, 0.18 * a * rand(0.4, 1), pan, rand(0.3, 0.8));
      }
      normalize(L, R, 0.6);
      return [L, R];
    },
    // Used only while the embedded leaf recording is decoding, or as a fallback.
    leaves(sr) {
      const n = sr * 12, L = new Float32Array(n), R = new Float32Array(n);
      for (const pan of [-0.6, 0.6]) mixInto(L, R, band(noise(n), 350, 4300, sr), 0.25, pan, loopLfo(n, [[2, 0.38, pan], [5, 0.18, 1]]));
      normalize(L, R, 0.35);
      return [L, R];
    },
    cicadas(sr) {
      const n = sr * 12, L = new Float32Array(n), R = new Float32Array(n);
      // 1600-4200Hz：原来 2800-6500 大半落在电视喇叭出不来的频段，往下压一截才听得见。
      for (const pan of [-0.7, 0.45]) mixInto(L, R, band(noise(n), 1600, 4200, sr), 0.18, pan, loopLfo(n, [[1, 0.5, pan], [3, 0.3, 1], [720, 0.24, 0]]));
      normalize(L, R, 0.5);
      return [L, R];
    }
  };
  const WATERS = ["lapping"];
  function weatherLayers({ season = "spring", weather, night, rain }) {
    const profile = SEASON_SOUNDS[season] || SEASON_SOUNDS.spring;
    const layers = { leaves: profile.wind * (night ? 0.75 : 1) };
    if (weather === "rain") {
      // 夏天的蛙声不怕下雨：池塘边雨夜照样叫（雨声叠蛙声才是夏夜的声景），其它季节雨天仍静音。
      const layers = { leaves: profile.wind * 0.6, rainLight: 0.65 - 0.4 * rain, rainHeavy: 0.08 + 0.55 * rain };
      if (season === "summer") layers.frogs = night ? 0.85 : 0.5;
      return layers;
    }
    if (weather === "snow") return { leaves: 0.14 };
    if (night && profile.insects) layers.night = profile.insects;
    // 蝉鸣夏天全天有：白天响，夜里轻一截（夏夜也有蝉，只是没白天那么吵）。
    if (season === "summer") layers.cicadas = night ? 0.4 : 0.6;
    // 夏天的蛙声：夜里叫得欢，白天也听得到。雨雪天走上面的早退分支自然静音。
    if (season === "summer") layers.frogs = night ? 0.85 : 0.5;
    return layers;
  }
  const unit = (v) => Math.max(0, Math.min(1, Number(v)));
  class PondAudio {
    constructor() {
      this.active = false;
      this.context = null;
      this.layers = {};
      this.buffers = {};
      this.timer = 0;
      this.events = {};
      this.opts = __spreadValues({}, NATURE_DEFAULTS);
      this.scene = { season: "spring", weather: "sunny", night: false, rain: 0.5 };
      this.recordings = {};
      this.recordingsReady = null;
    }
    configure(settings) {
      const vol = (v, d) => Number.isFinite(Number(v)) ? unit(v) : d;
      const previousScene = this.scene, previousWeatherSound = this.opts.weatherSound;
      this.opts = { water: settings.water !== false, waterType: "lapping", waterVol: vol(settings.waterVol, NATURE_DEFAULTS.waterVol), weatherSound: settings.weatherSound !== false, weatherVol: vol(settings.weatherVol, NATURE_DEFAULTS.weatherVol), music: "off", musicVol: 0, sfx: settings.sfx !== false, volume: vol(settings.volume, NATURE_DEFAULTS.volume) };
      this.scene = { season: Object.prototype.hasOwnProperty.call(SEASON_SOUNDS, settings.season) ? settings.season : "spring", weather: settings.weather, night: !!settings.night, rain: vol(settings.rainAmount, 0.5) };
      if (this.scene.season !== previousScene.season || this.scene.weather !== previousScene.weather || this.scene.night !== previousScene.night || this.opts.weatherSound !== previousWeatherSound) this.events = {};
      if (!this.context) return;
      const now = this.context.currentTime, o = this.opts;
      this.master.gain.setTargetAtTime(o.volume, now, 0.1);
      this.waterBus.gain.setTargetAtTime(o.water ? o.waterVol * 0.7 : 0, now, 0.3);
      this.weatherBus.gain.setTargetAtTime(o.weatherSound ? o.weatherVol * 0.85 : 0, now, 0.3);
      this.wildlifeBus.gain.setTargetAtTime(this.scene.weather === "rain" || this.scene.weather === "snow" || this.scene.season === "winter" ? 0 : 1, now, 0.9);
      if (this.active) this.refresh();
    }
    setup() {
      const ctx = this.context = new (window.AudioContext || window.webkitAudioContext)();
      this.master = ctx.createGain();
      this.master.gain.value = this.opts.volume;
      const comp = ctx.createDynamicsCompressor();
      comp.threshold.value = -14;
      comp.ratio.value = 3;
      this.master.connect(comp).connect(ctx.destination);
      const len = Math.floor(ctx.sampleRate * 3.6), ir = ctx.createBuffer(2, len, ctx.sampleRate);
      for (let ch = 0; ch < 2; ch++) {
        const d = ir.getChannelData(ch);
        let y = 0;
        for (let i = 0; i < len; i++) {
          const t = i / len, a = 0.2 + 0.75 * t;
          y = (1 - a) * (Math.random() * 2 - 1) + a * y;
          d[i] = y * Math.pow(1 - t, 2.2) * (i < 200 ? i / 200 : 1);
        }
      }
      this.reverb = ctx.createConvolver();
      this.reverb.buffer = ir;
      const wet = ctx.createGain();
      wet.gain.value = 0.55;
      this.reverb.connect(wet).connect(this.master);
      const bus = (verb) => {
        const g = ctx.createGain();
        g.gain.value = 0;
        g.connect(this.master);
        if (verb) {
          const v = ctx.createGain();
          v.gain.value = verb;
          g.connect(v).connect(this.reverb);
        }
        return g;
      };
      this.waterBus = bus(0);
      this.weatherBus = bus(0.18);
      this.sfxBus = bus(0.12);
      this.sfxBus.gain.value = 0.8;
      this.wildlifeBus = ctx.createGain();
      this.wildlifeBus.connect(this.weatherBus);
      this.configure(__spreadProps(__spreadValues(__spreadValues({}, this.opts), this.scene), { rainAmount: this.scene.rain }));
    }
    prepareRecordings() {
      if (this.recordingsReady) return this.recordingsReady;
      this.recordingsReady = Promise.allSettled(Object.entries(root.POND_AUDIO || {}).map((_0) => __async(this, [_0], function* ([name, encoded]) {
        const binary = atob(encoded), bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
        this.recordings[name] = yield this.context.decodeAudioData(bytes.buffer);
      }))).then((results) => {
        if (results.some((r) => r.status === "rejected")) console.warn("Some pond field recordings could not be decoded; using the local fallback.");
        if (Object.keys(this.recordings).length) console.info(`[pond audio] field recordings ready: ${Object.keys(this.recordings).join(", ")}`);
        if (this.active) this.refresh();
      });
      return this.recordingsReady;
    }
    buffer(name, make) {
      if (!this.buffers[name]) {
        const [sr, chans] = make(), b = this.context.createBuffer(chans.length, chans[0].length, sr);
        chans.forEach((d, i) => b.copyToChannel(d, i));
        this.buffers[name] = b;
      }
      return this.buffers[name];
    }
    loopBuffer(name) {
      if (this.recordings[name]) return this.recordings[name];
      const sr = name.startsWith("rain") ? 32e3 : 22050;
      return this.buffer(name, () => [sr, name === "rainLight" ? AMBIENT_SYNTH.rain(sr, 0.25) : name === "rainHeavy" ? AMBIENT_SYNTH.rain(sr, 1) : AMBIENT_SYNTH[name](sr)]);
    }
    // Fade each loop toward its target level; loops that fall silent are stopped.
    refresh() {
      const ctx = this.context, now = ctx.currentTime, want = {};
      if (this.active) {
        if (this.opts.water) want.lapping = { level: this.scene.weather === "rain" || this.scene.season === "winter" ? 0.65 : 1, bus: this.waterBus };
        if (this.opts.weatherSound) for (const [k, v] of Object.entries(weatherLayers(this.scene))) want[k] = { level: v, bus: this.weatherBus };
      }
      for (const name of /* @__PURE__ */ new Set([...Object.keys(this.layers), ...Object.keys(want)])) {
        let layer = this.layers[name];
        if (layer && want[name] && this.recordings[name] && layer.src.buffer !== this.recordings[name]) {
          clearTimeout(layer.stopTimer);
          layer.gain.gain.setTargetAtTime(0, now, 0.8);
          layer.src.stop(now + 4);
          layer = null;
        }
        if (!layer && want[name]) {
          const src = ctx.createBufferSource(), gain = ctx.createGain();
          src.buffer = this.loopBuffer(name);
          src.loop = true;
          gain.gain.value = 0;
          src.connect(gain).connect(want[name].bus);
          src.start(now, Math.random() * src.buffer.duration);
          layer = this.layers[name] = { src, gain };
        }
        if (!layer) continue;
        clearTimeout(layer.stopTimer);
        const level = want[name] ? want[name].level : 0;
        layer.gain.gain.cancelScheduledValues(now);
        layer.gain.gain.setTargetAtTime(level, now, 0.8);
        if (!level) {
          const l = layer;
          layer.stopTimer = setTimeout(() => {
            if (this.layers[name] !== l) return;
            try {
              l.src.stop();
            } catch (e) {
            }
            delete this.layers[name];
          }, 4e3);
        }
      }
      clearInterval(this.timer);
      this.timer = 0;
      if (this.active) this.timer = setInterval(() => this.weatherEvents(), 250);
    }
    play(buf, when, gain, rate = 1, pan = 0, bus = this.wildlifeBus) {
      const ctx = this.context, src = ctx.createBufferSource(), g = ctx.createGain(), p = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
      src.buffer = buf;
      src.playbackRate.value = rate;
      g.gain.value = gain;
      if (p) {
        p.pan.value = pan;
        src.connect(g).connect(p).connect(bus);
      } else src.connect(g).connect(bus);
      src.start(when);
      return src;
    }
    // Live sounds of the weather: raindrops falling into the pond and birds by day.
    // Thunder is not scheduled here: it follows the lightning the pond draws (see thunderAfter).
    weatherEvents() {
      const ctx = this.context;
      if (!ctx || ctx.state !== "running" || !this.opts.weatherSound) return;
      const now = ctx.currentTime, { season, weather, night, rain } = this.scene, profile = SEASON_SOUNDS[season], e = this.events, due = (k, gap) => {
        if (!(e[k] > now - 1)) e[k] = now + gap();
        return e[k] < now + 0.5;
      };
      if (weather === "rain") {
        while (due("drop", () => rand(0, 0.3))) {
          this.raindrop(e.drop);
          e.drop += -Math.log(1 - Math.random()) / (2 + 14 * rain);
        }
      } else if (weather === "snow" || season === "winter") {
        return;
      } else if (night) {
        return;
      } else {
        const factor = weather === "cloudy" ? 1.4 : 1;
        if (profile.birds && due("bird", () => rand(2, 5))) {
          this.bird(e.bird);
          e.bird += rand(...profile.birds) * factor;
        }
      }
    }
    tone(t, f0, f1, dur, gain, pan, bus = this.weatherBus, type = "sine", attack = 8e-3) {
      const ctx = this.context, o = ctx.createOscillator(), g = ctx.createGain(), p = ctx.createStereoPanner();
      o.type = type;
      o.frequency.setValueAtTime(f0, t);
      o.frequency.exponentialRampToValueAtTime(f1, t + dur);
      g.gain.setValueAtTime(0, t);
      g.gain.linearRampToValueAtTime(gain, t + attack);
      g.gain.exponentialRampToValueAtTime(3e-4, t + dur);
      p.pan.value = pan;
      o.connect(g).connect(p).connect(bus);
      o.start(t);
      o.stop(t + dur + 0.02);
    }
    raindrop(t) {
      const f = rand(650, 1700);
      this.tone(t, f, f * rand(1.5, 2.3), rand(0.035, 0.07), rand(0.03, 0.09) * (0.6 + 0.5 * this.scene.rain), rand(-0.9, 0.9), this.weatherBus, "sine", 2e-3);
    }
    // Thunder rolling in `delay` seconds after a flash of lightning seen over the pond.
    thunderAfter(delay, strength = 1) {
      const ctx = this.context;
      if (!ctx || ctx.state !== "running" || !this.active || !this.opts.weatherSound) return;
      this.thunder(ctx.currentTime + delay, strength);
    }
    thunder(t, strength = 1) {
      const ctx = this.context, src = ctx.createBufferSource(), f = ctx.createBiquadFilter(), g = ctx.createGain();
      src.buffer = this.buffer("rumble", () => {
        const sr = 11025, d = noise(sr * 7);
        let y = 0;
        for (let i = 0; i < d.length; i++) {
          y = y * 0.985 + d[i] * 0.15;
          d[i] = y;
        }
        return [sr, [d]];
      });
      f.type = "lowpass";
      f.frequency.value = 160;
      g.gain.setValueAtTime(0, t);
      g.gain.linearRampToValueAtTime(0.55 * (0.6 + 0.4 * strength), t + rand(0.8, 2));
      g.gain.exponentialRampToValueAtTime(1e-3, t + 6.5);
      src.connect(f).connect(g).connect(this.weatherBus);
      src.start(t);
      src.stop(t + 7);
    }
    // Songbirds: a run of rising chirps, a two-note whistle or a quick trill, somewhere in the trees.
    bird(t) {
      if (this.recordings.bird) {
        this.play(this.recordings.bird, t, rand(0.36, 0.48), rand(0.97, 1.03), rand(-0.75, 0.75), this.wildlifeBus);
        return;
      }
      const kind = Math.floor(rand(0, 3)), pan = rand(-0.85, 0.85), gain = rand(0.07, 0.12);
      if (kind === 0) {
        const f = rand(3200, 4300);
        let s = t;
        for (let k = 3 + Math.floor(rand(0, 4)); k > 0; k--) {
          this.tone(s, f * rand(0.92, 1.06), f * rand(1.2, 1.38), rand(0.05, 0.08), gain, pan, this.wildlifeBus);
          s += rand(0.09, 0.15);
        }
      } else if (kind === 1) {
        const f = rand(1700, 2300);
        this.tone(t, f, f * 1.12, 0.22, gain * 1.2, pan, this.wildlifeBus);
        this.tone(t + 0.29, f * 1.22, f * 0.95, 0.3, gain * 1.2, pan, this.wildlifeBus);
      } else {
        const f = rand(4300, 5300);
        for (let k = 0; k < 10; k++) this.tone(t + k * 0.045, f, f * 0.84, 0.035, gain * 0.8, pan, this.wildlifeBus);
      }
    }
    // Switch the sound to a known state rather than flipping it, so pages can follow one shared setting.
    setActive(on) {
      return __async(this, null, function* () {
        const next = !!on;
        if (next && !this.active) this.events = {};
        if (next) {
          if (!this.context) this.setup();
        } else if (!this.context) {
          this.active = false;
          return this.active;
        }
        this.active = next;
        if (this.active) yield this.context.resume();
        if (this.active) this.prepareRecordings();
        this.refresh();
        if (!this.active) setTimeout(() => {
          if (!this.active) this.context.suspend();
        }, 2500);
        return this.active;
      });
    }
    toggle() {
      return __async(this, null, function* () {
        return this.setActive(!this.active);
      });
    }
    ok() {
      return this.context && this.context.state === "running" && this.active && this.opts.sfx;
    }
    // Food scattering on the surface: a few small drops with a hiss of spray.
    plop() {
      if (!this.ok()) return;
      const ctx = this.context, now = ctx.currentTime;
      for (let k = 0; k < 4; k++) this.drop(now + k * rand(0.015, 0.05), rand(700, 1300), rand(0.12, 0.22), rand(-0.4, 0.4));
      const n = ctx.createBufferSource(), g = ctx.createGain(), f = ctx.createBiquadFilter();
      n.buffer = this.buffer("spray", () => [22050, [band(noise(4410), 1800, 6e3, 22050)]]);
      f.type = "highpass";
      f.frequency.value = 1500;
      g.gain.setValueAtTime(0.05, now);
      g.gain.exponentialRampToValueAtTime(1e-3, now + 0.15);
      n.connect(f).connect(g).connect(this.sfxBus);
      n.start(now);
      n.stop(now + 0.2);
    }
    // A koi taking a pellet: a low, round pop.
    gulp() {
      if (this.ok()) this.drop(this.context.currentTime, rand(260, 380), 0.16, rand(-0.3, 0.3), 0.5);
    }
    // A fingertip touching the water.
    tap() {
      if (this.ok()) this.drop(this.context.currentTime, rand(520, 700), 0.2, 0, 1.2);
    }
    drop(t, f, gain, pan, rise = 0.9) {
      this.tone(t, f, f * (1 + rise), Math.min(0.12, 22 / f + 0.02) * 1.6, gain, pan, this.sfxBus, "sine", 2e-3);
    }
  }
  root.PondAudio = { PondAudio, MUSIC, WATERS, NATURE_DEFAULTS, applyNaturePreset, weatherLayers };
})(window);
