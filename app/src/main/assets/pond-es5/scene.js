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
(function(root) {
  "use strict";
  const { PALETTES, fishPalette, BODY, POND_MAPS, PondHabitat, clamp, wrap, fishPose, randomSeed } = root.PondCore;
  const { halfWidth, girthOf } = root.PondArt;
  const TAU = Math.PI * 2;
  const MOON_RISE = 20 * 60 * 1e3;
  const rgb = (h) => [parseInt(h.slice(1, 3), 16) / 255, parseInt(h.slice(3, 5), 16) / 255, parseInt(h.slice(5, 7), 16) / 255];
  const smoothstep = (a, b, v) => {
    const t = clamp((v - a) / (b - a), 0, 1);
    return t * t * (3 - 2 * t);
  };
  const keep = (list, test) => {
    let n = 0;
    for (let i = 0; i < list.length; i++) {
      const v = list[i];
      if (test(v)) list[n++] = v;
    }
    list.length = n;
    return list;
  };
  const FLOATERS = [
    [110, 365, 124, "r", 122],
    [981, 94, 97, "r", 91],
    [1259, 106, 106, "r", 104],
    [1638, 812, 92, "r", 63],
    [1008, 1041, 66, "r", 54],
    [1128, 225, 34, "f", 26],
    [1409, 108, 35, "f", 39],
    [1783, 577, 31, "f", 29],
    [1186, 558, 14, "f", 11],
    [1734, 378, 14, "f", 10],
    [1628, 572, 15, "f", 10],
    [1719, 585, 14, "f", 11],
    [888, 924, 13, "f", 10]
  ].map(([x, y, rx, kind, ry = rx]) => [x * 1.25, y * 1.25, rx * 1.25, kind, ry * 1.25]);
  const seasonalFloaters = {
    spring: FLOATERS,
    summer: [[100, 360, 107, "r", 122], [983, 96, 95, "r", 105], [1261, 107, 92, "r", 116], [1665, 718, 115, "r", 75], [1056, 1135, 84, "r", 60]],
    autumn: [[135, 338, 116, "r", 101], [981, 107, 103, "r", 103], [1263, 110, 94, "r", 112], [1562, 752, 126, "r", 74], [1123, 1133, 74, "r", 43]],
    winter: [[98, 318, 102, "r", 109], [981, 105, 96, "r", 105], [1253, 105, 92, "r", 114], [1596, 712, 138, "r", 102], [1123, 1135, 93, "r", 58]]
  };
  for (const season of ["summer", "autumn", "winter"]) seasonalFloaters[season] = seasonalFloaters[season].map(([x, y, rx, kind, ry = rx]) => [x * 1.25, y * 1.25, rx * 1.25, kind, ry * 1.25]);
  const LOTUS_PLANTS = {
    spring: [["lotusLeaf", -52, 10, 0.54, -0.4], ["lotusLeaf", 0, 28, 0.7, 0.35], ["lotusLeaf", 45, -9, 0.46, -0.9], ["lotusLeaf", -10, -25, 0.35, 0.8]],
    summer: [["lotusLeaf", -65, 13, 0.9, -0.4], ["lotusLeaf", 4, 35, 1, 0.35], ["lotusLeaf", 65, 7, 0.88, -0.8], ["lotusLeaf", 4, -29, 0.82, 0.8], ["lotusLeaf", -41, -32, 0.65, -1], ["lotusFlower", -13, 18, 0.82, 0.12], ["lotusBud", 58, -4, 0.75, 0.3]],
    autumn: [["lotusYellowLeaf", -57, 17, 0.9, -0.4], ["lotusYellowLeaf", 13, 33, 0.88, 0.35], ["lotusDryLeaf", 60, 4, 0.7, -0.8], ["lotusPod", -15, -4, 0.86, -0.14], ["lotusPod", 47, -19, 0.64, 0.25]],
    winter: [["lotusDryLeaf", -53, 25, 0.7, -0.4], ["lotusDryLeaf", 32, 32, 0.54, 0.4], ["lotusStem", -22, 25, 0.95, -0.1], ["lotusStem", 55, 22, 0.73, 0.2], ["lotusDryPod", -24, 7, 0.74, -0.22], ["lotusDryPod", 35, 9, 0.62, 0.18]]
  };
  const LOTUS_BLOOM = 60;
  const LOTUS_GROW = 40;
  const SUMMER_BUDS = [[-85, -10, 0.8, -0.2], [-45, 68, 0.76, 0.5], [110, -40, 0.7, 0.9]];
  // 每个季节能出场哪些虫。天气和昼夜由 insectAllowed 统一判，这里只管「哪个季节有哪几种」。
  const SEASONAL_INSECTS = {
    spring: { butterflies: [0, 1], dragonflies: [0], fireflies: 40 },
    summer: { butterflies: [0, 1, 2], dragonflies: [0, 1], fireflies: 60 },
    autumn: { butterflies: [1], dragonflies: [0], fireflies: 40 },
    winter: { butterflies: [], dragonflies: [], fireflies: 0 }
  };
  const SEASONAL_FROGS = { spring: 0, summer: 0, autumn: 0, winter: 0 };
  function floaterDefinitions(season) {
    var _a;
    const drifters = ((_a = root.POND_DRIFTERS) == null ? void 0 : _a[season]) || [];
    return (seasonalFloaters[season] || FLOATERS).filter((f) => f[3] !== "f" || f[2] > 25 || !drifters.some((d) => Math.hypot(d.ix - f[0], d.iy - f[1]) < Math.max(d.w, d.h)));
  }
  const grow = (f) => f[3] === "f" || f[3] === "b" ? 1.1 : f[3] === "l" ? 1.02 : 1;
  const CANOPIES = {
    spring: [[0.64, 0], [1, 0], [1, 0.61], [0.92, 0.61], [0.82, 0.55], [0.82, 0.43], [0.85, 0.33], [0.73, 0.25], [0.68, 0.18]],
    // The upper-right water opening is shared with spring; seasonal differences belong below the common shoreline.
    summer: [[0.64, 0], [1, 0], [1, 0.61], [0.92, 0.61], [0.82, 0.55], [0.82, 0.43], [0.85, 0.33], [0.73, 0.25], [0.68, 0.18]],
    autumn: [[0.64, 0], [1, 0], [1, 0.61], [0.92, 0.61], [0.82, 0.55], [0.82, 0.43], [0.85, 0.33], [0.73, 0.25], [0.68, 0.18]],
    winter: [[0.64, 0], [1, 0], [1, 0.61], [0.92, 0.61], [0.82, 0.55], [0.82, 0.43], [0.85, 0.33], [0.73, 0.25], [0.68, 0.18]]
  };
  function canopyAlpha(r, g, b, season) {
    const winter = season === "winter", autumn = season === "autumn", warm = r - (g + b) * 0.5;
    const petals = smoothstep(winter ? -58 : autumn ? -20 : -50, winter ? -38 : autumn ? -4 : -32, warm) * smoothstep(winter ? -60 : autumn ? -30 : -54, winter ? -38 : autumn ? -10 : -30, r - g);
    const leaves = smoothstep(4, 18, r - b) * smoothstep(18, 38, g - b) * (1 - smoothstep(135, 175, g));
    return Math.max(petals, leaves) * smoothstep(65, 90, Math.max(r, g, b));
  }
  function floatMask(width, height, season = "spring", image) {
    const map = POND_MAPS[season] || POND_MAPS.spring, defs = floaterDefinitions(season);
    const k = Math.min(0.5, map.width / width), c = document.createElement("canvas");
    c.width = Math.round(width * k);
    c.height = Math.round(height * k);
    const ctx = c.getContext("2d"), kx = c.width / map.width, ky = c.height / map.height;
    const path = (points) => {
      ctx.beginPath();
      points.forEach(([u, v], i) => i ? ctx.lineTo(u * c.width, v * c.height) : ctx.moveTo(u * c.width, v * c.height));
      ctx.closePath();
    };
    ctx.fillStyle = "rgb(255,0,0)";
    ctx.fillRect(0, 0, c.width, c.height);
    ctx.globalCompositeOperation = "destination-out";
    path(map.water);
    ctx.fill();
    ctx.globalCompositeOperation = "source-over";
    for (const rock of map.rocks) {
      path(rock);
      ctx.fill();
    }
    for (const f of defs) {
      if (f[3] === "r") continue;
      const [x, y, rx, kind, ry = rx, rot = 0] = f, g = grow(f), stalk = kind === "b" || kind === "f" && rx > 25;
      ctx.fillStyle = kind === "r" ? "rgb(255,0,0)" : stalk ? "rgb(255,255,0)" : "rgb(255,255,255)";
      ctx.beginPath();
      ctx.ellipse(x * kx, y * ky, rx * g * kx, ry * g * ky, rot, 0, TAU);
      ctx.fill();
    }
    if (image) {
      const canopy = document.createElement("canvas");
      canopy.width = c.width;
      canopy.height = c.height;
      const cc = canopy.getContext("2d", { willReadFrequently: true });
      let pixels;
      try {
        cc.drawImage(image, 0, 0, c.width, c.height);
        pixels = cc.getImageData(0, 0, c.width, c.height);
      } catch (error) {
        console.warn("Canopy pixels unavailable; preserving the shoreline mask", error);
        return c;
      }
      const data = pixels.data;
      for (let i = 0; i < data.length; i += 4) {
        const alpha = canopyAlpha(data[i], data[i + 1], data[i + 2], season);
        data[i] = 255;
        data[i + 1] = data[i + 2] = 0;
        data[i + 3] = Math.round(alpha * 255);
      }
      cc.putImageData(pixels, 0, 0);
      ctx.save();
      path(CANOPIES[season] || CANOPIES.spring);
      ctx.clip();
      ctx.drawImage(canopy, 0, 0);
      ctx.restore();
    }
    return c;
  }
  const LOOKS = {
    sunny: { sunK: 1, bright: 1.02, sat: 0.85, tint: [1.02, 1, 0.96], caustic: 0.26, causticTint: [1, 0.97, 0.84], glint: 1, glintColor: [1, 0.96, 0.84], sky: [0.86, 0.93, 0.94], skyK: 0, cloudCover: 0, cloudShade: 0, wave: 0.6, refract: 1, ripple: 9, shade: 0.03, shadow: 0.8, vignette: 0, water: [0.34, 0.47, 0.4], moon: 0, mist: 0 },
    cloudy: { sunK: 0.95, bright: 0.98, sat: 0.77, tint: [1, 1, 1.01], caustic: 0.22, causticTint: [1, 0.97, 0.88], glint: 0.8, glintColor: [1, 0.96, 0.86], sky: [0.82, 0.87, 0.88], skyK: 0.05, cloudCover: 0.56, cloudShade: 0.46, wave: 0.7, refract: 14, ripple: 9, shade: 0.26, shadow: 0.78, vignette: 0.55, water: [0.35, 0.46, 0.42], moon: 0, mist: 0 },
    rain: { sunK: 0.4, bright: 0.76, sat: 0.56, tint: [0.93, 0.98, 1.04], caustic: 0.035, causticTint: [0.9, 0.95, 1], glint: 0.12, glintColor: [0.9, 0.95, 1], sky: [0.68, 0.74, 0.78], skyK: 0.13, cloudCover: 1, cloudShade: 0.08, wave: 1, refract: 15, ripple: 10, shade: 0.3, shadow: 0.5, vignette: 0.65, water: [0.3, 0.39, 0.38], moon: 0, mist: 0.1 },
    snow: { sunK: 0.55, bright: 0.94, sat: 0.56, tint: [0.99, 1.02, 1.07], caustic: 0.06, causticTint: [0.95, 0.98, 1], glint: 0.28, glintColor: [0.95, 0.98, 1], sky: [0.9, 0.93, 0.96], skyK: 0.11, cloudCover: 0.75, cloudShade: 0.2, wave: 0.42, refract: 13, ripple: 8, shade: 0.22, shadow: 0.5, vignette: 0.5, water: [0.4, 0.48, 0.48], moon: 0, mist: 0.04 }
  };
  function lookFor(weather, night, rain = 0.5, snow = 0.5) {
    const l = copyLook({}, LOOKS[weather] || LOOKS.sunny);
    if (weather === "rain") Object.assign(l, { bright: 0.86 - 0.16 * rain, sat: 0.64 - 0.1 * rain, wave: 0.72 + 0.55 * rain, skyK: 0.09 + 0.07 * rain, mist: 0.04 + 0.12 * rain });
    if (weather === "snow") Object.assign(l, { bright: 0.9 + 0.08 * snow, sat: 0.62 - 0.15 * snow, cloudCover: 0.6 + 0.4 * snow, skyK: 0.08 + 0.09 * snow, caustic: 0.07 * (1 - snow * 0.6), wave: 0.5 - 0.12 * snow, mist: 0.02 + 0.06 * snow });
    if (night) Object.assign(l, { sunK: l.sunK * 0.45, bright: l.bright * 0.46, sat: l.sat * 0.72, tint: [0.64, 0.8, 1.14], caustic: l.caustic * 0.25, glint: 0.55, glintColor: [0.7, 0.82, 1], sky: [0.22, 0.3, 0.44], skyK: l.skyK * 1.3 + 0.04, wave: l.wave * 1.1, shadow: l.shadow * 0.35, cloudShade: l.cloudShade * 0.5, moon: weather === "sunny" || weather === "snow" ? 1 : 0.35, water: [0.2, 0.3, 0.36], mist: l.mist * 0.6 });
    return l;
  }
  function moonPhase(date = /* @__PURE__ */ new Date()) {
    const month = 29.530588853, age = ((date - Date.UTC(2e3, 0, 6, 18, 14)) / 864e5 % month + month) % month, angle = age / month * TAU;
    return { age, angle, illum: (1 - Math.cos(angle)) / 2, name: ["\u65B0\u6708", "\u86FE\u7709\u6708", "\u4E0A\u5F26\u6708", "\u76C8\u51F8\u6708", "\u6EE1\u6708", "\u4E8F\u51F8\u6708", "\u4E0B\u5F26\u6708", "\u6B8B\u6708"][Math.round(age / month * 8) % 8] };
  }
  function copyLook(a, b) {
    for (const k in b) {
      if (Array.isArray(b[k])) {
        if (!Array.isArray(a[k])) a[k] = b[k].slice();
        else for (let i = 0; i < b[k].length; i++) a[k][i] = b[k][i];
      } else a[k] = b[k];
    }
    return a;
  }
  function lerpLook(a, b, t) {
    for (const k in b) {
      if (Array.isArray(b[k])) for (let i = 0; i < b[k].length; i++) a[k][i] += (b[k][i] - a[k][i]) * t;
      else a[k] += (b[k] - a[k]) * t;
    }
  }
  const TURTLE_CLEARANCE = 34;
  class Turtle {
    constructor(variant, rnd) {
      Object.assign(this, { variant, rnd, x: 0.25 + rnd() * 0.5, y: 0.3 + rnd() * 0.45, angle: rnd() * TAU, v: 0, turn: 0, stroke: rnd() * TAU, depth: 0.5, depthGoal: 0.5, goal: null, goalTime: 0, rest: 2 + rnd() * 4, breath: 20 + rnd() * 30, surfaced: 0, look: 0, lookGoal: 0, neck: 1, size: (1.08 + rnd() * 0.14) * 0.8, bubble: 0 });
    }
    startle(x, y, w, h, radius, habitat) {
      const px = this.x * w, py = this.y * h;
      if (Math.hypot(px - x, py - y) > radius) return;
      let tx = px + (px - x) * 1.8 || px + 1;
      let ty = py + (py - y) * 1.8 || py + 1;
      const safe = habitat == null ? void 0 : habitat.project(tx, ty, 42);
      if (safe) [tx, ty] = safe;
      this.goal = [clamp(tx / w, 0.1, 0.9), clamp(ty / h, 0.12, 0.88)];
      this.goalTime = 9 + this.rnd() * 5;
      this.depthGoal = 0.82;
      this.surfaced = 0;
      this.breath = 20 + this.rnd() * 15;
      this.rest = 1.6;
    }
    update(dt, w, h, scale, scene) {
      var _a, _b;
      const r = this.rnd, s = scale * this.size, L = 60 * s;
      let x = this.x * w, y = this.y * h;
      this.breath -= dt;
      if (this.breath <= 0 && this.surfaced <= 0) {
        this.depthGoal = 0;
        if (this.depth < 0.05) {
          this.surfaced = 4 + r() * 4;
          this.breath = 40 + r() * 40;
          scene.drop(...this.headPos(w, h, scale), 6 * scale, 0.45);
        }
      }
      if (this.surfaced > 0) {
        this.surfaced -= dt;
        this.bubble -= dt;
        if (this.bubble <= 0) {
          this.bubble = 0.8 + r() * 1.4;
          scene.drop(...this.headPos(w, h, scale), 3.5 * scale, 0.12);
        }
        if (this.surfaced <= 0) {
          this.depthGoal = 0.4 + r() * 0.35;
          scene.drop(x, y, 12 * scale, 0.35);
        }
      }
      this.rest -= dt;
      if (this.rest < -8 - r() * 10) this.rest = 3 + r() * 6;
      const resting = this.rest > 0 || this.surfaced > 0;
      this.goalTime -= dt;
      if (!this.goal || this.goalTime <= 0 || Math.hypot(this.goal[0] * w - x, this.goal[1] * h - y) < L) {
        this.goal = [0.18 + r() * 0.64, 0.2 + r() * 0.6];
        this.goalTime = 15 + r() * 15;
      }
      let gx = this.goal[0] * w - x, gy = this.goal[1] * h - y;
      const m = Math.min(w, h) * 0.1, lx = x + Math.cos(this.angle) * L, ly = y + Math.sin(this.angle) * L;
      if (lx < m || lx > w - m) gx += (w / 2 - x) * 2;
      if (ly < m || ly > h - m) gy += (h / 2 - y) * 2;
      for (const o of scene.turtles) if (o !== this) {
        const dx = x - o.x * w, dy = y - o.y * h, d = Math.hypot(dx, dy);
        if (d < L * 1.3 && d > 0) {
          gx += dx / d * L * 3;
          gy += dy / d * L * 3;
        }
      }
      const want = Math.atan2(gy, gx) + Math.sin(scene.time * 0.13 + this.variant * 3) * 0.3;
      this.turn += (clamp(wrap(want - this.angle) * 0.8, -0.45, 0.45) * (resting ? 0.15 : 1) - this.turn) * Math.min(1, dt * 2);
      this.angle = wrap(this.angle + this.turn * dt);
      const rate = resting ? 0.12 : 0.62;
      this.stroke += dt * TAU * rate;
      this.v += Math.max(0, Math.sin(this.stroke)) * (resting ? 0 : L * 0.5) * dt;
      this.v *= Math.exp(-dt * 0.9);
      x += Math.cos(this.angle) * this.v * dt;
      y += Math.sin(this.angle) * this.v * dt;
      const safe = (_b = (_a = scene == null ? void 0 : scene.sim) == null ? void 0 : _a.habitat) == null ? void 0 : _b.project(x, y, TURTLE_CLEARANCE * s);
      if (safe) [x, y] = safe;
      this.x = clamp(x / w, 0.05, 0.95);
      this.y = clamp(y / h, 0.06, 0.94);
      this.depth += (this.depthGoal - this.depth) * Math.min(1, dt * 0.45);
      if (r() < dt * 0.25) this.lookGoal = (r() - 0.5) * (resting ? 1.1 : 0.5);
      this.look += (this.lookGoal - this.look) * Math.min(1, dt * 1.5);
      this.neck += ((this.surfaced > 0 ? 1.25 : resting ? 0.75 : 1) - this.neck) * Math.min(1, dt * 1.5);
    }
    headPos(w, h, scale) {
      const s = scale * this.size, d = (20 + 10 * this.neck) * s;
      return [this.x * w + Math.cos(this.angle) * d, this.y * h + Math.sin(this.angle) * d];
    }
    draw(R, w, h, scale, look) {
      const S = R.sprites, v = this.variant, s = scale * this.size * (1 + (0.5 - this.depth) * 0.08), x = this.x * w, y = this.y * h, a = this.angle, c = Math.cos(a), si = Math.sin(a);
      const fogA = 0.01 + this.depth * 0.04, fog = [look.water[0], look.water[1], look.water[2], fogA];
      const at = (lx, ly) => [x + (lx * c - ly * si) * s, y + (lx * si + ly * c) * s];
      const off = (6 + (1 - this.depth) * 26) * scale, dx = look.shadowDir[0] * off, dy = look.shadowDir[1] * off, sh = [0, 0, 0, 0.7 - (1 - this.depth) * 0.18], blur = [(1 - this.depth) * 1.1, 0, 0, 0];
      const part = (name, lx, ly, ang, flip) => {
        const [px, py] = at(lx, ly);
        R.sprite("under", S[`turtle${v}_${name}`], px, py, a + ang, s, flip ? -s : s, void 0, fog);
        R.sprite("shadow", S[`turtle${v}_${name}`], px + dx, py + dy, a + ang, s, flip ? -s : s, sh, blur);
      };
      const swim = this.rest > 0 || this.surfaced > 0 ? 0.25 : 1, st = this.stroke;
      for (const side of [1, -1]) {
        const ph = side > 0 ? 0 : Math.PI;
        part("back", -13, side * 11, side * (2.3 + Math.sin(st + ph + Math.PI) * 0.38 * swim), side < 0);
        part("front", 11, side * 12.8, side * (0.85 + (0.5 - 0.5 * Math.cos(st + ph)) * 0.95 * swim), side < 0);
      }
      part("tail", -20.5, 0, Math.PI + Math.sin(st * 0.5) * 0.25, false);
      part("head", 16 + 3.5 * this.neck, 0, this.look, false);
      part("shell", 0, 0, 0, false);
    }
  }
  class Butterfly {
    constructor(species, rnd) {
      Object.assign(this, { species, rnd, x: -1, y: -1, vx: 0, vy: 0, heading: rnd() * TAU, alt: 0.8, flap: 0, phase: rnd() * TAU, state: "fly", target: null, timer: 0, glide: 0, wander: rnd() * TAU, open: 0.5 });
    }
    pickTarget(w, h, spots) {
      const r = this.rnd;
      if (spots.length && r() < 0.45) {
        const s = spots[Math.floor(r() * spots.length)];
        this.target = { x: s[0] + (r() - 0.5) * 8, y: s[1] + (r() - 0.5) * 8, land: true };
      } else this.target = { x: w * (0.12 + r() * 0.76), y: h * (0.14 + r() * 0.72), land: false };
      this.timer = 6 + r() * 8;
    }
    update(dt, w, h, scale, spots, time) {
      const r = this.rnd;
      if (!this.target) this.pickTarget(w, h, spots);
      if (this.state === "rest") {
        this.timer -= dt;
        this.alt += (0 - this.alt) * Math.min(1, dt * 3);
        this.open += ((Math.sin(time * 1.3 + this.phase) > -0.2 ? 0.05 : 1.2) - this.open) * Math.min(1, dt * 1.8);
        this.flap = this.open;
        this.heading += Math.sin(time * 0.7 + this.phase) * dt * 0.15;
        if (this.timer <= 0) {
          this.state = "fly";
          this.pickTarget(w, h, spots);
          this.vy -= 30;
        }
        return;
      }
      const t = this.target, dx = t.x - this.x, dy = t.y - this.y, d = Math.hypot(dx, dy);
      this.timer -= dt;
      if (t.land && d < 10) {
        this.state = "rest";
        this.timer = 4 + r() * 8;
        this.vx = this.vy = 0;
        return;
      }
      if (!t.land && d < 40 || this.timer <= 0) this.pickTarget(w, h, spots);
      this.wander += (r() - 0.5) * dt * 9;
      const sp = (t.land ? clamp(d / 70, 0.35, 1) : 1) * 95 * scale;
      const ax = dx / (d || 1) * sp + Math.cos(this.wander) * 45 * scale, ay = dy / (d || 1) * sp + Math.sin(this.wander) * 45 * scale;
      this.vx += (ax - this.vx) * Math.min(1, dt * 2.2);
      this.vy += (ay - this.vy) * Math.min(1, dt * 2.2);
      this.x += this.vx * dt;
      this.y += this.vy * dt;
      const want = Math.atan2(this.vy, this.vx);
      this.heading += clamp(wrap(want - this.heading), -dt * 6, dt * 6);
      this.glide -= dt;
      if (this.glide <= 0 && r() < dt * 0.35) this.glide = 0.25 + r() * 0.45;
      if (this.glide > 0) this.flap += (0.05 - this.flap) * Math.min(1, dt * 10);
      else {
        this.phase += dt * TAU * (this.species === 2 ? 6.5 : 9);
        const s = 0.5 + 0.5 * Math.sin(this.phase);
        this.flap = -0.12 + 1.45 * Math.pow(s, 0.7);
      }
      const altGoal = t.land ? clamp(d / 120, 0.05, 0.8) : 0.75 + 0.12 * Math.sin(time * 1.1 + this.phase * 0.1);
      this.alt += (altGoal - this.alt) * Math.min(1, dt * 1.5);
      this.x = clamp(this.x, -20, w + 20);
      this.y = clamp(this.y, -20, h + 20);
    }
    draw(R, scale, look) {
      const S = R.sprites, s = scale * 0.55 * (0.9 + this.alt * 0.35), a = this.heading + Math.PI / 2, wing = S[`bf${this.species}_wing`], body = S[`bf${this.species}_body`];
      const k = Math.cos(clamp(this.flap, -0.3, 1.5)), shade = 0.82 + 0.18 * k, col = [shade, shade, shade, 1], bob = this.state === "rest" ? 0 : Math.sin(this.phase) * 1.2;
      const off = (3 + this.alt * 70) * scale, dx = look.shadowDir[0] * off, dy = look.shadowDir[1] * off + bob, sa = [0, 0, 0, (0.28 - this.alt * 0.12) * look.shadow * 2];
      for (const side of [1, -1]) {
        R.sprite("airShadow", wing, this.x + dx, this.y + dy, a, side * s * Math.max(0.08, k), s, sa);
        R.sprite("air", wing, this.x, this.y + bob, a, side * s * Math.max(0.06, k), s, col);
      }
      R.sprite("airShadow", body, this.x + dx, this.y + dy, a, s * 0.9, s * 0.9, sa);
      R.sprite("air", body, this.x, this.y + bob, a, s * 0.9, s * 0.9);
    }
  }
  class Dragonfly {
    constructor(species, rnd) {
      Object.assign(this, { species, rnd, x: -1, y: -1, vx: 0, vy: 0, heading: rnd() * TAU, alt: 0.7, state: "hover", timer: 1, target: null, flap: 0, touched: false });
    }
    choose(w, h, scale, perches) {
      const r = this.rnd, roll = r(), a = r() * TAU;
      if (roll < 0.22 && perches.length) {
        const p = perches[Math.floor(r() * perches.length)];
        this.state = "perch";
        this.target = { x: p[0], y: p[1] };
        this.timer = 4 + r() * 9;
      } else if (roll < 0.45) {
        const d = (50 + r() * 130) * scale;
        this.state = "dip";
        this.touched = false;
        this.target = { x: clamp(this.x + Math.cos(a) * d, w * 0.15, w * 0.85), y: clamp(this.y + Math.sin(a) * d, h * 0.15, h * 0.85) };
      } else {
        const d = (120 + r() * 260) * scale;
        this.state = "dart";
        this.target = { x: clamp(this.x + Math.cos(a) * d, w * 0.08, w * 0.92), y: clamp(this.y + Math.sin(a) * d, h * 0.1, h * 0.9) };
      }
    }
    update(dt, w, h, scale, scene, perches, time) {
      const r = this.rnd;
      if (this.x < 0) {
        this.x = w * (0.2 + r() * 0.6);
        this.y = h * (0.2 + r() * 0.6);
      }
      this.flap += dt;
      if (this.state === "hover" || this.state === "rest") {
        this.timer -= dt;
        this.vx *= Math.exp(-dt * 6);
        this.vy *= Math.exp(-dt * 6);
        if (this.state === "hover") {
          this.x += this.vx * dt + Math.sin(time * 2.3 + this.species) * 5 * scale * dt;
          this.y += this.vy * dt + Math.cos(time * 3.1) * 4 * scale * dt;
          this.alt += (0.6 - this.alt) * Math.min(1, dt * 2);
        }
        if (this.timer <= 0) this.choose(w, h, scale, perches);
        return;
      }
      const t = this.target, dx = t.x - this.x, dy = t.y - this.y, d = Math.hypot(dx, dy), want = Math.min((this.state === "dart" ? 320 : 170) * scale, d * 5);
      this.vx += (dx / (d || 1) * want - this.vx) * Math.min(1, dt * 8);
      this.vy += (dy / (d || 1) * want - this.vy) * Math.min(1, dt * 8);
      this.x += this.vx * dt;
      this.y += this.vy * dt;
      if (d > 4) this.heading += clamp(wrap(Math.atan2(dy, dx) - this.heading), -dt * 14, dt * 14);
      if (this.state === "dip") {
        this.alt += ((d < 25 * scale ? 0.02 : 0.45) - this.alt) * Math.min(1, dt * 5);
        if (d < 4 && !this.touched) {
          this.touched = true;
          scene.drop(this.x, this.y, 3.5 * scale, 0.5);
          this.state = "hover";
          this.timer = 0.4 + r() * 0.8;
        }
      } else if (this.state === "perch") {
        this.alt += ((d < 30 * scale ? 0 : 0.5) - this.alt) * Math.min(1, dt * 3);
        if (d < 2) {
          this.state = "rest";
          this.vx = this.vy = 0;
          this.alt = 0;
        }
      } else {
        this.alt += (0.7 - this.alt) * Math.min(1, dt * 2);
        if (d < 6) {
          this.state = "hover";
          this.timer = 0.5 + r() * 2.2;
        }
      }
    }
    draw(R, scale, look) {
      const S = R.sprites, s = scale * 0.7 * (0.9 + this.alt * 0.3), wing = S[`df${this.species}_wing`], body = S[`df${this.species}_body`], c = Math.cos(this.heading), si = Math.sin(this.heading);
      const off = (3 + this.alt * 60) * scale, dx = look.shadowDir[0] * off, dy = look.shadowDir[1] * off, sa = [0, 0, 0, (0.3 - this.alt * 0.12) * look.shadow * 2], resting = this.state === "rest";
      for (const [fwd, sweep] of [[1.2, -0.16], [-0.6, 0.2]]) for (const side of [1, -1]) {
        const x = this.x + c * fwd * s, y = this.y + si * fwd * s, ang = this.heading + side * (Math.PI / 2 + sweep);
        R.sprite("airShadow", wing, x + dx, y + dy, ang, s, side * s, sa);
        if (resting) R.sprite("air", wing, x, y, ang, s, side * s, [1, 1, 1, 0.95]);
        else for (const k of [-1, 1]) R.sprite("air", wing, x, y, ang + side * k * 0.18, s * (0.8 + 0.2 * Math.sin(this.flap * 60 + k)), side * s, [1, 1, 1, 0.45]);
      }
      R.sprite("airShadow", body, this.x + dx, this.y + dy, this.heading + Math.PI / 2, s, s, sa);
      R.sprite("air", body, this.x, this.y, this.heading + Math.PI / 2, s, s);
    }
  }
  const CRAB_HOMES = [
    [110, 365, 78, 80],
    [981, 94, 65, 58],
    [1259, 106, 66, 68],
    [1638, 812, 62, 40],
    [1009, 1041, 30, 24],
    [1460, 982, 65, 42]
  ].map((c) => c.map((v) => v * 1.25));
  class Crab {
    constructor(variant, rnd) {
      this.homes = CRAB_HOMES;
      Object.assign(this, { variant, rnd, home: 0, u: 0, v: 0, heading: rnd() * TAU, state: "hidden", timer: 1 + rnd() * 6, walk: 0, speed: 0, target: null, side: 1, alpha: 0, wave: 0, waveT: 0, size: 0.85 + rnd() * 0.35, x: 0, y: 0 });
    }
    // Position on screen of a point (u, v in the unit disc) of home h.
    at(R, h, u, v) {
      const [x, y, rx, ry] = this.homes[h];
      return R.imageToScreen(x + u * rx, y + v * ry);
    }
    emerge(R, homes, taken = []) {
      const free = homes.filter((h) => !taken.includes(h)), pool = free.length ? free : homes, r = this.rnd;
      this.home = pool[Math.floor(r() * pool.length)];
      const a = r() * TAU, d = Math.sqrt(r()) * 0.7;
      this.u = Math.cos(a) * d;
      this.v = Math.sin(a) * d;
      this.state = "idle";
      this.timer = 1 + r() * 3;
      this.alpha = 0;
    }
    startle(x, y, radius, R) {
      if (this.state === "hidden" || this.state === "dive" || Math.hypot(this.x - x, this.y - y) > radius) return;
      const [rx, ry] = this.homes[this.home].slice(2), [ox, oy] = R.imageToScreen(0, 0), [xx, xy] = R.imageToScreen(1, 0), [yx, yy] = R.imageToScreen(0, 1);
      const ax = xx - ox, ay = xy - oy, bx = yx - ox, by = yy - oy, det = ax * by - ay * bx, dx = this.x - x, dy = this.y - y;
      const a = Math.atan2((ax * dy - ay * dx) / det / ry, (by * dx - bx * dy) / det / rx);
      this.state = "flee";
      this.target = [Math.cos(a) * 1.05, Math.sin(a) * 1.05];
      this.timer = 2;
    }
    update(dt, R, scale, homes, allowed, scene, taken) {
      const r = this.rnd;
      if (!allowed && !["hidden", "dive", "flee"].includes(this.state)) {
        const a = Math.atan2(this.v, this.u + 0.01);
        this.state = "flee";
        this.target = [Math.cos(a) * 1.05, Math.sin(a) * 1.05];
        this.timer = 2;
      }
      if (this.state === "hidden") {
        this.timer -= dt;
        if (this.timer <= 0 && allowed && homes.length) this.emerge(R, homes, taken);
        return;
      }
      if (this.state === "dive") {
        this.alpha -= dt * 1.6;
        if (this.alpha <= 0) {
          this.state = "hidden";
          this.timer = 12 + r() * 25;
        }
        return;
      }
      this.alpha = Math.min(1, this.alpha + dt * 1.2);
      if (this.state === "idle") {
        this.timer -= dt;
        this.speed *= Math.exp(-dt * 8);
        if (this.waveT <= 0 && r() < dt * 0.12) this.waveT = 1.2;
        if (this.timer <= 0) {
          if (r() < 0.1) {
            this.state = "flee";
            const a = r() * TAU;
            this.target = [Math.cos(a) * 1.05, Math.sin(a) * 1.05];
          } else {
            const a = r() * TAU, d = Math.sqrt(r()) * 0.8;
            this.target = [Math.cos(a) * d, Math.sin(a) * d];
            this.state = "walk";
            this.timer = 6;
          }
        }
      }
      if (this.state === "walk" || this.state === "flee") {
        const [x0, y0] = this.at(R, this.home, this.u, this.v), [x1, y1] = this.at(R, this.home, this.target[0], this.target[1]), dx = x1 - x0, dy = y1 - y0, d = Math.hypot(dx, dy);
        const dir = Math.atan2(dy, dx), want = [dir - Math.PI / 2, dir + Math.PI / 2].sort((a, b) => Math.abs(wrap(a - this.heading)) - Math.abs(wrap(b - this.heading)))[0];
        this.side = Math.sin(dir - want) > 0 ? 1 : -1;
        this.heading += clamp(wrap(want - this.heading), -dt * 2.4, dt * 2.4);
        const go = (this.state === "flee" ? 80 : 24) * scale * this.size, aligned = Math.abs(wrap(want - this.heading)) < 0.6 ? 1 : 0.25;
        this.speed += (go * aligned - this.speed) * Math.min(1, dt * 6);
        const step = Math.min(d, this.speed * dt);
        if (d > 0.5) {
          const t = step / d;
          this.u += (this.target[0] - this.u) * t;
          this.v += (this.target[1] - this.v) * t;
        }
        this.walk += this.speed * dt / (3.6 * scale);
        this.timer -= dt;
        if (d < 1.5 || this.timer <= 0) {
          if (this.state === "flee") {
            this.state = "dive";
            const [x, y] = this.at(R, this.home, this.u, this.v);
            scene.drop(x, y, 4 * scale, 0.3);
          } else {
            this.state = "idle";
            this.timer = 2 + r() * 7;
          }
        }
      }
      if (this.waveT > 0) this.waveT -= dt;
      [this.x, this.y] = this.at(R, this.home, this.u, this.v);
    }
    draw(R, scale, look) {
      if (this.state === "hidden" || this.alpha <= 0) return;
      const S = R.sprites, v = this.variant, s = scale * 1.05 * this.size, a = this.heading, c = Math.cos(a), si = Math.sin(a), A = this.alpha;
      const lit = [look.bright * look.tint[0] * A, look.bright * look.tint[1] * A, look.bright * look.tint[2] * A, A];
      const at = (lx, ly) => [this.x + (lx * c - ly * si) * s, this.y + (lx * si + ly * c) * s];
      const moving = this.speed > 2 * scale, sh = [0, 0, 0, 0.34 * A], od = 3.4 * scale;
      R.sprite("surface", S[`crab${v}_body`], this.x + look.shadowDir[0] * od, this.y + look.shadowDir[1] * od, a, s * 1.08, s * 1.08, sh);
      for (const side of [1, -1]) for (let i = 0; i < 4; i++) {
        const [px, py] = at(1.9 - i * 1.35, side * 3.6), swing = moving ? Math.sin(this.walk + i % 2 * Math.PI + (side > 0 ? 0 : Math.PI / 2)) * 0.32 : Math.sin(scale + i) * 0.03;
        const ang = a + side * (Math.PI / 2 + (i - 1.3) * 0.36 + swing);
        R.sprite("surface", S[`crab${v}_leg`], px + look.shadowDir[0] * od * 0.6, py + look.shadowDir[1] * od * 0.6, ang, s, side * s, [0, 0, 0, 0.22 * A]);
        R.sprite("surface", S[`crab${v}_leg`], px, py, ang, s, side * s, lit);
      }
      for (const side of [1, -1]) {
        const [px, py] = at(4.4, side * 2.5), raise = side > 0 && this.waveT > 0 ? Math.sin((1.2 - this.waveT) * 9) * 0.5 * Math.min(1, this.waveT * 3) : 0;
        R.sprite("surface", S[`crab${v}_claw`], px, py, a + side * (0.55 + raise), s * (1 + Math.abs(raise) * 0.15), side * s, lit);
      }
      R.sprite("surface", S[`crab${v}_body`], this.x, this.y, a, s, s, lit);
    }
  }
  class Frog {
    constructor(variant, rnd) {
      Object.assign(this, {
        variant,
        rnd,
        x: 0,
        y: 0,
        angle: rnd() * TAU,
        home: -1,
        u: 0,
        v: 0,
        size: 0.88 + rnd() * 0.26,
        state: "hidden",
        perch: true,
        alpha: 0,
        timer: 0.5 + rnd() * 4,
        stroke: rnd() * TAU,
        ripple: 0,
        speed: 0,
        hop: 0,
        hopNow: 0,
        t: 0,
        dur: 1,
        from: [0, 0],
        to: [0, 0],
        land: "water",
        nextRock: null,
        target: null,
        breath: rnd() * TAU,
        bob: 0,
        croak: 0,
        throat: 0
      });
      this.ripple = Math.floor(this.stroke / TAU);
    }
    at(R, homes, h, u, v) {
      const [x, y, rx, ry] = homes[h];
      return R.imageToScreen(x + u * rx, y + v * ry);
    }
    waterTarget(scene, near) {
      const spots = scene.frogSpots, r = this.rnd, scale = scene.scale;
      let pool = spots;
      if (near) {
        const close = spots.filter((p2) => {
          const d = Math.hypot(p2[0] - this.x, p2[1] - this.y);
          return d > 40 * scale && d < 360 * scale;
        });
        if (close.length) pool = close;
      }
      if (!pool.length) return null;
      const p = pool[Math.floor(r() * pool.length)];
      return scene.sim.habitat.project(p[0], p[1], 18 * scale);
    }
    rockTarget(scene) {
      const homes = scene.frogHomes, r = this.rnd;
      if (!homes.length) return null;
      const pool = homes.filter((h) => h !== this.home), list = pool.length ? pool : homes;
      const a = r() * TAU, d = Math.sqrt(r()) * 0.5;
      return { home: list[Math.floor(r() * list.length)], u: Math.cos(a) * d, v: Math.sin(a) * d };
    }
    emerge(scene) {
      const r = this.rnd, rock = scene.frogHomes.length && r() < 0.65;
      if (rock) {
        const a = r() * TAU, d = Math.sqrt(r()) * 0.5;
        this.home = scene.frogHomes[Math.floor(r() * scene.frogHomes.length)];
        this.u = Math.cos(a) * d;
        this.v = Math.sin(a) * d;
        [this.x, this.y] = this.at(scene.R, scene.frogHomeDefs, this.home, this.u, this.v);
        this.perch = true;
        this.state = "rest";
      } else {
        const p = this.waterTarget(scene, false);
        if (!p) {
          this.timer = 1;
          return;
        }
        [this.x, this.y] = p;
        this.home = -1;
        this.perch = false;
        this.state = "float";
      }
      this.angle = r() * TAU;
      this.alpha = 0;
      this.hopNow = 0;
      this.timer = 2 + r() * 5;
    }
    beginLeap(scene, tx, ty, land, rock = null) {
      const d = Math.hypot(tx - this.x, ty - this.y);
      this.from = [this.x, this.y];
      this.to = [tx, ty];
      this.t = 0;
      this.dur = clamp(0.38 + d / (520 * scene.scale), 0.4, 1.15);
      this.hop = clamp(d * 0.16, 12, 56) * scene.scale * this.size;
      this.land = land;
      this.nextRock = rock;
      this.state = "leap";
      this.angle = Math.atan2(ty - this.y, tx - this.x);
    }
    choose(scene) {
      const r = this.rnd, water = this.waterTarget(scene, true), rock = this.rockTarget(scene);
      const toRock = this.perch ? r() < 0.2 : r() < 0.45;
      if (toRock && rock) {
        const [tx, ty] = this.at(scene.R, scene.frogHomeDefs, rock.home, rock.u, rock.v);
        this.beginLeap(scene, tx, ty, "rock", rock);
      } else if (water) {
        const d = Math.hypot(water[0] - this.x, water[1] - this.y);
        if (this.perch || d > 340 * scene.scale) this.beginLeap(scene, water[0], water[1], "water");
        else {
          this.state = "swim";
          this.target = water;
          this.timer = 4 + r() * 4;
        }
      } else this.timer = 1 + r() * 2;
    }
    startle(x, y, radius, scene) {
      if (this.state === "hidden" || this.state === "leap" || Math.hypot(this.x - x, this.y - y) > radius) return;
      const spots = scene.frogSpots.filter((p2) => Math.hypot(p2[0] - x, p2[1] - y) > radius * 0.8);
      const p = spots.length ? spots[Math.floor(this.rnd() * spots.length)] : null;
      const to = p && scene.sim.habitat.project(p[0], p[1], 18 * scene.scale);
      if (!to) return;
      this.beginLeap(scene, to[0], to[1], "water");
      this.dur *= 0.75;
      scene.R.drop(this.x, this.y, 5 * scene.scale, 0.08);
    }
    update(dt, scene, settings) {
      const r = this.rnd, scale = scene.scale;
      const allowed = settings.frogs !== false && scene.frogCount > 0 && settings.weather !== "snow";
      if (!allowed) {
        this.alpha = Math.max(0, this.alpha - dt * 1.6);
        if (this.alpha <= 0) this.state = "hidden";
        return;
      }
      if (this.state === "hidden") {
        this.timer -= dt;
        if (this.timer <= 0 && scene.frogSpots.length) this.emerge(scene);
        return;
      }
      this.alpha = Math.min(1, this.alpha + dt * 1.4);
      this.breath += dt;
      if (this.croak > 0) this.croak -= dt;
      else if ((this.state === "rest" || this.state === "float") && r() < dt * (settings.night ? 0.3 : 0.12)) this.croak = 1.15;
      const call = this.croak > 0 ? Math.pow(Math.max(0, Math.sin((1.15 - this.croak) * 9.5)), 1.4) : 0;
      this.throat = Math.max(0.12 + 0.1 * Math.sin(this.breath * 2.4), call);
      this.bob = Math.sin(this.breath * 1.6) * 0.7 * scale;
      if (this.state === "rest" || this.state === "float") {
        this.timer -= dt;
        if (this.state === "rest" && this.home >= 0 && scene.frogHomeDefs[this.home])
          [this.x, this.y] = this.at(scene.R, scene.frogHomeDefs, this.home, this.u, this.v);
        if (this.timer <= 0) this.choose(scene);
        return;
      }
      if (this.state === "swim") {
        const t = this.target, dx = t[0] - this.x, dy = t[1] - this.y, d = Math.hypot(dx, dy);
        const want = Math.atan2(dy, dx);
        this.angle += clamp(wrap(want - this.angle), -dt * 3.4, dt * 3.4);
        this.stroke += dt * TAU * 1.15;
        const power = Math.max(0, Math.sin(this.stroke));
        this.speed += (power * 52 * scale - this.speed) * Math.min(1, dt * 5);
        this.x += Math.cos(this.angle) * this.speed * dt;
        this.y += Math.sin(this.angle) * this.speed * dt;
        const safe = scene.sim.habitat.project(this.x, this.y, 17 * scale);
        if (safe) [this.x, this.y] = safe;
        const beat = Math.floor(this.stroke / TAU);
        if (beat !== this.ripple) {
          this.ripple = beat;
          if (scene.R.ripples !== false) scene.R.drop(this.x - Math.cos(this.angle) * 10 * scale, this.y - Math.sin(this.angle) * 10 * scale, 4 * scale, 0.06);
        }
        this.timer -= dt;
        if (d < 18 * scale || this.timer <= 0) {
          this.state = "float";
          this.perch = false;
          this.timer = 1.5 + r() * 4;
        }
        return;
      }
      if (this.state === "leap") {
        this.t += dt / this.dur;
        const k = clamp(this.t, 0, 1), e = k * k * (3 - 2 * k);
        this.x = this.from[0] + (this.to[0] - this.from[0]) * e;
        this.y = this.from[1] + (this.to[1] - this.from[1]) * e;
        this.hopNow = Math.sin(Math.PI * k) * this.hop;
        if (this.t >= 1) {
          this.hopNow = 0;
          this.perch = this.land === "rock";
          if (this.perch && this.nextRock) {
            this.home = this.nextRock.home;
            this.u = this.nextRock.u;
            this.v = this.nextRock.v;
          } else this.home = -1;
          if (!this.perch) scene.R.drop(this.x, this.y, 9 * scale, 0.18);
          this.state = this.perch ? "rest" : "float";
          this.timer = 2 + r() * 5;
        }
      }
    }
    draw(R, scale, look) {
      if (this.state === "hidden" || this.alpha <= 0) return;
      const S = R.sprites, v = this.variant, s = scale * 1 * this.size, A = this.alpha;
      const lift = this.state === "leap" ? this.hopNow : 0;
      const bob = this.state === "rest" || this.state === "float" ? this.bob : 0;
      const x = this.x, y = this.y - lift + bob;
      const a = this.angle, c = Math.cos(a), si = Math.sin(a);
      const at = (lx, ly) => [x + (lx * c - ly * si) * s, y + (lx * si + ly * c) * s];
      const lit = [look.bright * look.tint[0] * A, look.bright * look.tint[1] * A, look.bright * look.tint[2] * A, A];
      const layer = lift > 2 * scale ? "air" : "surface";
      const off = (3 + lift * 0.18) * scale, dx = look.shadowDir[0] * off, dy = look.shadowDir[1] * off + lift;
      const fade = clamp(1 - lift / (90 * scale), 0.35, 1);
      R.sprite(lift > 2 * scale ? "airShadow" : "surface", S[`frog${v}_body`], this.x + dx, this.y + dy, a, s * 1.04, s * 1.04, [0, 0, 0, 0.3 * A * fade]);
      const part = (name, lx, ly, ang, flip, color = lit, size = s) => {
        const [px, py] = at(lx, ly);
        R.sprite(layer, S[`frog${v}_${name}`], px, py, ang, size, flip ? -size : size, color);
      };
      const kicked = this.state === "swim" || this.state === "leap";
      for (const side of [1, -1]) {
        const k = this.state === "swim" ? Math.max(0, Math.sin(this.stroke + (side > 0 ? 0 : Math.PI))) : this.state === "leap" ? 0.85 : 0;
        part("hind", -10, side * 5.4, a + side * (1.95 + k * 0.8), side < 0);
      }
      const [tx, ty] = at(8, 0), ts = s * (0.5 + 0.5 * this.throat);
      R.sprite(layer, S[`frog${v}_throat`], tx, ty, a, ts, ts, [lit[0], lit[1], lit[2], A * (0.08 + 0.55 * this.throat)]);
      for (const side of [1, -1]) {
        const swing = kicked ? 0.12 * Math.sin(this.stroke + side) : 0;
        part("front", 7, side * 5.2, a + side * (0.6 + swing), side < 0);
      }
      part("body", 0, 0, a, false, lit, s * (1 + (this.state === "leap" ? 0.06 : 0)));
    }
  }
  const CHAT_LINES = {
    greedy: ["\u90A3\u8FB9\u597D\u50CF\u53C8\u6389\u4E86\u4E00\u7C92", "\u6211\u5148\u53BB\u770B\u770B", "\u4ECA\u5929\u7684\u98DF\u4E0D\u592A\u591F"],
    timid: ["\u4F60\u542C\u89C1\u4EC0\u4E48\u4E86\u5417", "\u5C0F\u58F0\u4E00\u70B9", "\u6C34\u91CC\u597D\u50CF\u6709\u52A8\u9759"],
    loner: ["\u2026\u2026", "\u55EF", "\u522B\u8DDF\u7740\u6211"],
    tame: ["\u4E00\u8D77\u6E38\u5427", "\u4F60\u4ECA\u5929\u6C14\u8272\u4E0D\u9519", "\u518D\u5F85\u4E00\u4F1A\u513F"]
  };
  class PondScene {
    constructor(R, sim, rnd = Math.random) {
      this.R = R;
      this.sim = sim;
      this.rnd = rnd;
      this.time = 0;
      this.w = 1;
      this.h = 1;
      this.scale = 1;
      this.chats = [];
      this.nextChat = 6;
      this.turtles = [0, 1].map((v) => new Turtle(v, rnd));
      this.butterflies = [0, 1, 2].map((s) => new Butterfly(s, rnd));
      this.dragonflies = [0, 1].map((s) => new Dragonfly(s, rnd));
      this.crabs = [0, 1, 0].map((v) => new Crab(v, rnd));
      this.crabHomes = [];
      this.crabTaken = [];
      this.frogs = [0, 1, 0, 1].map((v, i) => new Frog(v, randomSeed(5071 + i * 977)));
      this.frogHomes = [];
      this.frogHomeDefs = [];
      this.frogSpots = [];
      this.frogCount = 0;
      this.activeFrogs = [];
      this.petals = [];
      this.flies = [];
      this.lures = [];
      this.rain = [];
      this.snow = [];
      this.splashes = [];
      this.motes = [];
      this.wakes = /* @__PURE__ */ new Map();
      this.lotusPlants = [];
      this.plantRipples = [];
      this.waterRipples = [];
      this.lotusBuds = [];
      this.bloomStart = 0;
      this.lanterns = [];
      this.sparkles = [];
      this.setSeason("spring");
      this.bolts = [];
      this.nextBolt = 15;
      this.events = [];
      this.calm = !!(root.matchMedia && root.matchMedia("(prefers-reduced-motion: reduce)").matches);
      this.wetCover = 0;
      this.look = lookFor("sunny", false);
      this.look.shadowDir = [0.7, 0.72];
      this.lookTargets = null;
      this.lookTarget = lookFor("sunny", false);
      this.depthItems = [];
      this.driftSample = {};
      this.moonAt = [0, 0];
      this.moonHome = null;
      this.nightWindow = null;
      this.moonDisc = [0, 0, 1, 0];
      this.moonFade = 0;
      this.pose = new Float32Array((BODY.segments + 1) * 4);
      this.spots = [];
      this.finTint = PALETTES.map((p) => [...rgb(p.fin), 0.9]);
    }
    setSeason(season) {
      var _a;
      this.season = season in POND_MAPS ? season : "spring";
      this.map = POND_MAPS[this.season];
      this.insects = SEASONAL_INSECTS[this.season];
      this.activeButterflies = this.butterflies.filter((b) => this.insects.butterflies.includes(b.species));
      this.activeDragonflies = this.dragonflies.filter((d) => this.insects.dragonflies.includes(d.species));
      for (const b of this.butterflies) Object.assign(b, { target: null, state: "fly", vx: 0, vy: 0, alt: 0.8, timer: 0, glide: 0 });
      for (const d of this.dragonflies) Object.assign(d, { target: null, state: "hover", vx: 0, vy: 0, alt: 0.7, timer: 1, touched: false });
      this.flies.length = 0;
      const driftDefs = ((_a = root.POND_DRIFTERS) == null ? void 0 : _a[this.season]) || [];
      this.floaterDefs = floaterDefinitions(this.season);
      this.lotusDefs = this.floaterDefs.filter((f) => f[3] === "f" && f[2] > 25);
      const rnd = this.rnd, rank = (f) => ({ r: 0, l: 1, f: f[2] > 25 ? 4 : 2, b: 3 })[f[3]];
      this.drifters = driftDefs.map((d) => __spreadProps(__spreadValues({}, d), { x: 0, y: 0, a: 0, vx: 0, vy: 0, flow: rnd() * TAU, aim: rnd() * TAU, turnIn: 5 + rnd() * 9, speed: 2.8 + rnd() * 2.8, spin: (rnd() - 0.5) * 0.12, phase: rnd() * TAU, visible: false }));
      this.floaters = this.floaterDefs.map((f) => ({ f, p: [rnd() * TAU, rnd() * TAU, rnd() * TAU, rnd() * TAU], sp: 0.8 + rnd() * 0.4, seed: rnd(), snow: 1, ja: 0, jv: 0, ox: 0, oy: 0, vx: 0, vy: 0, dx: 0, dy: 0 })).sort((a, b) => rank(a.f) - rank(b.f) || b.f[2] - a.f[2]);
      this.crabHomeDefs = this.season === "spring" ? CRAB_HOMES : this.floaterDefs.filter((f) => f[3] === "r").map(([x, y, rx, , ry]) => [x, y, rx * 0.6, ry * 0.6]);
      // 一个巢位都没有的话（季节表被改坏了），退回春天那组，别让螃蟹无处可站。
      if (!this.crabHomeDefs.length) this.crabHomeDefs = CRAB_HOMES;
      for (const c of this.crabs) {
        c.homes = this.crabHomeDefs;
        c.home = 0;
        c.state = "hidden";
        c.alpha = 0;
        c.timer = 1 + rnd() * 5;
      }
      this.frogCount = SEASONAL_FROGS[this.season] || 0;
      this.activeFrogs = this.frogs.slice(0, this.frogCount);
      this.frogHomeDefs = this.floaterDefs.filter((f) => f[3] === "r").map(([x, y, rx, , ry]) => [x, y, rx * 0.55, ry * 0.55]);
      for (const f of this.frogs) Object.assign(f, { state: "hidden", alpha: 0, home: -1, perch: true, hopNow: 0, timer: 0.5 + f.rnd() * 3 });
      this.petals.length = 0;
      this.splashes.length = 0;
      this.rain.length = 0;
      this.wakes.clear();
      this.waterRipples.length = 0;
      this.snowCover = 0;
      this.wetCover = 0;
      this.bloomStart = this.time;
      this.lotusBuds = [];
    }
    // 虫子的出场：**只看环境，不看开关**（池塘里已经没有虫子的开关了）。
    //
    //   · 季节：哪几种虫（见上面的 SEASONAL_INSECTS），冬天一只都没有；
    //   · 天气：雨雪天躲起来，晴和多云才出来；
    //   · 昼夜：白天是蝴蝶和蜻蜓，夜里是萤火虫。
    //
    // Android 侧算的是同一套（见 PondInsects），这里再判一遍是为了不依赖推送、也不会漏判。
    insectAllowed(settings, kind) {
      const weather = settings.weather || "sunny";
      // 雨雪天躲起来。
      if (weather === "rain" || weather === "snow") return false;
      // 冬天太冷，没有虫。
      if (this.season === "winter") return false;
      // 夜里换萤火虫。
      if (kind === "firefly") return !!settings.night;
      return !settings.night;
    }
    butterflyWeather(settings) {
      return this.activeButterflies.length > 0 && this.insectAllowed(settings, "butterfly");
    }
    dragonflyWeather(settings) {
      return this.activeDragonflies.length > 0 && this.insectAllowed(settings, "dragonfly");
    }
    fireflyWeather(settings) {
      return this.insects.fireflies > 0 && this.insectAllowed(settings, "firefly");
    }
    // What two koi say when they meet. Each koi speaks out of its own temperament.
    updateChat(dt, settings) {
      keep(this.chats, (c) => c.until > this.time);
      if (!settings.chat) {
        if (this.chats.length) this.chats.length = 0;
        this.nextChat = 5;
        return;
      }
      this.nextChat -= dt;
      if (this.nextChat > 0) return;
      this.nextChat = this.spawnChat() ? 15 + this.rnd() * 18 : 4 + this.rnd() * 6;
    }
    // Looks for two koi that keep each other company and happen to be side by side right now.
    spawnChat() {
      const w = this.w, h = this.h;
      for (const a of this.sim.fish) {
        const b = this.sim.bestFriend(a);
        if (!b || !b.id || a.id >= b.id) continue;
        if (Math.hypot((a.x - b.x) * w, (a.y - b.y) * h) > 130) continue;
        const pool = CHAT_LINES[a.temper] || CHAT_LINES.tame;
        this.chats.push({ a, b, text: pool[Math.floor(this.rnd() * pool.length)], until: this.time + 5.5 });
        return true;
      }
      return false;
    }
    // Screen positions of the big lotus leaves a koi can shelter under when it rains.
    shelterPoints() {
      const out = [];
      for (const fl of this.floaters) {
        const f = fl.f;
        if (f[3] !== "l" || f[2] < 22) continue;
        const [sx, sy] = this.R.imageToScreen(f[0], f[1]);
        out.push({ x: sx, y: sy });
      }
      return out;
    }
    // Something disturbed the water at (x, y): crabs close by bolt for it and dive,
    // frogs hop into open water, turtles swim away.
    startle(x, y) {
      for (const c of this.crabs) c.startle(x, y, 130 * this.scale, this.R);
      for (const f of this.activeFrogs) f.startle(x, y, 150 * this.scale, this);
      for (const t of this.turtles) t.startle(x, y, this.w, this.h, 170 * this.scale, this.sim.habitat);
    }
    drop(x, y, r, s, rain = false) {
      keep(this.waterRipples, (p) => p.until > this.time);
      if (s > 0.05 && (rain || this.waterRipples.length < 2)) {
        if (!rain) this.waterRipples.push({ until: this.time + 1.8 });
        if (!rain || this.R.ripples !== false) this.R.drop(x, y, r, s * 0.65);
      }
      for (const p of this.petals) {
        if (p.visible === false) continue;
        const dx = p.x - x, dy = p.y - y, d = Math.hypot(dx, dy);
        if (d < r * 8 && d > 0) {
          p.vx += dx / d * s * 40;
          p.vy += dy / d * s * 40;
        }
      }
      for (const p of this.drifters) {
        if (p.visible === false) continue;
        const dx = p.x - x, dy = p.y - y, d = Math.hypot(dx, dy);
        if (d < r * 8 && d > 0) {
          p.vx += dx / d * s * 40;
          p.vy += dy / d * s * 40;
        }
      }
      if (s <= 0.08) return;
      for (const p of this.lotusPlants) {
        const dx = p.x - x, dy = p.y - y, d = Math.hypot(dx, dy), reach = 280 * this.scale + r;
        if (d > reach || this.plantRipples.length >= 96) continue;
        this.plantRipples.push({ p, at: this.time + Math.max(0, d - p.r - r) / (200 * this.scale), k: s * Math.exp(-d / (140 * this.scale)), nx: d ? dx / d : 0, ny: d ? dy / d : 1 });
      }
    }
    splash(x, y, s, leaf) {
      if (this.splashes.length > 260) return;
      const rnd = this.rnd, k = this.scale * s;
      this.splashes.push({ x, y, s: k, age: 0, life: leaf ? 0.3 : 0.38, ring: true, leaf });
      for (let i = 2 + Math.floor(rnd() * (leaf ? 4 : 3)); i > 0; i--) {
        const a = rnd() * TAU, v = (28 + rnd() * 52) * k;
        this.splashes.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, s: k * (0.6 + rnd() * 0.5), age: 0, life: 0.16 + rnd() * 0.16, ring: false });
      }
    }
    resetRainDrop(d, initial = false) {
      const rnd = this.rnd, lean = 0.12 + (this.rainK || 0) * 0.06;
      const x = rnd() * this.w, y = rnd() * this.h;
      d.water = rnd() < 0.42 && this.sim.isWater(x, y, 22 * this.scale) && !this.lotusPlants.some((p) => Math.hypot(p.x - x, p.y - y) < p.r);
      d.hitX = d.water ? x : rnd() * (this.w + 80) - 60;
      d.hitY = d.water ? y : this.h + 60;
      d.lean = lean;
      d.y = initial ? -60 + rnd() * (d.hitY + 60) : -60 - rnd() * 60;
      d.x = d.hitX - (d.hitY - d.y) * lean;
      return d;
    }
    rainImpact(d, rainK) {
      if (!this.sim.isWater(d.hitX, d.hitY, 22 * this.scale)) return;
      this.drop(d.hitX, d.hitY, (3 + d.z * 2) * this.scale, (0.22 + d.z * 0.2) * (0.7 + 0.5 * rainK), true);
      if (this.splashes.length < 260) this.splashes.push({ x: d.hitX, y: d.hitY, s: (1.7 + d.z) * this.scale, age: 0, life: 0.58 + d.z * 0.18, ring: true, rain: true });
    }
    // A raindrop landing on a leaf, flower or rock: splash where it struck, and knock the thing (lighter things jump more).
    hit(fl, rainK) {
      const rnd = this.rnd, [x, y, rx, kind, ry = rx, rot = 0] = fl.f, a = rnd() * TAU, r = Math.sqrt(rnd()) * 0.85, ex = Math.cos(a) * rx * r, ey = Math.sin(a) * ry * r;
      const [sx, sy] = this.R.imageToScreen(x + ex * Math.cos(rot) - ey * Math.sin(rot), y + ex * Math.sin(rot) + ey * Math.cos(rot));
      this.splash(sx + fl.dx, sy + fl.dy, kind === "r" ? 0.8 : 0.65 + 0.25 * rainK, true);
      if (kind === "r") return;
      const light = kind === "b" ? 3 : kind === "f" ? rx > 25 ? 1.2 : 2 : clamp(22 / rx, 0.25, 1.6), side = (rnd() < 0.5 ? -1 : 1) * (0.4 + r);
      fl.jv += side * 0.045 * light * 8;
      fl.vx -= Math.cos(a) * r * light * 9;
      fl.vy -= Math.sin(a) * r * light * 9;
    }
    // A hand on the pond's plants: the lotus dips, rain water runs off a wet leaf, settled snow slides
    // off a rock or floating flower, and summer fireflies bolt away. True when the tap hit a plant.
    touchSeasons(x, y) {
      var _a;
      this.disturbFlies(x, y, 110 * this.scale);
      for (const p of this.lotusPlants) {
        if (Math.hypot(p.x - x, p.y - y) > p.r * 0.92) continue;
        const dx = x - p.x, dy = y - p.y;
        p.vx += dx * 0.55;
        p.vy += dy * 0.55;
        p.jv += clamp(dx * 0.02, -0.3, 0.3);
        p.bv += 10;
        this.splash(p.x + dx * 0.25, p.y + dy * 0.25, 0.45, p.leaf);
        if (p.leaf && p.water > 0.15) this.pourLeaf(p, dx, dy);
        return true;
      }
      const [x0, y0] = this.R.imageToScreen(0, 0), [x1, y1] = this.R.imageToScreen(1, 0), k = Math.hypot(x1 - x0, y1 - y0);
      for (const fl of this.floaters) {
        const f = fl.f, kind = f[3], rx = f[2] * 1.08 * k, ry = (f[4] || f[2]) * 1.08 * k;
        const [sx, sy] = this.R.imageToScreen(f[0], f[1]), cx = sx + fl.dx, cy = sy + fl.dy, rot = f[5] || 0;
        const ca = Math.cos(-rot), sa = Math.sin(-rot), px = x - cx, py = y - cy, ex = px * ca - py * sa, ey = px * sa + py * ca;
        if (ex * ex / (rx * rx) + ey * ey / (ry * ry) > 1) continue;
        this.splash(x, y, kind === "r" ? 0.55 : 0.4, kind !== "r");
        if (this.snowCover > 0.06 && ((_a = fl.snow) != null ? _a : 1) > 0.25 && kind !== "b") {
          fl.snow = 0;
          for (let i = 0; i < 7; i++) {
            const a = this.rnd() * TAU, v = (26 + this.rnd() * 46) * this.scale;
            this.motes.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v - 18 * this.scale, g: 40 * this.scale, age: 0, life: 0.6 + this.rnd() * 0.45, s: (0.6 + this.rnd() * 0.4) * this.scale, snow: true });
          }
        } else {
          fl.jv += (this.rnd() - 0.5) * 0.35;
          fl.vx += (x - cx) * 0.35;
          fl.vy += (y - cy) * 0.35;
        }
        return true;
      }
      return false;
    }
    // Water gathered on a lotus leaf runs off its rim once the leaf is tipped, leaving rings below.
    pourLeaf(p, dx, dy) {
      const rnd = this.rnd, s = this.scale, base = Math.atan2(dy, dx), amount = p.water || 0;
      p.water = Math.max(0, amount - 0.3);
      for (let i = 0; i < 5 + Math.round(amount * 5); i++) {
        const a = base + (rnd() - 0.5) * 1.9, ex = p.x + Math.cos(a) * p.r * 0.78, ey = p.y + Math.sin(a) * p.r * 0.58;
        this.motes.push({ x: ex, y: ey, vx: Math.cos(a) * 30 * s, vy: Math.sin(a) * 30 * s + 18 * s, g: 26 * s, age: 0, life: 0.6 + rnd() * 0.4, s: (0.55 + rnd() * 0.35) * s });
      }
      for (let i = 0; i < 2 + Math.round(amount * 2); i++) {
        const a = base + (rnd() - 0.5) * 1.3;
        this.drop(p.x + Math.cos(a) * p.r * 1.05, p.y + Math.sin(a) * p.r * 0.75, 5 * s, 0.3);
      }
      p.jv += Math.cos(base) * 0.12;
    }
    // The moon's reflection is where a lantern is set adrift; anywhere else a tap still feeds the koi.
    moonLanternSpot(x, y) {
      return !!this.look.moon && Math.hypot(x - this.moonAt[0], y - this.moonAt[1]) < Math.max(90, 130 * this.scale);
    }
    // The night the reflection is walking: the followed city's sunset → sunrise, or — with no city
    // data, and for a 月下观鱼 switched on by hand — the system clock's own 18:00 → 06:00.
    setNightWindow(start, end) {
      this.nightWindow = Number.isFinite(start) && Number.isFinite(end) && end > start ? [start, end] : null;
    }
    moonNight(now) {
      if (this.nightWindow) return this.nightWindow;
      const day = new Date(now);
      day.setHours(0, 0, 0, 0);
      const dawn = day.getTime() + 6 * 36e5, dusk = day.getTime() + 18 * 36e5;
      return now < dawn ? [dusk - 864e5, dawn] : [dusk, dusk + 12 * 36e5];
    }
    // One night, one crossing: the reflection rises out of the east bank as the day ends, is carried
    // slowly west by the clock through the night, and sinks into the west bank at daybreak. Between
    // the two nodes — and all day — there is no moon on the water at all, so the pond keeps to the
    // real evening instead of looping every few minutes.
    updateMoonPath(now = Date.now()) {
      const home = this.moonHome;
      if (!home) return;
      const [start, end] = this.moonNight(now);
      this.moonFade = clamp(Math.min(now - start, end - now) / MOON_RISE, 0, 1);
      const t = clamp((now - start) / (end - start), 0, 1);
      this.moonAt[0] = this.w * 0.2 + this.w * 0.6 * t;
      this.moonAt[1] = home[1];
    }
    releaseLantern(x, y) {
      const safe = this.sim.habitat ? this.sim.habitat.project(x, y, 14 * this.scale) : [x, y];
      if (!safe) return false;
      const rnd = this.rnd, s = (0.62 + rnd() * 0.1) * this.scale;
      this.lanterns.push({ x: safe[0], y: safe[1], a: rnd() * TAU, flow: rnd() * TAU, phase: rnd() * TAU, spin: (rnd() - 0.5) * 0.06, age: 0, life: 15 * 60, s, r: 22 * s, vx: 0, vy: 0, bump: 0 });
      if (this.lanterns.length > 5) this.lanterns.shift();
      this.drop(safe[0], safe[1], 8 * this.scale, 0.45);
      return true;
    }
    // Moonlight scattered when the surface is disturbed at night: every glint belongs to the ring the
    // tap sends out, starting near the touch and riding its own bearing outward with the wave, then
    // twinkling away. Daylight and a still pond leave nothing behind.
    glimmer(x, y, k = 1) {
      const moon = this.look.moon || 0;
      if (!moon || !this.sim.isWater(x, y, 4)) return;
      const rnd = this.rnd, n = Math.round((16 + rnd() * 12) * k), s = this.scale;
      const speed = this.R.ripples ? 190 : 64;
      for (let i = 0; i < n; i++) {
        const a = rnd() * TAU;
        this.sparkles.push({
          cx: x,
          cy: y,
          a,
          r: (4 + rnd() * 22) * s,
          vr: speed * (0.88 + rnd() * 0.24),
          drift: (rnd() - 0.5) * 0.5,
          age: 0,
          life: 1.15 + rnd() * 1,
          s: (0.26 + rnd() * 0.7) * s * (0.85 + 0.3 * k),
          ph: rnd() * TAU,
          fq: 7 + rnd() * 11
        });
      }
      if (this.sparkles.length > 260) this.sparkles.splice(0, this.sparkles.length - 260);
    }
    // Lanterns and the floating blossoms bump instead of sliding through one another: both take a small
    // shove, a ripple marks the meeting point, and they carry on with the current. Painted flowers that
    // are part of the surface only turn the lantern aside.
    separateLanterns() {
      if (!this.lanterns.length) return;
      const k = this.scale, rnd = this.rnd;
      const settle = (o, r) => {
        if (!this.sim.habitat) return;
        const safe = this.sim.habitat.project(o.x, o.y, r);
        if (safe) {
          o.x = safe[0];
          o.y = safe[1];
        }
      };
      for (let i = 0; i < this.lanterns.length; i++) {
        const l = this.lanterns[i];
        for (let j = i + 1; j < this.lanterns.length; j++) {
          const o = this.lanterns[j], dx = o.x - l.x, dy = o.y - l.y, d = Math.hypot(dx, dy), min = l.r + o.r;
          if (d >= min) continue;
          const a = d > 0.01 ? Math.atan2(dy, dx) : rnd() * TAU, nx = Math.cos(a), ny = Math.sin(a), push = (min - d) * 0.5;
          l.x -= nx * push;
          l.y -= ny * push;
          o.x += nx * push;
          o.y += ny * push;
          l.vx -= nx * 22 * k;
          l.vy -= ny * 22 * k;
          o.vx += nx * 22 * k;
          o.vy += ny * 22 * k;
        }
        for (const p of this.drifters) {
          if (!p.visible) continue;
          const dx = p.x - l.x, dy = p.y - l.y, d = Math.hypot(dx, dy), min = l.r + p.r * 0.78;
          if (d >= min) continue;
          const a = d > 0.01 ? Math.atan2(dy, dx) : rnd() * TAU, nx = Math.cos(a), ny = Math.sin(a), push = min - d;
          l.x -= nx * push * 0.55;
          l.y -= ny * push * 0.55;
          p.x += nx * push * 0.45;
          p.y += ny * push * 0.45;
          l.vx -= nx * 24 * k;
          l.vy -= ny * 24 * k;
          l.flow = Math.atan2(-ny, -nx) + (rnd() - 0.5) * 0.4;
          p.vx += nx * 30 * k;
          p.vy += ny * 30 * k;
          p.aim = Math.atan2(ny, nx) + (rnd() - 0.5) * 0.7;
          p.turnIn = 3 + rnd() * 4;
          settle(p, p.r);
          if (this.time > (l.bump || 0)) {
            l.bump = this.time + 0.7;
            this.drop((l.x + p.x) / 2, (l.y + p.y) / 2, 6 * k, 0.2);
          }
        }
        for (const fl of this.floaters) {
          const f = fl.f, kind = f[3];
          if (kind !== "f" && kind !== "b") continue;
          const [sx, sy] = this.R.imageToScreen(f[0], f[1]), cx = sx + fl.dx, cy = sy + fl.dy;
          const rr = Math.max(f[2], f[4] || f[2]) * this.driftBasis.k * 1.08;
          const dx = l.x - cx, dy = l.y - cy, d = Math.hypot(dx, dy), min = l.r + rr * 0.55;
          if (d >= min) continue;
          const a = d > 0.01 ? Math.atan2(dy, dx) : rnd() * TAU, nx = Math.cos(a), ny = Math.sin(a);
          l.x = cx + nx * min;
          l.y = cy + ny * min;
          l.vx += nx * 26 * k;
          l.vy += ny * 26 * k;
          l.flow = Math.atan2(ny, nx) + (rnd() - 0.5) * 0.5;
          if (this.time > (l.bump || 0)) {
            l.bump = this.time + 0.7;
            this.drop(l.x, l.y, 5 * k, 0.16);
          }
        }
        settle(l, 12 * k);
      }
    }
    // A hand-held light for a summer night: fireflies inside its glow steer over and circle it. Only one
    // is ever held, so summoning again moves that same light instead of stacking a brighter one.
    summonLure(x, y) {
      const lure = this.lures[0];
      if (lure) Object.assign(lure, { x, y, age: 0 });
      else this.lures.push({ x, y, age: 0, life: 10 });
      return true;
    }
    // Full for a breath, then a long dim tail; the circle of influence narrows with it.
    lureGlow(l) {
      const t = clamp(l.age / l.life, 0, 1);
      return Math.min(1, l.age / 0.7) * (1 - t) * (1 - t * 0.35);
    }
    // Fireflies scatter from a hand or a dropping pellet, then settle back into their slow wander.
    disturbFlies(x, y, radius) {
      for (const f of this.flies) {
        const dx = f.x - x, dy = f.y - y, d = Math.hypot(dx, dy);
        if (d > radius) continue;
        const k = 1 - d / radius;
        f.a = Math.atan2(dy, dx) + (this.rnd() - 0.5) * 0.6;
        f.x += dx / (d || 1) * 22 * k;
        f.y += dy / (d || 1) * 22 * k;
        f.p += 0.9 * k;
        f.kick = Math.max(f.kick || 0, 1.4 * k);
      }
    }
    layout(w, h) {
      this.w = w;
      this.h = h;
      this.scale = clamp(Math.min(w, h) / 800, 0.62, 1.12);
      this.rain.length = 0;
      keep(this.splashes, (p) => !p.rain);
      const R = this.R, inside = ([x, y]) => x > 20 && x < w - 20 && y > 20 && y < h - 20;
      this.spots = this.floaterDefs.filter((f) => f[3] !== "r" && f[2] > 25).map(([x, y]) => R.imageToScreen(x, y)).filter(inside);
      this.buds = this.floaterDefs.filter((f) => f[3] === "b").map(([x, y, rx, k2, ry = rx, rot = 0]) => R.imageToScreen(x - Math.sin(rot) * ry * 0.7, y - Math.cos(rot) * ry * 0.7)).filter(inside);
      for (const d of this.dragonflies) {
        d.x = -1;
        d.state = "hover";
        d.timer = 1;
      }
      const [x0, y0] = R.imageToScreen(0, 0), [x1, y1] = R.imageToScreen(1, 0), k = Math.hypot(x1 - x0, y1 - y0);
      this.sim.obstacles = [];
      this.sim.setHabitat(new PondHabitat(w, h, (x, y) => R.imageToScreen(x, y), this.map));
      const [x2, y2] = R.imageToScreen(0, 1);
      this.driftBasis = { x0, y0, ux: x1 - x0, uy: y1 - y0, vx: x2 - x0, vy: y2 - y0, k, angle: Math.atan2(y1 - y0, x1 - x0) };
      for (const p of this.drifters) {
        [p.x, p.y] = R.imageToScreen(p.ix, p.iy);
        p.s = k;
        p.r = Math.hypot(p.w, p.h) * k / 2 + 3 * this.scale;
        p.visible = p.x > p.r && p.x < w - p.r && p.y > p.r && p.y < h - p.r;
        if (p.visible) {
          const safe = this.sim.habitat.project(p.x, p.y, p.r);
          p.visible = !!safe;
          if (safe) {
            [p.x, p.y] = safe;
            this.rememberDrifter(p);
          }
        }
      }
      for (const p of this.petals) {
        p.x *= this.prevW ? w / this.prevW : 1;
        p.y *= this.prevH ? h / this.prevH : 1;
        p.r = 12 * p.s * this.scale;
        const safe = this.sim.habitat.project(p.x, p.y, p.r);
        if (safe) [p.x, p.y] = safe;
        else p.age = p.life;
      }
      for (const l of this.lanterns) {
        const safe = this.sim.habitat.project(l.x, l.y, 12 * this.scale);
        if (safe) [l.x, l.y] = safe;
        else l.age = l.life;
      }
      this.plantRipples.length = 0;
      const probe = R.imageToScreen(1e3, 1e3), map = POND_MAPS[this.season];
      const scale = Math.min(probe[0] / 1e3, probe[1] / 1e3);
      const [ix, iy] = scale < 0.5 ? R.imageToScreen(map.width * 0.234, map.height * 0.625) : R.imageToScreen(690, 930);
      this.lotusPlants = LOTUS_PLANTS[this.season].map(([sprite, dx, dy, size, angle], i) => {
        const s = size * this.scale, leaf = sprite.includes("Leaf"), r = (leaf ? 48 : sprite === "lotusStem" ? 82 : 72) * s, motionMargin = 50 * this.scale;
        const [x, y] = this.sim.habitat.project(ix + dx * this.scale, iy + dy * this.scale, r + motionMargin);
        return { sprite, x, y, s, angle, phase: i * 2.17, r, leaf, motionMargin, rootOffset: sprite === "lotusFlower" ? 30 * s : 0, water: leaf ? 0.35 : 0, pool: leaf ? 0.35 : 0, ox: 0, oy: 0, vx: 0, vy: 0, ja: 0, jv: 0, bend: 0, bv: 0 };
      });
      for (const p of this.lotusPlants) {
        if (p.sprite === "lotusFlower" || p.sprite === "lotusLeaf") this.spots.push([p.x, p.y]);
        if (p.sprite === "lotusBud") this.buds.push([p.x, p.y - 15 * p.s]);
      }
      this.lotusBuds = this.season === "summer" ? SUMMER_BUDS.map(([dx, dy, size, angle], i) => {
        const s = size * this.scale, r = 72 * s, motionMargin = 20 * this.scale;
        const at = this.sim.habitat.project(ix + dx * this.scale, iy + dy * this.scale, r + motionMargin);
        if (!at) return null;
        return { sprite: "lotusBud", gen: i + 1, x: at[0], y: at[1], s, angle, phase: (i + 2) * 2.17, r, leaf: false, motionMargin, rootOffset: 0, ox: 0, oy: 0, vx: 0, vy: 0, ja: 0, jv: 0, bend: 0, bv: 0 };
      }).filter(Boolean) : [];
      this.targets = [];
      this.targetArea = 0;
      for (const fl of this.floaters) {
        const [x, y, rx, , ry = rx] = fl.f, [sx, sy] = R.imageToScreen(x, y), r = Math.max(rx, ry) * k;
        if (sx + r < 0 || sx - r > w || sy + r < 0 || sy - r > h) continue;
        this.targetArea += Math.PI * rx * ry * k * k;
        this.targets.push([this.targetArea, fl]);
      }
      this.crabHomes = this.crabHomeDefs.map((c, i) => [i, R.imageToScreen(c[0], c[1])]).filter(([, [x, y]]) => x > 30 && x < w - 30 && y > 30 && y < h - 30).map(([i]) => i);
      // 巢位全被裁到画面外时（竖屏、双屏裁切），留一个离画面中心最近的。
      // 不然就算 crabsOut 为 true 也出不来洞：Crab.update 里 homes.length 为 0 就永远藏着。
      if (!this.crabHomes.length && this.crabHomeDefs.length) {
        let best = 0, bestD = Infinity;
        this.crabHomeDefs.forEach((c, i) => {
          const [x, y] = R.imageToScreen(c[0], c[1]);
          const d = Math.hypot(x - w / 2, y - h / 2);
          if (d < bestD) { bestD = d; best = i; }
        });
        this.crabHomes = [best];
      }
      for (const c of this.crabs) if (!this.crabHomes.includes(c.home)) {
        c.state = "hidden";
        c.timer = 1 + this.rnd() * 5;
      }
      this.frogHomes = this.frogHomeDefs.map((c, i) => [i, R.imageToScreen(c[0], c[1])]).filter(([, [x, y]]) => x > 30 && x < w - 30 && y > 30 && y < h - 30).map(([i]) => i);
      this.frogSpots = [];
      const margin = 34 * this.scale;
      for (let gy = 1; gy <= 7; gy++) for (let gx = 1; gx <= 9; gx++) {
        const [sx, sy] = R.imageToScreen(2560 * gx / 10, 1440 * gy / 8);
        if (sx < margin || sx > w - margin || sy < margin || sy > h - margin) continue;
        const safe = this.sim.habitat.project(sx, sy, 20 * this.scale);
        if (safe) this.frogSpots.push(safe);
      }
      for (const f of this.frogs) if (f.state !== "hidden" && (f.x < 0 || f.x > w || f.y < 0 || f.y > h)) {
        f.state = "hidden";
        f.alpha = 0;
        f.timer = 0.5 + f.rnd() * 2;
      }
      this.causticCell = clamp(Math.min(w, h) / 7, 70, 150);
      const [mx, my] = R.imageToScreen(1e3, 255);
      this.moonHome = [clamp(mx, w * 0.2, w * 0.8), clamp(my, h * 0.15, h * 0.5)];
      this.moonAt[0] = this.moonHome[0];
      this.moonAt[1] = this.moonHome[1];
      this.phaseAt = 0;
      for (const b of this.butterflies) {
        if (b.x < 0) {
          b.x = this.rnd() * w;
          b.y = this.rnd() * h;
        } else {
          b.x *= w / this.prevW;
          b.y *= h / this.prevH;
        }
        b.target = null;
        b.state = "fly";
      }
      this.prevW = w;
      this.prevH = h;
    }
    setLook(weather, night, dt, amounts = {}, nightK = night ? 1 : 0) {
      const rain = amounts.rainAmount === void 0 ? 0.5 : amounts.rainAmount, snow = amounts.snowAmount === void 0 ? 0.5 : amounts.snowAmount;
      let targets = this.lookTargets;
      if (!targets || targets.weather !== weather || targets.rain !== rain || targets.snow !== snow) {
        targets = this.lookTargets = { weather, rain, snow, day: lookFor(weather, false, rain, snow), night: lookFor(weather, true, rain, snow) };
      }
      const target = copyLook(this.lookTarget, targets.day);
      if (nightK > 0) lerpLook(target, targets.night, clamp(nightK, 0, 1));
      target.moon *= this.moonFade;
      // 主机给的整体亮度倍率（设置里的「画面亮度」）。按 nightK 衰减到 1：
      // 夜景保持该有的暗，只提亮白天，跟「夜景不提亮」的约定一致。
      const brightK = window.__pondBright || 1;
      if (brightK !== 1) {
        const kk = 1 + (brightK - 1) * (1 - clamp(nightK, 0, 1));
        target.bright *= kk;
        target.sat *= Math.sqrt(kk);
      }
      if (dt === void 0) {
        const dir = this.look.shadowDir;
        this.look = copyLook({}, target);
        this.look.shadowDir = dir;
      } else lerpLook(this.look, target, 1 - Math.exp(-dt * 1.1));
      if (target.cloudCover === 0) {
        this.look.cloudCover = 0;
        this.look.cloudShade = 0;
      }
      const span = Math.max(this.w, this.h);
      Object.assign(this.look, { sun: [-0.45, 0.45, 0.77], moonDisc: this.moonDisc || [0, 0, 1, 0], causticCell: this.causticCell || 80, cloudWind: [0.021 * span, -7e-3 * span] });
    }
    update(dt, settings) {
      var _a, _b, _c;
      this.time += dt;
      this.updatePlants(dt);
      this.updateChat(dt, settings);
      if (this.highlight) {
        if (this.highlight.until > this.time) {
          this.highlightTick = (this.highlightTick || 0) - dt;
          if (this.highlightTick <= 0) {
            this.highlightTick = 0.45;
            const f = this.sim.fish.find((o) => o.id === this.highlight.id);
            if (f) this.drop(f.x * this.w, f.y * this.h, 24 * this.scale, 0.55);
          }
        } else this.highlight = null;
      }
      if (this.time - this.phaseAt > 60 || !this.phase) {
        this.phaseAt = this.time;
        this.phase = moonPhase();
      }
      this.updateMoonPath();
      this.moonDisc[0] = this.moonAt[0];
      this.moonDisc[1] = this.h - this.moonAt[1];
      this.moonDisc[2] = 26 * this.scale;
      this.moonDisc[3] = this.phase.angle;
      const rainK = clamp((_a = settings.rainAmount) != null ? _a : 0.5, 0, 1), snowK = clamp((_b = settings.snowAmount) != null ? _b : 0.5, 0, 1);
      this.snowCover = settings.weather === "snow" ? Math.min(snowK * 0.9, (this.snowCover || 0) + dt * (4e-3 + 0.02 * snowK)) : Math.max(0, (this.snowCover || 0) - dt * 0.012);
      this.look.snowCover = this.snowCover;
      this.wetCover = settings.weather === "rain" ? Math.min(1, (this.wetCover || 0) + dt * (0.04 + 0.1 * rainK)) : Math.max(0, (this.wetCover || 0) - dt * 0.02);
      this.look.wetCover = this.wetCover;
      const { w, h, scale, rnd } = this, weather = settings.weather;
      for (const p of this.lotusPlants) if (p.leaf) {
        p.water = weather === "rain" ? Math.min(1, p.water + dt * (0.12 + 0.22 * rainK)) : Math.max(0, p.water - dt * 6e-3);
        p.pool += (p.water - p.pool) * Math.min(1, dt * 2.2);
      }
      // 乌龟没有开关：冬天冬眠钻泥不出来，其它季节都在水面慢悠悠。
      // Android 侧（PondInsects.turtle）算的是同一套，这里再判一遍是防漏判。
      if (settings.turtles && this.season !== "winter") for (const t of this.turtles) t.update(dt, w, h, scale, this);
      // 螃蟹由「螃蟹」开关说了算。以前还额外要求「不是雪天」，于是冬天/下雪时
      // 开关打开也一只不出来 —— 跟乌龟（只看开关）一比就格外显眼。
      const crabsOut = settings.crabs !== false;
      for (const c of this.crabs) {
        this.crabTaken.length = 0;
        for (const o of this.crabs) if (o !== c && o.state !== "hidden") this.crabTaken.push(o.home);
        c.update(dt, this.R, scale, this.crabHomes, crabsOut, this, this.crabTaken);
      }
      for (const f of this.activeFrogs) f.update(dt, this, settings);
      if (this.butterflyWeather(settings)) for (const b of this.activeButterflies) b.update(dt, w, h, scale, this.spots, this.time);
      if (this.dragonflyWeather(settings)) for (const d of this.activeDragonflies) d.update(dt, w, h, scale, this, this.buds.length ? this.buds : this.spots, this.time);
      const wantFlies = this.fireflyWeather(settings) ? this.insects.fireflies : 0;
      while (this.flies.length < wantFlies) this.flies.push({ x: rnd() * w, y: rnd() * h, a: rnd() * TAU, p: rnd() * TAU, s: 0.7 + rnd() * 0.6 });
      if (this.flies.length > wantFlies) this.flies.length = wantFlies;
      for (const l of this.lures) l.age += dt;
      if (!this.fireflyWeather(settings)) this.lures.length = 0;
      keep(this.lures, (l) => l.age < l.life);
      const lure = this.lures[0], glow = lure ? this.lureGlow(lure) : 0, reach = lure ? 460 * scale * (1 - 0.45 * lure.age / lure.life) : 0;
      for (const f of this.flies) {
        const kick = 1 + (f.kick || 0) * 3.2;
        let speed = 14, noise = 2;
        if (glow > 0.01) {
          const dx = lure.x - f.x, dy = lure.y - f.y, d = Math.hypot(dx, dy);
          if (d < reach) {
            const want = Math.atan2(dy, dx) + (d < 30 * scale ? Math.PI * 0.5 : 0);
            const turn = Math.atan2(Math.sin(want - f.a), Math.cos(want - f.a));
            f.a += turn * Math.min(1, dt * (1.4 + 4 * glow));
            speed += 42 * glow * (0.35 + 0.65 * Math.min(1, d / (reach * 0.5)));
            noise *= 0.35;
          }
        }
        f.a += (rnd() - 0.5) * dt * noise;
        f.x += Math.cos(f.a) * speed * dt * kick;
        f.y += Math.sin(f.a) * speed * dt * kick;
        f.p += dt;
        if (f.kick) f.kick = Math.max(0, f.kick - dt * 1.6);
        if (f.x < 0 || f.x > w || f.y < 0 || f.y > h) f.a += Math.PI;
      }
      for (const p of this.drifters) if (p.visible) {
        this.driftParticle(p, dt, p.s);
        this.rememberDrifter(p);
      }
      if (this.petals.length < 2 && rnd() < dt * 0.015) {
        const lotus = this.lotusDefs.map(([x, y]) => this.R.imageToScreen(x, y)).filter(([x, y]) => x > -40 && x < w + 40 && y > -40 && y < h + 40), p0 = lotus.length ? lotus[Math.floor(rnd() * lotus.length)] : [rnd() * w, rnd() * h];
        const s = 0.8 + rnd() * 0.5, r = 12 * s * scale, safe = this.sim.habitat.project(p0[0] + (rnd() - 0.5) * 60, p0[1] + (rnd() - 0.5) * 60, r);
        if (safe) this.petals.push({ x: safe[0], y: safe[1], a: rnd() * TAU, spin: (rnd() - 0.5) * 0.12, vx: 0, vy: 0, life: 60 + rnd() * 60, age: 0, s, r, flow: rnd() * TAU, aim: rnd() * TAU, turnIn: 5 + rnd() * 9, speed: 2.8 + rnd() * 2.8, phase: rnd() * TAU });
      }
      for (const p of this.petals) {
        p.age += dt;
        this.driftParticle(p, dt, scale);
      }
      keep(this.petals, (p) => p.age < p.life);
      for (const l of this.lanterns) {
        l.age += dt;
        l.phase += dt;
        l.a += l.spin * dt;
        l.flow += (rnd() - 0.5) * dt * 0.6;
        l.vx *= Math.exp(-dt * 1.8);
        l.vy *= Math.exp(-dt * 1.8);
        const nx = l.x + (Math.cos(l.flow) * 7 * scale + l.vx) * dt, ny = l.y + (Math.sin(l.flow * 0.8) * 6 * scale + l.vy) * dt;
        if (this.sim.isWater(nx, ny, 12 * scale)) {
          l.x = nx;
          l.y = ny;
        } else {
          l.flow += Math.PI * (0.5 + rnd() * 0.5);
          l.vx *= -0.35;
          l.vy *= -0.35;
        }
        if (!this.look.moon) l.age += dt * 6;
      }
      keep(this.lanterns, (l) => l.age < l.life);
      this.separateLanterns();
      for (const p of this.sparkles) {
        p.age += dt;
        p.r += p.vr * dt;
        p.a += p.drift * dt;
        const x = p.cx + Math.cos(p.a) * p.r, y = p.cy + Math.sin(p.a) * p.r;
        if (!this.sim.isWater(x, y, 2)) p.age = p.life;
      }
      if (this.sparkles.length) keep(this.sparkles, (p) => p.age < p.life);
      const rainN = weather === "rain" ? Math.round((30 + 190 * rainK) * Math.min(1, w * h / 12e5) + 20) : 0;
      this.rainK = rainK;
      this.look.rainK = weather === "rain" ? rainK : 0;
      while (this.rain.length < rainN) {
        const z = Math.pow(rnd(), 1.8);
        this.rain.push(this.resetRainDrop({ z, l: 0.5 + z * 0.9 + rnd() * 0.2, v: 600 + z * 700 + rnd() * 200 }, true));
      }
      if (this.rain.length > rainN) this.rain.length = rainN;
      for (const d of this.rain) {
        d.y += d.v * dt;
        d.x = d.hitX - (d.hitY - d.y) * d.lean;
        if (d.y >= d.hitY) {
          if (d.water) this.rainImpact(d, rainK);
          this.resetRainDrop(d);
        }
      }
      if (weather === "rain") {
        let m = dt * (14 + 90 * rainK) * this.targetArea / 1e6;
        while (m > 0) {
          if (rnd() < m && this.targets.length) {
            const pick = rnd() * this.targetArea;
            this.hit(this.targets.find((t) => t[0] >= pick)[1], rainK);
          }
          m -= 1;
        }
      }
      for (const fl of this.floaters) {
        if (!fl.jv && !fl.ja && !fl.vx && !fl.vy && !fl.ox && !fl.oy) continue;
        const e = Math.min(dt, 0.05);
        fl.jv += (-60 * fl.ja - 6 * fl.jv) * e;
        fl.ja += fl.jv * e;
        fl.vx += (-45 * fl.ox - 5 * fl.vx) * e;
        fl.vy += (-45 * fl.oy - 5 * fl.vy) * e;
        fl.ox += fl.vx * e;
        fl.oy += fl.vy * e;
        if (Math.abs(fl.ja) + Math.abs(fl.jv) + Math.abs(fl.ox) + Math.abs(fl.oy) + Math.abs(fl.vx) + Math.abs(fl.vy) < 1e-3) fl.ja = fl.jv = fl.ox = fl.oy = fl.vx = fl.vy = 0;
      }
      for (const p of this.splashes) {
        p.age += dt;
        if (!p.ring) {
          p.x += p.vx * dt;
          p.y += p.vy * dt;
          p.vx *= Math.exp(-dt * 7);
          p.vy *= Math.exp(-dt * 7);
        }
      }
      keep(this.splashes, (p) => p.age < p.life);
      for (const p of this.motes) {
        p.age += dt;
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        p.vy += p.g * dt;
        p.vx *= Math.exp(-dt * 1.6);
      }
      keep(this.motes, (p) => p.age < p.life);
      if (settings.weather === "snow") {
        for (const fl of this.floaters) if (((_c = fl.snow) != null ? _c : 1) < 1) fl.snow = Math.min(1, fl.snow + dt * 0.05);
      }
      if (weather === "rain" && rainK > 0.45 && !this.calm) {
        this.nextBolt -= dt;
        if (this.nextBolt <= 0) {
          const k = 0.6 + rnd() * 0.4, t0 = this.time;
          this.bolts.push([t0, k], [t0 + 0.09 + rnd() * 0.06, k * 0.45]);
          if (rnd() < 0.6) this.bolts.push([t0 + 0.28 + rnd() * 0.25, k * 0.75]);
          this.events.push({ type: "thunder", delay: 1 + rnd() * 2.5, strength: k });
          this.nextBolt = 22 + rnd() * 48;
        }
      } else this.nextBolt = Math.max(this.nextBolt, 8 + rnd() * 12);
      let flash = 0;
      for (const [t0, k] of this.bolts) {
        const t = this.time - t0;
        if (t >= 0) flash += k * Math.min(1, t / 0.025) * Math.exp(-t * 14);
      }
      keep(this.bolts, ([t0]) => this.time - t0 < 1.2);
      this.look.flash = flash * 0.3;
      const snowN = weather === "snow" ? Math.round((50 + 330 * snowK) * Math.min(1.5, w * h / 1e6) + 20) : 0, wind = (6 + 16 * snowK) * scale;
      const flake = (f) => Object.assign(f, { x: rnd() * (w + 80) - 80, y: rnd() * h * 0.95, z: Math.pow(rnd(), 1.6), life: 2 + rnd() * 10, age: 0, melt: 0, p: rnd() * TAU });
      while (this.snow.length < snowN) this.snow.push(flake({}));
      if (this.snow.length > snowN) this.snow.length = snowN;
      for (const f of this.snow) {
        if (f.melt > 0) {
          f.melt -= dt;
          if (f.melt <= 0) flake(f);
          continue;
        }
        f.life -= dt;
        f.age += dt;
        f.y += (8 + f.z * 34) * (0.8 + snowK * 0.4) * scale * dt;
        f.x += (wind * (0.4 + f.z) + Math.sin(this.time * 0.7 + f.p) * (6 + f.z * 10) * scale) * dt;
        if (f.x > w + 30) f.x -= w + 60;
        if (f.life <= 0) {
          f.melt = 0.6;
          if (rnd() < 0.5) this.drop(f.x, f.y, (2 + f.z * 2) * scale, 0.04 + f.z * 0.05);
        }
      }
      for (const f of this.sim.fish) {
        if (f.v === void 0) continue;
        const L = BODY.length * f.size * this.sim.scale, bl = f.v / L;
        if (f.depth < 0.22 && bl > 0.45) {
          const t = (this.wakes.get(f) || 0) - dt;
          if (t <= 0) {
            const s = f.size * this.sim.scale;
            this.drop(f.x * w + Math.cos(f.angle) * BODY.nose * s, f.y * h + Math.sin(f.angle) * BODY.nose * s, 3.2 * scale, 0.04 * (1 - f.depth / 0.22) * Math.min(2, bl));
            this.wakes.set(f, 0.14);
          } else this.wakes.set(f, t);
        }
      }
    }
    rememberDrifter(p) {
      const { x0, y0, ux, uy, vx, vy } = this.driftBasis, det = ux * vy - uy * vx;
      p.ix = ((p.x - x0) * vy - (p.y - y0) * vx) / det;
      p.iy = (ux * (p.y - y0) - uy * (p.x - x0)) / det;
    }
    driftParticle(p, dt, unit) {
      if (!dt) return;
      p.turnIn -= dt;
      if (p.turnIn <= 0) {
        p.aim = p.flow + (this.rnd() - 0.5) * 2.4;
        p.turnIn = 6 + this.rnd() * 12;
      }
      p.flow += wrap(p.aim - p.flow) * (1 - Math.exp(-dt * 0.18));
      const habitat = this.sim.habitat, room = habitat.sample(p.x, p.y, this.driftSample), gust = 0.8 + this.look.wave * 0.3;
      const speed = p.speed * unit * gust, breeze = this.time * 0.035;
      let vx = (Math.cos(p.flow) + Math.sin(breeze) * 0.35) * speed, vy = (Math.sin(p.flow) + Math.cos(breeze * 0.73) * 0.22) * speed;
      const near = clamp(1 - (room.distance - p.r) / (24 * unit), 0, 1);
      vx += room.nx * speed * near * 2;
      vy += room.ny * speed * near * 2;
      const smooth = 1 - Math.exp(-dt * 0.55);
      p.vx += (vx - p.vx) * smooth;
      p.vy += (vy - p.vy) * smooth;
      const v = Math.hypot(p.vx, p.vy), max = Math.max(16, 36 * unit);
      if (v > max) {
        p.vx *= max / v;
        p.vy *= max / v;
      }
      const steps = Math.max(1, Math.ceil(Math.hypot(p.vx, p.vy) * dt / 2));
      for (let i = 0; i < steps; i++) {
        const x = p.x + p.vx * dt / steps, y = p.y + p.vy * dt / steps;
        if (habitat.contains(x, y, p.r)) {
          p.x = x;
          p.y = y;
        } else {
          const edge = habitat.sample(x, y, this.driftSample), out = p.vx * edge.nx + p.vy * edge.ny;
          if (out < 0) {
            p.vx -= edge.nx * out * 1.4;
            p.vy -= edge.ny * out * 1.4;
          }
          p.aim = Math.atan2(edge.ny, edge.nx) + (this.rnd() - 0.5) * 0.8;
          p.turnIn = 4 + this.rnd() * 6;
          break;
        }
      }
      p.a = wrap(p.a + (p.spin + Math.sin(this.time * 0.17 + p.phase) * 0.025) * dt);
    }
    updatePlants(dt) {
      keep(this.plantRipples, (hit) => {
        if (hit.at > this.time) return true;
        const { p, k, nx, ny } = hit;
        p.vx += nx * k * 16;
        p.vy += ny * k * 13;
        p.jv += (nx - ny * 0.5) * k * 0.32;
        p.bv += k * 19;
        return false;
      });
      const e = Math.min(dt, 0.05);
      for (const p of this.lotusPlants) {
        p.vx += (-18 * p.ox - 3.8 * p.vx) * e;
        p.vy += (-18 * p.oy - 3.8 * p.vy) * e;
        p.ox = clamp(p.ox + p.vx * e, -4, 4);
        p.oy = clamp(p.oy + p.vy * e, -4, 4);
        p.jv += (-24 * p.ja - 3.8 * p.jv) * e;
        p.ja = clamp(p.ja + p.jv * e, -0.08, 0.08);
        p.bv += (-28 * p.bend - 4.5 * p.bv) * e;
        p.bend = clamp(p.bend + p.bv * e, -4, 4);
      }
    }
    plantPose(p) {
      const t = this.time, unit = this.scale, calm = this.calm ? 0.3 : 1;
      const wind = (0.75 + this.look.wave * 0.8 + (this.look.rainK || 0) * 0.45) * calm;
      const gust = Math.sin(t * 0.88 - p.x * 2e-3 + p.phase * 0.12) + 0.32 * Math.sin(t * 1.71 + p.phase);
      const bob = Math.sin(t * 1.3 + p.phase) + 0.28 * Math.sin(t * 2.1 + p.phase * 0.7);
      return {
        x: p.x + ((p.leaf ? 2.8 : 0.7) * gust * wind + p.ox) * unit,
        y: p.y + p.rootOffset + ((p.leaf ? 1.6 : 0.5) * bob * calm + p.oy) * unit,
        angle: p.angle + (p.leaf ? 0.043 : 0.07) * gust * wind + p.ja,
        sy: p.s * (1 + (p.leaf ? 0.018 : 8e-3) * bob * calm),
        bend: ((p.leaf ? 1.7 : 3.8) * gust * wind + p.bend) * unit
      };
    }
    // One lotus sprite with its shadow; alpha lets a bud dissolve into a flower as it opens.
    plantSprite(def, x, y, angle, sx, sy, bend, leaf, off, alpha) {
      if (alpha <= 0.01) return;
      const R = this.R, look = this.look;
      R.plant("plantShadow", def, x + look.shadowDir[0] * off, y + look.shadowDir[1] * off, angle, sx, sy, bend, leaf, this.scale, [0, 0, 0, (leaf ? 0.36 : 0.22) * alpha], [leaf ? 0.35 : 0.7, 0, 0, 0]);
      R.plant("plants", def, x, y, angle, sx, sy, bend, leaf, this.scale, [1, 1, 1, alpha]);
    }
    // The summer runs a relay of blooms: the pond's own bud opens first (gen 0), then each new stalk
    // rises for LOTUS_GROW seconds and opens for LOTUS_BLOOM. null until that stalk has started.
    lotusStage(gen) {
      const t = this.time - this.bloomStart, B = LOTUS_BLOOM, G = LOTUS_GROW;
      if (gen === 0) return { grow: 1, open: clamp(t / B, 0, 1) };
      const start = gen * B + (gen - 1) * G;
      if (t < start) return null;
      return { grow: 0.15 + 0.85 * smoothstep(0, 1, clamp((t - start) / G, 0, 1)), open: clamp((t - start - G) / B, 0, 1) };
    }
    // A lotus bud that grows out of the water and opens: petals spread from inside the bud while it
    // dissolves. The flower is painted opaque, under the bud, so it never looks see-through.
    drawLotusBloom(def, x, y, angle, sx, sy, bend, leaf, off, open, grow2 = 1) {
      const flower = this.R.sprites.lotusFlower, bud = 1 - smoothstep(0.15, 0.6, open);
      if (open > 0 && flower) {
        const k = (0.35 + 0.65 * smoothstep(0, 1, open)) * grow2;
        this.plantSprite(flower, x, y, angle, sx * k, sy * k, bend, leaf, off, 1);
      }
      if (bud > 0.01) this.plantSprite(def, x, y, angle, sx * grow2, sy * grow2, bend, leaf, off, bud);
    }
    bodyLight(f) {
      if (!f.light || f.light.seed !== f.seed || f.light.palette !== f.palette) {
        const girth = girthOf(f.seed), widths = new Float32Array(BODY.segments + 1), kind = fishPalette(f).kind;
        for (let i = 0; i <= BODY.segments; i++) widths[i] = halfWidth(BODY.nose - i * BODY.length / BODY.segments, girth) / BODY.half;
        f.light = { seed: f.seed, palette: f.palette, widths, metal: kind === "ogon" ? 1 : 0, gloss: kind === "ogon" ? 0.28 : kind === "karasu" ? 0.14 : 0.32 };
      }
      return f.light;
    }
    koi(f, cell) {
      const R = this.R, look = this.look, s = f.size * this.sim.scale, pose = fishPose(f, s, this.pose), cx = f.x * this.w, cy = f.y * this.h;
      const k = 1 - f.depth * 0.09, fogA = 0.01 + f.depth * 0.05, fog = [look.water[0], look.water[1], look.water[2], fogA];
      const off = (6 + (1 - f.depth) * 30) * this.scale, dx = look.shadowDir[0] * off, dy = look.shadowDir[1] * off, sh = [0, 0, 0, 0.72 - (1 - f.depth) * 0.18], blur = [(1 - f.depth) * 1.1, 0, 0, 0];
      const L = BODY.length * s, bl = f.v / L, pal = fishPalette(f), finDef = R.sprites[pal.kind === "utsuri" ? "finMoto" : "fin"];
      const tint = pal.kind === "utsuri" ? [1, 1, 1, 0.92] : this.finTint[f.palette];
      const fan = clamp(1 - f.thrust / 0.45, 0, 1);
      const base = 1.05 - 0.6 * clamp(bl / 1.4, 0, 1) + Math.sin(this.time * 4.2 + f.seed) * 0.16 * fan;
      const fins = [[4, 0.95, 1], [8, 0.55, 0.58]];
      for (const [i, spreadK, size] of fins) {
        const px = pose[i * 4], py = pose[i * 4 + 1], nx = pose[i * 4 + 2], ny = pose[i * 4 + 3], heading = Math.atan2(-nx, ny), hw = halfWidth(BODY.nose - i * BODY.length / BODY.segments, girthOf(f.seed)) * s * 0.8;
        for (const side of [1, -1]) {
          const spread = (base + clamp(side * f.turn * 0.35, -0.3, 0.5)) * spreadK, ang = heading + side * (Math.PI - spread);
          const X = cx + (px + nx * hw * side - cx) * k, Y = cy + (py + ny * hw * side - cy) * k, fs = s * k * 0.85 * size;
          R.sprite("under", finDef, X, Y, ang, fs, side * fs, tint, fog);
          if (size === 1) R.sprite("shadow", finDef, X + dx, Y + dy, ang, fs, side * fs, [0, 0, 0, sh[3] * 0.6], blur);
        }
      }
      R.fish("shadow", cell, pose, s, cx, cy, k, sh, blur, dx, dy);
      R.fish("under", cell, pose, s, cx, cy, k, void 0, fog, 0, 0, this.bodyLight(f));
    }
    draw(settings) {
      var _a, _b, _c;
      const R = this.R, look = this.look, { w, h, scale } = this, sim = this.sim;
      const items = this.depthItems;
      let count = 0;
      for (let i = 0; i < sim.fish.length; i++) {
        const f = sim.fish[i], item = items[count] || (items[count] = {});
        item.d = (_a = f.depth) != null ? _a : 0.5;
        item.f = f;
        item.i = i;
        item.t = null;
        count++;
      }
      if (settings.turtles && this.season !== "winter") for (const t2 of this.turtles) {
        const item = items[count] || (items[count] = {});
        item.d = t2.depth + 0.02;
        item.t = t2;
        item.f = null;
        item.i = 0;
        count++;
      }
      items.length = count;
      items.sort((a, b) => b.d - a.d);
      for (const it of items) {
        if (it.t) it.t.draw(R, w, h, scale, look);
        else if (it.f.spriteReady && it.f.spine) this.koi(it.f, it.i);
      }
      const t = this.time, gust = 0.8 + look.wave * 0.45;
      for (const fl of this.floaters) {
        const { f, p, sp } = fl;
        const [x, y, rx, kind, ry = rx, rot = 0] = f;
        const gr = grow(f);
        if (kind === "r") {
          R.floater(x, y, rx, ry, rot, 0, 0, 0, 0, (_b = fl.snow) != null ? _b : 1, 0, 0, fl.seed);
          continue;
        }
        const big = kind === "l" && rx > 30, petal = kind === "f" && rx <= 25, turn = big ? 0.032 : kind === "b" ? 0.13 : kind === "f" && !petal ? 0.085 : 0.075, move = (big ? 1.6 : kind === "b" ? 3.2 : 2.4) * scale * gust;
        const angle = (turn * Math.sin(t * 0.33 * sp + p[0]) + turn * 0.4 * Math.sin(t * 0.91 * sp + p[1])) * gust;
        fl.dx = move * Math.sin(t * 0.29 * sp + p[2]) + fl.ox * scale;
        fl.dy = move * Math.cos(t * 0.23 * sp + p[3]) + fl.oy * scale;
        R.floater(x, y, rx * gr, ry * gr, rot, angle + fl.ja, fl.dx, fl.dy, (big ? 1.8 : petal ? 3.5 : 2.6) * scale, (big ? 1 : kind === "l" ? 0.6 : 0.32) * ((_c = fl.snow) != null ? _c : 1), kind === "l" ? 1 : 0.45, big ? 1 : 0, fl.seed);
      }
      for (const p of this.drifters) if (p.visible && R.sprites[p.sprite]) {
        const def = R.sprites[p.sprite], a = p.a + this.driftBasis.angle, off = 2 * this.scale;
        R.sprite("plantShadow", def, p.x + look.shadowDir[0] * off, p.y + look.shadowDir[1] * off, a, p.s, p.s, [0, 0, 0, 0.24]);
        R.sprite("plants", def, p.x, p.y, a, p.s, p.s);
      }
      for (const p of this.lotusPlants) {
        const def = R.sprites[p.sprite];
        if (!def) continue;
        const { x, y, angle, sy, bend } = this.plantPose(p), off = (p.leaf ? 2 : 6) * scale;
        if (p.sprite === "lotusBud") {
          const stage = this.lotusStage(0);
          this.drawLotusBloom(def, x, y, angle, p.s, sy, bend, p.leaf, off, stage.open, stage.grow);
          continue;
        }
        this.plantSprite(def, x, y, angle, p.s, sy, bend, p.leaf, off, 1);
        if (p.leaf && p.pool > 0.02 && R.sprites.leafWater) {
          const w2 = p.s * (0.5 + 0.16 * p.pool);
          R.sprite("plants", R.sprites.leafWater, x, y - 1.2 * scale, angle, w2, w2 * 0.75, [1, 1, 1, 0.32 + 0.55 * p.pool]);
        }
      }
      for (const p of this.lotusBuds) {
        const stage = this.lotusStage(p.gen), def = R.sprites[p.sprite];
        if (!stage || !def) continue;
        const { x, y, angle, sy, bend } = this.plantPose(p);
        this.drawLotusBloom(def, x, y, angle, p.s, sy, bend, p.leaf, 6 * scale, stage.open, stage.grow);
      }
      for (const p of this.petals) {
        const fade = Math.min(1, p.age / 3, (p.life - p.age) / 4), s = scale * p.s;
        R.sprite("shadow", R.sprites.petal, p.x + look.shadowDir[0] * 14 * scale, p.y + look.shadowDir[1] * 14 * scale, p.a, s, s, [0, 0, 0, 0.35 * fade]);
        R.sprite("surface", R.sprites.petal, p.x, p.y, p.a, s, s, [look.bright * look.tint[0], look.bright * look.tint[1], look.bright * look.tint[2], fade]);
      }
      const lit = [look.bright * look.tint[0], look.bright * look.tint[1], look.bright * look.tint[2]];
      for (const p of sim.food) {
        const fade = Math.min(1, p.life / 2), pop = 1 + Math.max(0, 0.25 - p.age) * 1.6, s = scale * 0.72 * pop * (1 + Math.sin(this.time * 2 + p.drift) * 0.04);
        R.sprite("shadow", R.sprites.dot, p.x + look.shadowDir[0] * 9 * scale, p.y + look.shadowDir[1] * 9 * scale, 0, s * 0.45, s * 0.45, [0, 0, 0, 0.5 * fade]);
        R.sprite("surface", R.sprites.pellet, p.x, p.y, p.drift, s, s, [...lit, fade]);
      }
      for (const l of this.lanterns) {
        const fade = Math.min(1, l.age / 1.2, (l.life - l.age) / 4);
        if (fade <= 0.01 || !R.sprites.lantern) continue;
        const bob = Math.sin(this.time * 1.5 + l.phase) * 0.9 * scale, s = l.s * (1 + 0.02 * Math.sin(this.time * 1.1 + l.phase));
        R.sprite("surface", R.sprites.dot, l.x, l.y + bob, 0, 13 * s, 10 * s, [0.92, 0.6, 0.32, fade * 0.55]);
        R.sprite("surface", R.sprites.lantern, l.x, l.y + bob, l.a, s, s, [1.18, 1.08, 1, fade]);
        R.sprite("glow", R.sprites.dot, l.x, l.y + bob, 0, 5 * s, 5 * s, [1, 0.62, 0.3, fade * 0.2]);
      }
      if (this.sparkles.length) {
        const moon = this.look.moon;
        for (const p of this.sparkles) {
          const fade = 1 - p.age / p.life, tw = 0.45 + 0.55 * Math.sin(p.age * p.fq + p.ph);
          const a = Math.max(0, fade * tw) * moon;
          if (a < 0.02) continue;
          const x = p.cx + Math.cos(p.a) * p.r, y = p.cy + Math.sin(p.a) * p.r;
          R.sprite("glow", R.sprites.dot, x, y, 0, p.s, p.s, [0.6, 0.74, 1, a * 0.85]);
        }
      }
      for (const c of this.crabs) c.draw(R, scale, look);
      for (const f of this.activeFrogs) f.draw(R, scale, look);
      for (const l of this.lures) {
        const g = this.lureGlow(l);
        if (g <= 0.01) continue;
        const s = (5 + 4 * g) * scale;
        if (this.sim.isWater(l.x, l.y, 4)) R.sprite("surface", R.sprites.dot, l.x, l.y, 0, 6 * s, 5 * s, [1, 0.78, 0.42, 0.22 * g]);
        R.sprite("glow", R.sprites.dot, l.x, l.y, 0, s, s, [1, 0.8, 0.45, 0.45 * g]);
        R.sprite("glow", R.sprites.dot, l.x, l.y, 0, 0.9, 0.9, [1, 0.92, 0.68, 0.85 * g]);
      }
      if (this.butterflyWeather(settings)) for (const b of this.activeButterflies) b.draw(R, scale, look);
      if (this.dragonflyWeather(settings)) for (const d of this.activeDragonflies) d.draw(R, scale, look);
      if (this.fireflyWeather(settings)) for (const f of this.flies) {
        const glow = Math.pow(Math.max(0, Math.sin(f.p * 1.3 * f.s)), 3);
        R.sprite("glow", R.sprites.dot, f.x, f.y, 0, 0.9 * f.s, 0.9 * f.s, [0.75 * glow, 1 * glow, 0.45 * glow, 1]);
        R.sprite("glow", R.sprites.dot, f.x, f.y, 0, 0.25, 0.25, [0.9 * glow, 1 * glow, 0.7 * glow, 1]);
      }
      const rk = this.rainK || 0;
      for (const d of this.rain) {
        const a = (0.07 + 0.2 * d.z) * (0.75 + 0.5 * rk);
        R.sprite("air", R.sprites.streak, d.x, d.y, -Math.atan(d.lean), 0.7 + 0.7 * d.z, d.l * (0.4 + 0.25 * rk) * scale, [0.9 * a, 0.95 * a, a, a]);
      }
      for (const p of this.splashes) {
        const t2 = p.age / p.life;
        if (p.rain) {
          const r = p.s * (0.2 + 0.8 * Math.sqrt(t2)), a = Math.pow(1 - t2, 1.3) * 0.6;
          R.sprite("surface", R.sprites.ring, p.x, p.y + 0.8 * scale, 0, r, r * 0.86, [0.08, 0.16, 0.18, a * 0.3]);
          R.sprite("surface", R.sprites.ring, p.x, p.y, 0, r, r * 0.86, [0.76, 0.88, 0.93, a]);
        } else if (p.ring) {
          const r = p.s * (0.25 + 0.75 * Math.sqrt(t2)), a = Math.pow(1 - t2, 1.6) * (p.leaf ? 0.75 : 0.45);
          R.sprite("surface", R.sprites.ring, p.x, p.y, 0, r, r * 0.9, [lit[0] * a, lit[1] * a, lit[2] * a, a]);
        } else {
          const a = (1 - t2) * 0.8, r = p.s * 0.16 * (1 - t2 * 0.4);
          R.sprite("air", R.sprites.dot, p.x, p.y, 0, r, r, [a, a, a, a]);
        }
      }
      for (const p of this.motes) {
        const a = Math.min(1, (p.life - p.age) * 4) * (p.snow ? 0.95 : 0.58);
        R.sprite("air", R.sprites.dot, p.x, p.y, 0, p.s, p.s, [1, 1, 1, a]);
      }
      for (const f of this.snow) {
        const m = f.melt > 0 ? f.melt / 0.6 : 1, s = (0.28 + f.z * 1.25) * scale * (f.melt > 0 ? 0.4 + 0.6 * m : 1), a = Math.min(1, f.age * 2) * m * (0.55 + 0.4 * f.z), near = f.z > 0.82;
        if (f.z > 0.4) R.sprite("airShadow", R.sprites.flake, f.x + (4 + 18 * f.z) * scale, f.y + (4 + 18 * f.z) * scale, 0, s, s, [0, 0, 0, 0.16 * a]);
        R.sprite("air", near ? R.sprites.dot : R.sprites.flake, f.x, f.y, 0, near ? s * 1.5 : s, near ? s * 1.5 : s, [1, 1, 1, near ? a * 0.7 : a]);
      }
    }
  }
  const tintedFins = /* @__PURE__ */ new Map();
  function tintedFin(def, color, solid = false) {
    const key = def.canvas.width + color + solid;
    if (!tintedFins.has(key)) {
      const c = document.createElement("canvas");
      c.width = def.canvas.width;
      c.height = def.canvas.height;
      const x = c.getContext("2d");
      x.drawImage(def.canvas, 0, 0);
      x.globalCompositeOperation = "source-atop";
      x.globalAlpha = solid ? 1 : 0.75;
      x.fillStyle = color;
      x.fillRect(0, 0, c.width, c.height);
      tintedFins.set(key, c);
    }
    return tintedFins.get(key);
  }
  const previewFish = { spine: new Float32Array((BODY.segments + 1) * 2), amp: 0, phase: 0 };
  const previewPose = new Float32Array((BODY.segments + 1) * 4);
  function drawKoi2D(ctx, f, sprite, sprites, x, y, angle, s, amp = 0.4) {
    const n = BODY.segments, seg = BODY.length / n, spine = previewFish.spine, c = Math.cos(angle), si = Math.sin(angle);
    for (let i = 0; i <= n; i++) {
      spine[i * 2] = x + c * (BODY.nose - i * seg) * s;
      spine[i * 2 + 1] = y + si * (BODY.nose - i * seg) * s;
    }
    previewFish.amp = amp;
    previewFish.phase = f.phase || 0;
    const pose = fishPose(previewFish, s, previewPose), pal = fishPalette(f);
    const finDef = sprites[pal.kind === "utsuri" ? "finMoto" : "fin"], fin = pal.kind === "utsuri" ? finDef.canvas : tintedFin(finDef, pal.fin, pal.kind === "benigoi");
    for (const [i, spread, size] of [[8, 0.6, 0.58], [4, 1, 1]]) {
      const px = pose[i * 4], py = pose[i * 4 + 1], nx = pose[i * 4 + 2], ny = pose[i * 4 + 3], heading = Math.atan2(-nx, ny), hw = halfWidth(BODY.nose - i * seg, girthOf(f.seed)) * s * 0.8;
      for (const side of [1, -1]) {
        ctx.save();
        ctx.translate(px + nx * hw * side, py + ny * hw * side);
        ctx.rotate(heading + side * (Math.PI - spread));
        ctx.scale(s * 0.85 * size / finDef.ppu, side * s * 0.85 * size / finDef.ppu);
        ctx.globalAlpha = 0.9;
        ctx.drawImage(fin, -finDef.px * fin.width, -finDef.py * fin.height);
        ctx.restore();
      }
    }
    ctx.globalAlpha = 1;
    root.PondGL.drawStrip2D(ctx, sprite, pose, s, x, y, 1, true);
  }
  root.PondScene = { PondScene, drawKoi2D, lookFor, floatMask, moonPhase };
})(window);
