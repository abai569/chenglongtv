(function(root) {
  "use strict";
  const { BODY, randomSeed, fishPalette } = root.PondCore;
  const TAU = Math.PI * 2;
  const clamp01 = (v) => v < 0 ? 0 : v > 1 ? 1 : v;
  const smooth = (a, b, v) => {
    const t = clamp01((v - a) / (b - a));
    return t * t * (3 - 2 * t);
  };
  const mix = (a, b, t) => a + (b - a) * t;
  const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  function canvas(w, h) {
    const c = document.createElement("canvas");
    c.width = Math.max(1, Math.ceil(w));
    c.height = Math.max(1, Math.ceil(h));
    return c;
  }
  function valueNoise(seed) {
    const r = randomSeed(seed * 7919 + 17), perm = new Uint8Array(512), vals = new Float32Array(256);
    for (let i = 0; i < 256; i++) {
      perm[i] = i;
      vals[i] = r();
    }
    for (let i = 255; i > 0; i--) {
      const j = Math.floor(r() * (i + 1)), t = perm[i];
      perm[i] = perm[j];
      perm[j] = t;
    }
    for (let i = 0; i < 256; i++) perm[i + 256] = perm[i];
    return (x, y) => {
      const xi = Math.floor(x), yi = Math.floor(y), xf = x - xi, yf = y - yi, u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
      const X = xi & 255, Y = yi & 255, a = vals[perm[perm[X] + Y]], b = vals[perm[perm[X + 1] + Y]], c = vals[perm[perm[X] + Y + 1]], d = vals[perm[perm[X + 1] + Y + 1]];
      return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
    };
  }
  function fbm(n, x, y, oct = 4) {
    let s = 0, a = 0.5, f = 1, t = 0;
    for (let i = 0; i < oct; i++) {
      s += a * n(x * f + i * 17.3, y * f - i * 9.1);
      t += a;
      a *= 0.5;
      f *= 2.03;
    }
    return s / t;
  }
  const girthOf = (seed) => 0.93 + randomSeed(seed + 3)() * 0.14;
  function halfWidth(x, girth) {
    const len = 64, t = (BODY.nose - x) / len;
    if (t < 0 || t > 1) return 0;
    const peak = 0.42, W = 9.4 * girth;
    const end = t > 0.92 ? Math.sqrt(Math.max(0, 1 - ((t - 0.92) / 0.08) ** 2)) : 1;
    if (t < peak) {
      const s = t / peak;
      return W * Math.pow(1 - (1 - s) * (1 - s), 0.55) * end;
    }
    return W * (1 - 0.62 * Math.pow((t - peak) / (1 - peak), 1.5)) * end;
  }
  const hash = (n) => {
    const v = Math.sin(n * 127.1 + 311.7) * 43758.5453;
    return v - Math.floor(v);
  };
  const SC = { r: 2, id: 0, x: 0, y: 0, dx: 0 };
  function scaleAt(x, y, w, size = 1) {
    const ys = Math.asin(Math.max(-0.999, Math.min(0.999, y / w))) * w, sx = 1.85 * size, sy = 1.55 * size, R = sx * 0.74, row = Math.round(ys / sy);
    let best = -1e9;
    SC.r = 2;
    for (let rr = row - 1; rr <= row + 1; rr++) {
      const cy = rr * sy, off = rr & 1 ? sx * 0.5 : 0, col = Math.round((x - off) / sx);
      for (let cc = col - 1; cc <= col + 1; cc++) {
        const cx = cc * sx + off + (hash(rr * 13.1 + cc * 7.7) - 0.5) * sx * 0.22, d = Math.hypot(x - cx, ys - cy - (hash(rr * 5.3 - cc * 11.9) - 0.5) * sy * 0.18);
        if (d < R && cx > best) {
          best = cx;
          SC.r = d / R;
          SC.id = rr * 997 + cc;
          SC.x = cx;
          SC.dx = (x - cx) / R;
          SC.y = Math.sin(Math.max(-1.5, Math.min(1.5, cy / w))) * w;
        }
      }
    }
    return SC.r <= 1;
  }
  function patternFor(kind, seed) {
    const r = randomSeed(seed + 11), n = valueNoise(seed), n2 = valueNoise(seed + 101);
    const ox = r() * 50, oy = r() * 50, th = 0.5 + (r() - 0.5) * 0.12 + (kind === "sanke" ? 0.03 : 0), headRed = r() < 0.75, band = r() * TAU, split = r() < 0.5 ? -1 : 1;
    const tx = 23.5 + r() * 1.5, tr = 5.6 + r() * 1.1;
    return (x, y, w, out) => {
      const v = Math.max(-1, Math.min(1, y / Math.max(w, 0.5)));
      out[0] = -1;
      out[1] = -1;
      if (kind === "kohaku" || kind === "sanke") {
        let val = fbm(n, x * 0.075 + ox, v * 1.05 + oy) + 0.14 * Math.sin(x * 0.16 + band);
        if (headRed) val += 0.2 * smooth(17, 25, x);
        out[0] = val - th - 0.6 * smooth(30.5, 33.5, x) - 0.08 * smooth(0.7, 1, Math.abs(v));
        if (kind === "sanke") out[1] = fbm(n2, x * 0.2 + ox, v * 1.8 + oy, 3) - 0.72 - 0.3 * smooth(13, 19, x);
      } else if (kind === "utsuri") {
        const val = fbm(n, x * 0.06 + ox, v * 0.9 + oy) + 0.12 * Math.sin(x * 0.13 + band) + 0.35 * smooth(17, 21, x) * smooth(-0.15, 0.15, split * v + (x - 26) * 0.12);
        out[1] = val - th - 0.04;
      } else if (kind === "tancho") out[0] = (tr - Math.hypot(x - tx, y) - (n(x * 0.5 + ox, y * 0.5 + oy) - 0.5) * 1.4) * 0.06;
    };
  }
  const layerCache = /* @__PURE__ */ new Map();
  function fishLayers(palette, seed, ppu) {
    const key = `${palette}:${seed}:${ppu}`;
    if (layerCache.has(key)) return layerCache.get(key);
    const pal = fishPalette({ palette }), kind = pal.kind, girth = girthOf(seed), pattern = patternFor(kind, seed), grain = valueNoise(seed + 7);
    const W = Math.round(BODY.width * ppu), H = Math.round(BODY.half * 2 * ppu), N = W * H;
    const albedo = new ImageData(W, H), shade = new Float32Array(N), spec = new Float32Array(N), fin = new ImageData(W, H);
    const base = hex(pal.base), hiC = hex(pal.spot), sumiC = hex(pal.second || pal.spot), finC = hex(pal.fin);
    const hiDeep = hiC.map((c) => c * 0.86), hiEdge = hiC.map((c, i) => mix(c, [238, 128, 74][i], 0.35));
    const metal = kind === "ogon", dark = kind === "karasu", red = kind === "benigoi", patterned = ["kohaku", "sanke", "utsuri", "tancho"].includes(kind);
    const P = [0, 0], Q = [0, 0], T = [0, 0], ped = [0, 0];
    pattern(-26, 0, 3, ped);
    for (let py = 0; py < H; py++) {
      const y = (py + 0.5) / ppu - BODY.half;
      for (let px = 0; px < W; px++) {
        const x = (px + 0.5) / ppu + BODY.left, i = py * W + px, j = i * 4, w = halfWidth(x, girth), ay = Math.abs(y);
        if (w > 0) {
          const cov = clamp01((w - ay) * ppu + 0.5);
          if (cov > 0) {
            const v = Math.max(-1, Math.min(1, y / w)), nz = Math.sqrt(Math.max(0, 1 - v * v)), g = 0.96 + 0.08 * fbm(grain, x * 0.35, y * 0.35, 2);
            const scaleZone = smooth(17, 13, x) * smooth(-30, -25, x) * smooth(0.99, 0.86, Math.abs(v)), onScale = scaleZone > 0 && scaleAt(x, y, w, 1);
            const mottle = 0.94 + 0.12 * fbm(grain, x * 0.09 + 40, y * 0.14, 3);
            let c0, c1, c2, hi = 0, sumi = 0;
            if (metal) {
              const k = Math.pow(nz, 1.4);
              c0 = mix(166, 228, k);
              c1 = mix(104, 172, k);
              c2 = mix(22, 52, k);
              const head = smooth(18, 28, x) * k;
              c0 = mix(c0, 234, head * 0.3);
              c1 = mix(c1, 184, head * 0.3);
              c2 = mix(c2, 84, head * 0.3);
            } else {
              c0 = base[0];
              c1 = base[1];
              c2 = base[2];
              if (dark) {
                const side = smooth(0.62, 1, Math.abs(v)) * 0.5;
                c0 = mix(c0, 92, side);
                c1 = mix(c1, 104, side);
                c2 = mix(c2, 100, side);
              } else if (red) {
                const flank = smooth(0.15, 0.95, Math.abs(v)), head = smooth(16, 24, x);
                c0 = mix(mix(176, 222, flank), 214, head * 0.5);
                c1 = mix(mix(34, 70, flank), 66, head * 0.5);
                c2 = mix(mix(26, 42, flank), 44, head * 0.5);
              } else if (!red) {
                const flank = smooth(0.7, 1, Math.abs(v)) * 0.3 + smooth(29, 33, x) * 0.3;
                c0 = mix(c0, 236, flank);
                c1 = mix(c1, 214, flank);
                c2 = mix(c2, 202, flank);
              }
            }
            if (patterned) {
              pattern(x, y, w, P);
              if (onScale) pattern(SC.x, SC.y, w, Q);
              else {
                Q[0] = P[0];
                Q[1] = P[1];
              }
              pattern(x + 0.9, y, w, T);
              const sashi = smooth(0, 0.025, P[0] - T[0]);
              hi = mix(smooth(-0.012, 0.012, Q[0]), smooth(-0.05, 0.04, P[0]), onScale ? sashi : 1);
              sumi = mix(smooth(-0.012, 0.012, Q[1]), smooth(-0.025, 0.025, P[1]), onScale ? 0.3 : 1);
              const edge = 1 - smooth(0, 0.12, P[0]), hc0 = mix(hiDeep[0], hiEdge[0], edge), hc1 = mix(hiDeep[1], hiEdge[1], edge), hc2 = mix(hiDeep[2], hiEdge[2], edge);
              const pale = sashi * (1 - smooth(0, 0.05, P[0])) * 0.35;
              c0 = mix(c0, mix(hc0, c0, pale), hi);
              c1 = mix(c1, mix(hc1, c1, pale), hi);
              c2 = mix(c2, mix(hc2, c2, pale), hi);
              c0 = mix(c0, sumiC[0], sumi);
              c1 = mix(c1, sumiC[1], sumi);
              c2 = mix(c2, sumiC[2], sumi);
            }
            if (onScale) {
              const tone = 1 + (hash(SC.id + seed) - 0.5) * (metal ? 0.1 : red || dark ? 0.09 : 0.05) * scaleZone;
              c0 *= tone;
              c1 *= tone;
              c2 *= tone;
            }
            const mot = mottle;
            c0 *= mot;
            c1 *= mot;
            c2 *= mot;
            if (onScale) {
              const back = smooth(0.1, -0.5, SC.dx), pocket = smooth(-0.35, 0.75, SC.dx) * (1 - smooth(0.86, 1, SC.r)) * scaleZone;
              const line = smooth(0.84, 0.98, SC.r) * back * scaleZone, margin = smooth(0.5, 0.78, SC.r) * (1 - smooth(0.84, 0.95, SC.r)) * back * scaleZone;
              const inRed = patterned ? hi : red ? 1 : 0, inBlack = dark ? 1 : patterned ? sumi : 0;
              let pd, ld, mg, tint;
              if (metal) {
                pd = 0.11;
                ld = 0.075;
                mg = 0.085;
                tint = [249, 216, 137];
              } else if (inBlack > 0.5) {
                pd = 0.14;
                ld = -0.2;
                mg = 0.15;
                tint = [109, 128, 121];
              } else if (inRed > 0.5) {
                pd = 0.12;
                ld = 0.12;
                mg = 0.08;
                tint = [233, 109, 65];
              } else {
                pd = 0.04;
                ld = 0.07;
                mg = 0.055;
                tint = [251, 248, 230];
              }
              const k = 1 - pocket * pd - line * ld;
              c0 = mix(c0 * k, tint[0], margin * mg);
              c1 = mix(c1 * k, tint[1], margin * mg);
              c2 = mix(c2 * k, tint[2], margin * mg);
            }
            const along = smooth(-23, -17, x) * smooth(10, 5, x), core = smooth(0.6, 0.1, ay) * along * 0.14, mem = smooth(1.7, 0.6, ay) * along * (0.6 + 0.4 * Math.sin(x * 3.4)) * 0.07;
            c0 = mix(mix(c0, finC[0], mem), c0 * 0.62, core);
            c1 = mix(mix(c1, finC[1], mem), c1 * 0.64, core);
            c2 = mix(mix(c2, finC[2], mem), c2 * 0.66, core);
            albedo.data[j] = c0 * g;
            albedo.data[j + 1] = c1 * g;
            albedo.data[j + 2] = c2 * g;
            albedo.data[j + 3] = cov * 255;
            const sh = (0.72 + 0.28 * Math.pow(nz, 0.6)) * (1 - 0.18 * smooth(0.72, 1, Math.abs(v)));
            const sheen = Math.exp(-(((v + 0.2) / 0.42) ** 2));
            let sp = metal ? 0.018 * Math.pow(nz, 3) + 0.03 * sheen : (dark ? 0.018 : 0.03) * sheen;
            if (onScale) {
              const back = smooth(0.1, -0.5, SC.dx), band = smooth(0.5, 0.76, SC.r) * (1 - smooth(0.82, 0.92, SC.r)) * back * scaleZone;
              const flash = hash(SC.id * 3.1 + seed) > (metal ? 0.9 : 0.96) ? (1 - SC.r) * scaleZone : 0;
              if (metal) sp += band * 0.05 + flash * 0.04;
              else if (dark) sp += band * 0.02 + flash * 0.015;
              else sp += band * 0.025 + flash * 0.015;
            }
            sp += smooth(17, 25, x) * sheen * (metal ? 0.025 : dark ? 0.015 : 0.02);
            shade[i] = sh;
            spec[i] = sp;
          }
        }
        const tailRoot = -23;
        if (x < tailRoot && x > -57.5) {
          const tailU = clamp01((tailRoot - x) / 33);
          const span = 2.9 + 9.6 * Math.pow(Math.sin(tailU * Math.PI / 2), 1.05);
          const lobe = ay / 12.5, wob = (grain(x * 0.35, y * 0.35) - 0.5) * 0.35;
          const endX = -44.6 - 12 * smooth(0.04, 0.8, lobe) + 3.1 * smooth(0.85, 1, lobe) + wob;
          const edge = Math.min(span - ay, x - endX, tailRoot - x);
          if (edge > -0.6) {
            const th = Math.atan2(y, -(x - tailRoot + 1)), ray = Math.pow(0.5 + 0.5 * Math.cos(th * 43 + tailU * 0.5), 12), fold = 0.5 + 0.5 * Math.sin(th * 10 + tailU * 2);
            const rim = (1 - smooth(0.2, 1.2, edge)) * smooth(0.25, 0.6, tailU);
            const a = clamp01((edge + 0.6) / 1.2) * (mix(0.74, 0.32, tailU) + ray * 0.095 + rim * 0.1 - fold * 0.045);
            const base2 = clamp01(1 - (-26 - x) / 7), pedHi = ped[0] > 0 ? 1 : 0, pedSumi = ped[1] > 0;
            let f0 = finC[0], f1 = finC[1], f2 = finC[2];
            f0 = mix(f0, mix(base[0], hiC[0], pedHi), base2 * 0.8);
            f1 = mix(f1, mix(base[1], hiC[1], pedHi), base2 * 0.8);
            f2 = mix(f2, mix(base[2], hiC[2], pedHi), base2 * 0.8);
            if (pedSumi) {
              f0 = mix(f0, sumiC[0], base2 * 0.7);
              f1 = mix(f1, sumiC[1], base2 * 0.7);
              f2 = mix(f2, sumiC[2], base2 * 0.7);
            }
            const lift = ray * (metal ? 18 : 13) + rim * 6;
            fin.data[j] = Math.min(255, f0 + lift);
            fin.data[j + 1] = Math.min(255, f1 + lift);
            fin.data[j + 2] = Math.min(255, f2 + lift * (metal ? 0.6 : 1));
            fin.data[j + 3] = clamp01(a) * 255;
          }
        }
      }
    }
    const layers = { W, H, ppu, girth, albedo, shade, spec, fin, kind, pal };
    if (layerCache.size > 90) layerCache.delete(layerCache.keys().next().value);
    layerCache.set(key, layers);
    return layers;
  }
  function fishSprite(f, ppu = 3.5, out) {
    const L = fishLayers(f.palette, f.seed, ppu), { W, H } = L;
    const c = out && out.width === W && out.height === H ? out : canvas(W, H), ctx = c.getContext("2d", { willReadFrequently: true });
    ctx.clearRect(0, 0, W, H);
    let alb = L.albedo.data;
    if (f.marks && f.marks.length) {
      ctx.putImageData(L.albedo, 0, 0);
      ctx.globalCompositeOperation = "source-atop";
      for (const m of f.marks) {
        ctx.beginPath();
        ctx.arc((m.x - BODY.left) * ppu, (m.y + BODY.half) * ppu, m.r * ppu, 0, TAU);
        ctx.fillStyle = m.color;
        ctx.fill();
      }
      ctx.globalCompositeOperation = "source-over";
      alb = ctx.getImageData(0, 0, W, H).data;
    }
    const out2 = ctx.createImageData(W, H), o = out2.data, fin = L.fin.data;
    for (let i = 0, j = 0; i < W * H; i++, j += 4) {
      const ba = alb[j + 3] / 255, fa = fin[j + 3] / 255, a = ba + fa * (1 - ba);
      if (a <= 0) continue;
      const sh = L.shade[i], sp = L.spec[i] * 255, k = fa * (1 - ba);
      o[j] = (Math.min(255, alb[j] * sh + sp) * ba + fin[j] * k) / a;
      o[j + 1] = (Math.min(255, alb[j + 1] * sh + sp) * ba + fin[j + 1] * k) / a;
      o[j + 2] = (Math.min(255, alb[j + 2] * sh + sp * 0.96) * ba + fin[j + 2] * k) / a;
      o[j + 3] = a * 255;
    }
    ctx.putImageData(out2, 0, 0);
    ctx.save();
    ctx.scale(ppu, ppu);
    ctx.translate(-BODY.left, BODY.half);
    const dark = L.kind === "karasu", ink = dark ? "rgba(200,210,205," : "rgba(40,52,46,";
    ctx.globalCompositeOperation = "source-atop";
    const hg = ctx.createRadialGradient(25.5, -1.7, 0.5, 25.5, -1.7, 8);
    hg.addColorStop(0, "rgba(255,247,221,.1)");
    hg.addColorStop(1, "rgba(255,247,221,0)");
    ctx.fillStyle = hg;
    ctx.fillRect(18, -9, 18, 18);
    ctx.lineCap = "round";
    for (const s of [-1, 1]) {
      const w1 = halfWidth(18.6, L.girth), w2 = halfWidth(16.2, L.girth);
      ctx.beginPath();
      ctx.moveTo(18.8, s * w1 * 0.42);
      ctx.quadraticCurveTo(18.2, s * w1 * 0.85, 16.2, s * w2 * 0.99);
      ctx.strokeStyle = ink + ".2)";
      ctx.lineWidth = 0.45;
      ctx.stroke();
      ctx.beginPath();
      ctx.moveTo(19.5, s * w1 * 0.48);
      ctx.quadraticCurveTo(18.9, s * w1 * 0.86, 17, s * w2 * 0.95);
      ctx.strokeStyle = "rgba(245,229,192,.2)";
      ctx.lineWidth = 0.3;
      ctx.stroke();
      ctx.beginPath();
      ctx.ellipse(30.4, s * 2, 0.42, 0.26, s * 0.2, 0, TAU);
      ctx.fillStyle = ink + ".3)";
      ctx.fill();
    }
    ctx.beginPath();
    ctx.moveTo(33, -1.8);
    ctx.quadraticCurveTo(32.4, 0, 33, 1.8);
    ctx.strokeStyle = ink + ".32)";
    ctx.lineWidth = 0.38;
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(33.5, -1.2);
    ctx.quadraticCurveTo(33.1, 0, 33.5, 1.2);
    ctx.strokeStyle = "rgba(246,222,187,.36)";
    ctx.lineWidth = 0.32;
    ctx.stroke();
    ctx.globalCompositeOperation = "source-over";
    for (const s of [-1, 1]) {
      ctx.beginPath();
      ctx.moveTo(32.5, s * 1.9);
      ctx.quadraticCurveTo(33.8, s * 2.4, 34.5, s * 3.1);
      ctx.strokeStyle = dark ? "rgba(135,153,137,.45)" : "rgba(210,189,148,.65)";
      ctx.lineWidth = 0.3;
      ctx.stroke();
      const ex = 25.8, ey = s * (halfWidth(ex, L.girth) - 1.25);
      const ring = ctx.createRadialGradient(ex + 0.2, ey - 0.1, 0.05, ex, ey, 1.28);
      ring.addColorStop(0, "#182523");
      ring.addColorStop(0.46, "#101c1a");
      ring.addColorStop(0.6, L.kind === "ogon" ? "#cead61" : dark ? "#8b9c7c" : "#b8a36a");
      ring.addColorStop(0.8, "#6c7457");
      ring.addColorStop(1, "rgba(51,65,50,.12)");
      ctx.beginPath();
      ctx.ellipse(ex, ey, 1.28, 0.97, s * 0.2, 0, TAU);
      ctx.fillStyle = ring;
      ctx.fill();
      ctx.beginPath();
      ctx.moveTo(ex - 1.25, ey - s * 0.15);
      ctx.quadraticCurveTo(ex, ey - s * 1.1, ex + 1.2, ey - s * 0.1);
      ctx.strokeStyle = ink + ".32)";
      ctx.lineWidth = 0.25;
      ctx.stroke();
      ctx.beginPath();
      ctx.arc(ex + 0.28, ey - 0.25, 0.23, 0, TAU);
      ctx.fillStyle = "rgba(255,250,226,.85)";
      ctx.fill();
    }
    ctx.restore();
    return c;
  }
  function finSprite(ppu = 4, motoguro = false) {
    const c = canvas(21 * ppu, 14 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(1, 7);
    const path = new Path2D();
    path.moveTo(0, -1.4);
    path.bezierCurveTo(5, -3.9, 13.3, -6.2, 17.9, -3.9);
    path.bezierCurveTo(19.8, -2.8, 18.3, 1, 15, 3.9);
    path.bezierCurveTo(11.4, 6.4, 5.2, 3.3, 0, 1.4);
    path.closePath();
    const g = ctx.createLinearGradient(0, 0, 19, 0);
    g.addColorStop(0, "rgba(255,255,255,.83)");
    g.addColorStop(0.5, "rgba(255,255,255,.52)");
    g.addColorStop(1, "rgba(255,255,255,.23)");
    ctx.fillStyle = g;
    ctx.fill(path);
    ctx.save();
    ctx.clip(path);
    if (motoguro) {
      const m = ctx.createLinearGradient(0, 0, 11, 0);
      m.addColorStop(0, "rgba(24,32,31,.95)");
      m.addColorStop(0.55, "rgba(24,32,31,.8)");
      m.addColorStop(1, "rgba(24,32,31,0)");
      ctx.fillStyle = m;
      ctx.fillRect(0, -8, 12, 16);
    }
    ctx.globalCompositeOperation = "destination-out";
    for (let k = 0; k < 11; k++) {
      const a = -0.42 + k * 0.084 + 0.042;
      ctx.beginPath();
      ctx.moveTo(0.5, 0);
      ctx.quadraticCurveTo(9, Math.sin(a) * 6, Math.cos(a) * 20, Math.sin(a) * 15);
      ctx.strokeStyle = "rgba(0,0,0,.13)";
      ctx.lineWidth = 0.45;
      ctx.stroke();
    }
    ctx.globalCompositeOperation = "source-over";
    for (let k = 0; k < 12; k++) {
      const a = -0.42 + k * 0.084;
      ctx.beginPath();
      ctx.moveTo(0.5, 0);
      ctx.quadraticCurveTo(9, Math.sin(a) * 6, Math.cos(a) * 20, Math.sin(a) * 15);
      ctx.strokeStyle = motoguro && k % 2 ? "rgba(255,255,255,.19)" : "rgba(255,255,255,.26)";
      ctx.lineWidth = 0.2;
      ctx.stroke();
    }
    ctx.restore();
    ctx.strokeStyle = "rgba(255,255,255,.22)";
    ctx.lineWidth = 0.3;
    ctx.stroke(path);
    return { canvas: c, ppu, px: 1 / 21, py: 0.5 };
  }
  const TURTLES = [
    { shell: "#527459", light: "#a2b379", seam: "#344b39", line: "#d5c487", skin: "#708963", stripe: "#e2d6a0", ear: "#c96146", plastron: "#c9b56a" },
    { shell: "#6d6850", light: "#ada276", seam: "#484935", line: "#d4c79d", skin: "#80866b", stripe: "#ded8b1", ear: null, plastron: "#b39c62" }
  ];
  function shellSprite(v, ppu) {
    const T = TURTLES[v], W = 50, H = 42, c = canvas(W * ppu, H * ppu), ctx = c.getContext("2d");
    const img = ctx.createImageData(c.width, c.height), d = img.data, n = valueNoise(v * 31 + 5);
    const base = hex(T.shell), light = hex(T.light), seam = hex(T.seam), line = hex(T.line);
    const centers = [[14.8, 0], [7.4, 0], [0, 0], [-7.8, 0], [-14.6, 0]];
    for (const [x, y] of [[11.7, 10.2], [4.2, 11], [-4.4, 11.2], [-11.7, 10.4]]) {
      centers.push([x, y], [x, -y]);
    }
    for (let py = 0; py < c.height; py++) for (let px = 0; px < c.width; px++) {
      const x = (px + 0.5) / ppu - W / 2, y = (py + 0.5) / ppu - H / 2, rx = 22 * (1 + (x < 0 ? 0.02 : 0)), ry = 17.6 * (1 + (x < 0 ? -x / rx * 0.07 : 0));
      const th = Math.atan2(y / ry, x / rx), serr = Math.abs(Math.cos(th)) > 0.5 && x < 0 ? 0.35 * Math.abs(Math.sin(th * 12)) : 0;
      const rr = Math.hypot(x / rx, y / ry), edge = (1 - rr) * Math.min(rx, ry) + serr;
      if (edge < -0.8) continue;
      const cov = clamp01((edge + 0.5) * ppu * 0.6), j = (py * c.width + px) * 4;
      let d1 = 1e9, d2 = 1e9, ci = 0;
      for (let k = 0; k < centers.length; k++) {
        const dx = (x - centers[k][0]) * 1.05, dy = y - centers[k][1], dd = Math.hypot(dx, dy);
        if (dd < d1) {
          d2 = d1;
          d1 = dd;
          ci = k;
        } else if (dd < d2) d2 = dd;
      }
      const marginal = rr > 0.85, gap = d2 - d1;
      let s = marginal ? 1 - smooth(0.018, 0.085, Math.abs(Math.sin(th * 12 + 0.26))) : 1 - smooth(0.16, 0.62, gap);
      if (marginal) s = Math.max(s, 1 - smooth(4e-3, 0.025, Math.abs(rr - 0.85)));
      const ringPhase = (marginal ? (1 - rr) * 76 : d1 * 3.25) + n(x * 0.24, y * 0.24) * 1.1;
      const rings = Math.pow(0.5 + 0.5 * Math.cos(ringPhase), 10), center = marginal ? 0.4 : smooth(0.3, 5.6, gap);
      const scuteTone = 0.92 + hash(ci * 21 + v * 31) * 0.14;
      let c0 = mix(base[0], light[0], center * 0.58) * scuteTone, c1 = mix(base[1], light[1], center * 0.58) * scuteTone, c2 = mix(base[2], light[2], center * 0.58) * scuteTone;
      const mot = fbm(n, x * 0.12, y * 0.12, 3), grain = n(x * 2.1, y * 2.1);
      const tone = 0.94 + mot * 0.12 + (grain - 0.5) * 0.035 - rings * 0.05;
      c0 *= tone;
      c1 *= tone;
      c2 *= tone;
      const ang = Math.atan2(y - centers[ci][1], x - centers[ci][0]);
      const mark = !marginal && ci >= 5 ? smooth(0.84, 0.99, Math.sin(ang * 3 + d1 * 0.4 + ci)) * smooth(1.5, 3.5, d1) * 0.32 : marginal ? smooth(0.4, 0.9, Math.sin(th * 24 + 1.5)) * 0.24 : 0;
      const bevel = !marginal ? smooth(0.45, 0.8, gap) * (1 - smooth(0.8, 1.4, gap)) * (y < centers[ci][1] ? 0.17 : 0.07) : (1 - smooth(0, 0.04, Math.abs(rr - 0.96))) * 0.25;
      const warm = mark + bevel + rings * (marginal ? 0.025 : 0.045);
      c0 = mix(c0, line[0], warm);
      c1 = mix(c1, line[1], warm);
      c2 = mix(c2, line[2], warm);
      c0 = mix(c0, seam[0], s * 0.68);
      c1 = mix(c1, seam[1], s * 0.68);
      c2 = mix(c2, seam[2], s * 0.68);
      const nz = Math.sqrt(Math.max(0, 1 - Math.min(1, rr * 0.96) ** 2)), keel = v === 1 ? smooth(1.2, 0, Math.abs(y)) * 0.12 + smooth(1.1, 0, Math.abs(Math.abs(y) - 9.5)) * 0.08 : 0;
      const lit = (0.75 + 0.25 * Math.pow(nz, 0.7) - y / ry * 0.055 - x / rx * 0.025) * (1 - 0.18 * smooth(0.92, 1.02, rr)) + keel * 0.5;
      const gloss = Math.exp(-(((x + 4) / 14) ** 2 + ((y + 4) / 10) ** 2)) * 0.035;
      d[j] = Math.min(255, c0 * lit + gloss * 236);
      d[j + 1] = Math.min(255, c1 * lit + gloss * 240);
      d[j + 2] = Math.min(255, c2 * lit + gloss * 206);
      d[j + 3] = cov * 255;
    }
    ctx.putImageData(img, 0, 0);
    return { canvas: c, ppu, px: 0.5, py: 0.5 };
  }
  function skinPaint(ctx, T, path, len, stripes) {
    ctx.fillStyle = T.skin;
    ctx.fill(path);
    ctx.save();
    ctx.clip(path);
    for (let k = 0; k < stripes.length; k++) {
      ctx.beginPath();
      ctx.moveTo(-2, stripes[k]);
      ctx.bezierCurveTo(len * 0.3, stripes[k] * 1.1, len * 0.7, stripes[k] * 0.88, len + 1, stripes[k] * 0.55);
      ctx.strokeStyle = T.stripe;
      ctx.globalAlpha = 0.48;
      ctx.lineWidth = k % 2 ? 0.27 : 0.4;
      ctx.stroke();
    }
    ctx.globalAlpha = 1;
    ctx.fillStyle = "rgba(32,56,36,.11)";
    for (let x = 2; x < len; x += 1.4) for (let y = -4; y <= 4; y += 1.3) {
      ctx.beginPath();
      ctx.ellipse(x + hash(x * 7 + y) * 0.45, y, 0.24, 0.18, 0, 0, TAU);
      ctx.fill();
    }
    const g = ctx.createLinearGradient(0, -6, 0, 6);
    g.addColorStop(0, "rgba(30,47,29,.16)");
    g.addColorStop(0.35, "rgba(247,239,201,.14)");
    g.addColorStop(1, "rgba(30,47,29,.24)");
    ctx.fillStyle = g;
    ctx.fillRect(-3, -8, len + 6, 16);
    ctx.restore();
    ctx.strokeStyle = "rgba(33,53,34,.3)";
    ctx.lineWidth = 0.28;
    ctx.stroke(path);
  }
  function turtleSprites(v, ppu = 4) {
    const T = TURTLES[v], parts = { shell: shellSprite(v, ppu) };
    let c = canvas(19 * ppu, 12 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(1, 6);
    ctx.scale(1.12, 1.12);
    let p = new Path2D();
    p.moveTo(0, -2.35);
    p.bezierCurveTo(3, -2.6, 5.3, -4.1, 9, -4.1);
    p.bezierCurveTo(12.2, -4.2, 14.9, -2.8, 15.5, -1.25);
    p.bezierCurveTo(16.1, -0.5, 16.1, 0.5, 15.5, 1.25);
    p.bezierCurveTo(14.9, 2.8, 12.2, 4.2, 9, 4.1);
    p.bezierCurveTo(5.3, 4.1, 3, 2.6, 0, 2.35);
    p.closePath();
    skinPaint(ctx, T, p, 16, [-3, -1.45, 0, 1.45, 3]);
    ctx.lineCap = "round";
    for (const s of [-1, 1]) {
      if (T.ear) {
        ctx.beginPath();
        ctx.ellipse(7.9, s * 3.1, 2.1, 0.6, s * 0.1, 0, TAU);
        ctx.fillStyle = T.ear;
        ctx.globalAlpha = 0.9;
        ctx.fill();
        ctx.globalAlpha = 1;
      }
      const ex = 11.8, ey = s * 2.6, eye = ctx.createRadialGradient(ex + 0.2, ey - 0.2, 0.05, ex, ey, 1.05);
      eye.addColorStop(0, "#233c2c");
      eye.addColorStop(0.55, "#12291e");
      eye.addColorStop(0.66, "#c3b36a");
      eye.addColorStop(1, "#8c9961");
      ctx.beginPath();
      ctx.ellipse(ex, ey, 1.1, 0.9, s * 0.18, 0, TAU);
      ctx.fillStyle = eye;
      ctx.fill();
      ctx.beginPath();
      ctx.moveTo(ex - 1.1, ey - s * 0.08);
      ctx.quadraticCurveTo(ex, ey - s * 1.15, ex + 1, ey - s * 0.1);
      ctx.strokeStyle = "#456045";
      ctx.lineWidth = 0.3;
      ctx.stroke();
      ctx.beginPath();
      ctx.arc(ex + 0.25, ey - 0.25, 0.23, 0, TAU);
      ctx.fillStyle = "rgba(255,253,232,.92)";
      ctx.fill();
      ctx.beginPath();
      ctx.arc(15.1, s * 0.6, 0.18, 0, TAU);
      ctx.fillStyle = "rgba(34,53,32,.5)";
      ctx.fill();
      ctx.beginPath();
      ctx.moveTo(15.1, s * 1.5);
      ctx.quadraticCurveTo(13.8, s * 2.2, 13.3, s * 1.8);
      ctx.strokeStyle = "rgba(45,62,36,.34)";
      ctx.lineWidth = 0.24;
      ctx.stroke();
    }
    parts.head = { canvas: c, ppu, px: 1 / 19, py: 0.5 };
    const leg = (len, wide, claws) => {
      const c2 = canvas((len + 3) * ppu, (wide + 5) * ppu), x2 = c2.getContext("2d");
      x2.scale(ppu, ppu);
      x2.translate(1, (wide + 5) / 2);
      const q = new Path2D();
      q.moveTo(0, -2.7);
      q.bezierCurveTo(len * 0.3, -3.4, len * 0.44, -2.1, len * 0.58, -2.7);
      q.bezierCurveTo(len * 0.7, -wide * 0.55, len * 0.89, -wide * 0.58, len + 0.25, -wide * 0.31);
      for (let k = 0; k < claws; k++) {
        const a = -Math.PI / 2 + k / (claws - 1) * Math.PI, b = a + Math.PI / (claws - 1) * 0.5;
        q.quadraticCurveTo(len + 0.45 + Math.cos(a) * 0.65, Math.sin(a) * wide * 0.4, len - 0.05 + Math.cos(b) * 0.65, Math.sin(b) * wide * 0.34);
      }
      q.bezierCurveTo(len * 0.85, wide * 0.58, len * 0.7, wide * 0.55, len * 0.58, 2.7);
      q.bezierCurveTo(len * 0.44, 2.1, len * 0.3, 3.4, 0, 2.7);
      q.closePath();
      skinPaint(x2, T, q, len, [-1.4, 1.4]);
      x2.lineCap = "round";
      for (let k = 0; k < claws; k++) {
        const yy = (k - (claws - 1) / 2) * (wide * 0.68 / claws), tip = len + 0.55 - Math.abs(yy) * 0.12;
        x2.beginPath();
        x2.moveTo(len * 0.65, yy * 0.3);
        x2.quadraticCurveTo(len * 0.85, yy * 0.8, tip, yy);
        x2.strokeStyle = "rgba(43,65,38,.22)";
        x2.lineWidth = 0.25;
        x2.stroke();
        x2.beginPath();
        x2.moveTo(tip - 0.15, yy);
        x2.quadraticCurveTo(tip + 0.45, yy * 1.05, tip + 0.8, yy * 1.08);
        x2.strokeStyle = "rgba(237,225,186,.85)";
        x2.lineWidth = 0.26;
        x2.stroke();
      }
      return { canvas: c2, ppu, px: 1 / (len + 3), py: 0.5 };
    };
    parts.front = leg(11, 8.2, 5);
    parts.back = leg(9, 8.6, 4);
    c = canvas(9 * ppu, 5 * ppu);
    ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(0.5, 2.5);
    p = new Path2D();
    p.moveTo(0, -1.8);
    p.quadraticCurveTo(5, -1.2, 8, 0);
    p.quadraticCurveTo(5, 1.2, 0, 1.8);
    p.closePath();
    skinPaint(ctx, T, p, 8, [0]);
    parts.tail = { canvas: c, ppu, px: 0.5 / 9, py: 0.5 };
    return parts;
  }
  const BUTTERFLIES = [
    { fill: ["#f7f4ea", "#efe9d8"], vein: "rgba(120,120,105,.35)", dust: "rgba(90,92,86,.55)" },
    { fill: ["#f6dc6c", "#f1c94c"], vein: "rgba(150,110,40,.35)", dust: "rgba(160,120,50,.45)" },
    { fill: ["#26292a", "#1b1d1e"], vein: "rgba(0,0,0,.4)", dust: "rgba(10,10,10,.5)", tail: true }
  ];
  function wingPaths(tail) {
    const fore = new Path2D();
    fore.moveTo(0, -2.5);
    fore.bezierCurveTo(8, -12, 22, -23, 33, -22);
    fore.bezierCurveTo(36, -20, 34, -11, 30, -4);
    fore.bezierCurveTo(27, 0, 20, 2, 12, 2);
    fore.bezierCurveTo(6, 2, 2, 1, 0, 0.5);
    fore.closePath();
    const hind = new Path2D();
    hind.moveTo(0, 0);
    hind.bezierCurveTo(8, -1, 20, -1, 25, 6);
    if (tail) {
      hind.bezierCurveTo(26, 12, 22, 18, 19, 21);
      hind.bezierCurveTo(18.5, 25, 19, 30, 17, 33);
      hind.bezierCurveTo(15.4, 30, 15.2, 26, 15.4, 23);
      hind.bezierCurveTo(11, 25, 5, 20, 2, 12);
    } else {
      hind.bezierCurveTo(29, 13, 23, 23, 15, 25);
      hind.bezierCurveTo(7, 25, 3, 18, 1.5, 11);
    }
    hind.closePath();
    return { fore, hind };
  }
  function butterflySprites(species, ppu = 3.2) {
    const B = BUTTERFLIES[species], c = canvas(38 * ppu, 58 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(0.5, 24);
    const { fore, hind } = wingPaths(B.tail);
    const paint = (path, isFore) => {
      const g = ctx.createRadialGradient(0, 0, 1, 0, 0, 34);
      g.addColorStop(0, B.fill[1]);
      g.addColorStop(1, B.fill[0]);
      ctx.fillStyle = g;
      ctx.fill(path);
      ctx.save();
      ctx.clip(path);
      if (species === 0 && isFore) {
        const a = ctx.createRadialGradient(34, -22, 0, 34, -22, 11);
        a.addColorStop(0, "rgba(40,40,38,.95)");
        a.addColorStop(0.7, "rgba(40,40,38,.85)");
        a.addColorStop(1, "rgba(40,40,38,0)");
        ctx.fillStyle = a;
        ctx.fillRect(18, -30, 22, 22);
        ctx.beginPath();
        ctx.arc(20, -8, 2.4, 0, TAU);
        ctx.fillStyle = "rgba(45,45,42,.85)";
        ctx.fill();
      }
      if (species === 0 && !isFore) {
        ctx.beginPath();
        ctx.arc(18, 1, 1.6, 0, TAU);
        ctx.fillStyle = "rgba(60,60,55,.5)";
        ctx.fill();
      }
      if (species === 1) {
        ctx.lineWidth = 2.2;
        ctx.strokeStyle = "rgba(92,62,28,.55)";
        ctx.stroke(path);
        if (isFore) {
          ctx.beginPath();
          ctx.arc(17, -9, 1.3, 0, TAU);
          ctx.fillStyle = "rgba(80,50,20,.8)";
          ctx.fill();
        } else {
          ctx.beginPath();
          ctx.arc(13, 9, 1.6, 0, TAU);
          ctx.fillStyle = "rgba(232,130,40,.85)";
          ctx.fill();
        }
      }
      if (species === 2) {
        ctx.fillStyle = "rgba(240,234,212,.92)";
        if (isFore) for (let k = 0; k < 6; k++) {
          ctx.beginPath();
          ctx.ellipse(27 - k * 0.6, -17 + k * 3.2, 1.3, 0.9, 0.4, 0, TAU);
          ctx.fill();
        }
        else {
          for (let k = 0; k < 5; k++) {
            ctx.beginPath();
            ctx.ellipse(6 + k * 3.3, 6 + k * 0.9, 1.9, 3.2, -0.5, 0, TAU);
            ctx.fill();
          }
          ctx.fillStyle = "rgba(196,72,50,.9)";
          for (let k = 0; k < 3; k++) {
            ctx.beginPath();
            ctx.arc(11 + k * 3.6, 18.5 - k * 3, 1.05, 0, TAU);
            ctx.fill();
          }
          ctx.fillStyle = "rgba(120,160,190,.55)";
          ctx.beginPath();
          ctx.arc(20.5, 12, 1.2, 0, TAU);
          ctx.fill();
        }
      }
      ctx.strokeStyle = B.vein;
      ctx.lineWidth = 0.32;
      const vs = isFore ? [[-0.95, 34], [-0.75, 36], [-0.55, 34], [-0.35, 31], [-0.15, 28], [0.05, 22]] : [[0.05, 26], [0.35, 27], [0.7, 27], [1.05, 26], [1.35, 22]];
      for (const [a, l] of vs) {
        ctx.beginPath();
        ctx.moveTo(1, isFore ? -0.5 : 1);
        ctx.quadraticCurveTo(Math.cos(a) * l * 0.5, Math.sin(a) * l * 0.5 + (isFore ? -1 : 1), Math.cos(a) * l, Math.sin(a) * l);
        ctx.stroke();
      }
      const dust = ctx.createRadialGradient(0, 0, 0, 0, 0, 9);
      dust.addColorStop(0, B.dust);
      dust.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = dust;
      ctx.fillRect(-1, -12, 14, 24);
      ctx.restore();
      ctx.strokeStyle = species === 2 ? "rgba(10,10,10,.6)" : "rgba(80,72,60,.35)";
      ctx.lineWidth = 0.35;
      ctx.stroke(path);
    };
    paint(hind, false);
    paint(fore, true);
    const wing = { canvas: c, ppu, px: 0.5 / 38, py: 24 / 58 };
    const b = canvas(10 * ppu, 30 * ppu), x = b.getContext("2d");
    x.scale(ppu, ppu);
    x.translate(5, 11);
    x.strokeStyle = species === 2 ? "#2a2a28" : "#4b4a40";
    x.lineWidth = 0.35;
    x.lineCap = "round";
    for (const s of [-1, 1]) {
      x.beginPath();
      x.moveTo(s * 0.4, -4.4);
      x.quadraticCurveTo(s * 1.6, -8, s * 3.2, -10.2);
      x.stroke();
      x.beginPath();
      x.arc(s * 3.3, -10.3, 0.5, 0, TAU);
      x.fillStyle = x.strokeStyle;
      x.fill();
    }
    const bodyG = x.createLinearGradient(-1.5, 0, 1.5, 0);
    bodyG.addColorStop(0, "#2e2c26");
    bodyG.addColorStop(0.5, species === 1 ? "#8a7a4a" : "#5a574c");
    bodyG.addColorStop(1, "#2e2c26");
    x.fillStyle = bodyG;
    x.beginPath();
    x.ellipse(0, -3.6, 1.2, 1.1, 0, 0, TAU);
    x.fill();
    x.beginPath();
    x.ellipse(0, 0.2, 1.55, 3, 0, 0, TAU);
    x.fill();
    x.beginPath();
    x.moveTo(-1.1, 2.4);
    x.quadraticCurveTo(-1.2, 10, 0, 15.5);
    x.quadraticCurveTo(1.2, 10, 1.1, 2.4);
    x.closePath();
    x.fill();
    x.strokeStyle = "rgba(230,220,190,.25)";
    x.lineWidth = 0.2;
    for (let k = 0; k < 5; k++) {
      x.beginPath();
      x.moveTo(-1, 4 + k * 2.2);
      x.lineTo(1, 4 + k * 2.2);
      x.stroke();
    }
    return { wing, body: { canvas: b, ppu, px: 0.5, py: 11 / 30 } };
  }
  const DRAGONFLIES = [
    { thorax: ["#b8412c", "#8e2c1e"], abdomen: ["#d24b2f", "#9b2f1c"], eye: "#7a2418", vein: "rgba(110,60,35,.55)", tint: "rgba(222,150,80,.5)" },
    { thorax: ["#5c8a3a", "#34552a"], abdomen: ["#3f8fb0", "#23566e"], eye: "#2f6f5a", vein: "rgba(40,60,70,.55)", tint: "rgba(170,200,180,.4)" }
  ];
  function dragonflySprites(species, ppu = 4) {
    const D = DRAGONFLIES[species], b = canvas(10 * ppu, 40 * ppu), x = b.getContext("2d");
    x.scale(ppu, ppu);
    x.translate(5, 9);
    const grad = (c, x0, x1) => {
      const g2 = x.createLinearGradient(x0, 0, x1, 0);
      g2.addColorStop(0, c[1]);
      g2.addColorStop(0.5, c[0]);
      g2.addColorStop(1, c[1]);
      return g2;
    };
    x.fillStyle = grad(D.abdomen, -1.1, 1.1);
    x.beginPath();
    x.moveTo(-1, 2);
    x.bezierCurveTo(-1.1, 12, -0.8, 22, -0.45, 29);
    x.lineTo(0.45, 29);
    x.bezierCurveTo(0.8, 22, 1.1, 12, 1, 2);
    x.closePath();
    x.fill();
    x.strokeStyle = "rgba(30,15,10,.45)";
    x.lineWidth = 0.22;
    for (let k = 0; k < 9; k++) {
      const yy = 4 + k * 2.8, hw = 1 - k * 0.06;
      x.beginPath();
      x.moveTo(-hw, yy);
      x.lineTo(hw, yy);
      x.stroke();
    }
    x.fillStyle = grad(D.thorax, -2, 2);
    x.beginPath();
    x.ellipse(0, 0, 2, 3.2, 0, 0, TAU);
    x.fill();
    x.strokeStyle = "rgba(255,240,200,.25)";
    x.lineWidth = 0.3;
    x.beginPath();
    x.moveTo(-0.9, -2.2);
    x.lineTo(-0.6, 2.2);
    x.moveTo(0.9, -2.2);
    x.lineTo(0.6, 2.2);
    x.stroke();
    for (const s of [-1, 1]) {
      const e = x.createRadialGradient(s * 1.3, -4.3, 0.2, s * 1.2, -4.2, 2);
      e.addColorStop(0, "#fff");
      e.addColorStop(0.2, D.eye);
      e.addColorStop(1, "rgba(20,20,20,.9)");
      x.fillStyle = e;
      x.beginPath();
      x.ellipse(s * 1.2, -4.2, 1.6, 1.7, 0, 0, TAU);
      x.fill();
    }
    const w = canvas(18 * ppu, 5 * ppu), y = w.getContext("2d");
    y.scale(ppu, ppu);
    y.translate(0.5, 2.5);
    const p = new Path2D();
    p.moveTo(0, -0.5);
    p.bezierCurveTo(4, -2, 13, -2.1, 16.6, -0.9);
    p.quadraticCurveTo(17.4, 0, 16.4, 0.8);
    p.bezierCurveTo(12, 1.9, 4, 1.6, 0, 0.6);
    p.closePath();
    const g = y.createLinearGradient(0, 0, 17, 0);
    g.addColorStop(0, D.tint);
    g.addColorStop(0.35, "rgba(236,242,246,.42)");
    g.addColorStop(1, "rgba(236,242,246,.34)");
    y.fillStyle = g;
    y.fill(p);
    y.save();
    y.clip(p);
    y.strokeStyle = D.vein;
    y.lineWidth = 0.12;
    for (let k = -2; k <= 2; k++) {
      y.beginPath();
      y.moveTo(0, k * 0.15);
      y.quadraticCurveTo(8, k * 0.55, 17, k * 0.35);
      y.stroke();
    }
    for (let k = 1; k < 34; k++) {
      y.beginPath();
      y.moveTo(k * 0.5, -2);
      y.lineTo(k * 0.5 + 0.2, 2);
      y.stroke();
    }
    y.fillStyle = "rgba(40,30,25,.8)";
    y.fillRect(14.4, -1.05, 1.3, 0.6);
    y.restore();
    y.strokeStyle = "rgba(70,70,70,.55)";
    y.lineWidth = 0.18;
    y.stroke(p);
    y.beginPath();
    y.moveTo(0.5, -0.6);
    y.bezierCurveTo(4, -1.8, 12, -1.9, 16.3, -0.8);
    y.strokeStyle = "rgba(255,255,255,.55)";
    y.lineWidth = 0.25;
    y.stroke();
    return { body: { canvas: b, ppu, px: 0.5, py: 9 / 40 }, wing: { canvas: w, ppu, px: 0.5 / 18, py: 0.5 } };
  }
  const CRABS = [
    { shell: "#7a3620", light: "#b4643c", groove: "#4a1c10", claw: "#b3502c", tip: "#ecd2a8", leg: "#8c4428", eye: "#1b1310" },
    { shell: "#57542f", light: "#8a8350", groove: "#2e2c16", claw: "#9b5a34", tip: "#e2cfa0", leg: "#5f5a33", eye: "#15140d" }
  ];
  function crabSprites(v, ppu = 6) {
    const C = CRABS[v], out = {};
    {
      const c = canvas(12 * ppu, 14 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(6, 7);
      const p = new Path2D();
      p.moveTo(4.9, -5.6);
      p.bezierCurveTo(5.6, -3, 5.4, 3, 4.9, 5.6);
      p.bezierCurveTo(2.4, 6.4, -2.6, 5.6, -4.4, 3.4);
      p.bezierCurveTo(-5.4, 1.4, -5.4, -1.4, -4.4, -3.4);
      p.bezierCurveTo(-2.6, -5.6, 2.4, -6.4, 4.9, -5.6);
      p.closePath();
      const g = x.createRadialGradient(1, -1, 0.5, 0, 0, 6.6);
      g.addColorStop(0, C.light);
      g.addColorStop(0.55, C.shell);
      g.addColorStop(1, C.groove);
      x.fillStyle = g;
      x.fill(p);
      x.save();
      x.clip(p);
      const n = valueNoise(v * 31 + 5);
      for (let i = 0; i < 60; i++) {
        const a = n(i * 0.7, 1.3) * TAU, r = Math.sqrt(n(3.1, i * 0.9)) * 5.2;
        x.beginPath();
        x.arc(Math.cos(a) * r * 0.9, Math.sin(a) * r, 0.22 + n(i, 7) * 0.2, 0, TAU);
        x.fillStyle = n(i, 2) > 0.5 ? "rgba(255,230,190,.16)" : "rgba(30,10,4,.18)";
        x.fill();
      }
      x.strokeStyle = C.groove;
      x.globalAlpha = 0.55;
      x.lineWidth = 0.32;
      x.beginPath();
      x.moveTo(-0.4, -2.6);
      x.quadraticCurveTo(0.4, 0, -0.4, 2.6);
      x.moveTo(1.8, -2.2);
      x.quadraticCurveTo(0.2, -1.4, -1.8, -2.2);
      x.moveTo(1.8, 2.2);
      x.quadraticCurveTo(0.2, 1.4, -1.8, 2.2);
      x.stroke();
      x.globalAlpha = 1;
      x.restore();
      x.strokeStyle = "rgba(20,8,4,.5)";
      x.lineWidth = 0.28;
      x.stroke(p);
      for (const s of [-1, 1]) {
        x.beginPath();
        x.ellipse(5.4, s * 2.2, 0.8, 0.6, 0, 0, TAU);
        x.fillStyle = C.eye;
        x.fill();
        x.beginPath();
        x.arc(5.6, s * 2.2 - 0.2, 0.2, 0, TAU);
        x.fillStyle = "rgba(255,255,255,.7)";
        x.fill();
      }
      out.body = { canvas: c, ppu, px: 0.5, py: 0.5 };
    }
    {
      const c = canvas(9 * ppu, 5 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(0, 1.4);
      x.lineCap = "round";
      x.lineJoin = "round";
      x.strokeStyle = C.leg;
      x.lineWidth = 1.25;
      x.beginPath();
      x.moveTo(0.3, 0);
      x.lineTo(4.4, -0.25);
      x.stroke();
      x.lineWidth = 0.9;
      x.beginPath();
      x.moveTo(4.4, -0.25);
      x.lineTo(7, 1.7);
      x.stroke();
      x.strokeStyle = C.groove;
      x.lineWidth = 0.55;
      x.beginPath();
      x.moveTo(6.6, 1.4);
      x.lineTo(8.1, 3);
      x.stroke();
      x.fillStyle = C.light;
      x.beginPath();
      x.arc(4.4, -0.25, 0.5, 0, TAU);
      x.fill();
      x.strokeStyle = "rgba(255,230,190,.25)";
      x.lineWidth = 0.3;
      x.beginPath();
      x.moveTo(0.6, -0.4);
      x.lineTo(4, -0.6);
      x.stroke();
      out.leg = { canvas: c, ppu, px: 0, py: 1.4 / 5 };
    }
    {
      const c = canvas(9 * ppu, 6 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(0.2, 3);
      x.strokeStyle = C.claw;
      x.lineCap = "round";
      x.lineWidth = 1.1;
      x.beginPath();
      x.moveTo(0, 0);
      x.lineTo(3, 0.4);
      x.stroke();
      const palm = x.createLinearGradient(3, -1.6, 3, 2.4);
      palm.addColorStop(0, C.light);
      palm.addColorStop(1, C.claw);
      x.fillStyle = palm;
      x.beginPath();
      x.ellipse(4.6, 0.5, 2, 1.55, -0.15, 0, TAU);
      x.fill();
      x.fillStyle = C.tip;
      x.beginPath();
      x.moveTo(6, -0.5);
      x.quadraticCurveTo(8.4, -1.2, 8.6, 0.2);
      x.quadraticCurveTo(7.6, -0.1, 6.2, 0.3);
      x.closePath();
      x.fill();
      x.beginPath();
      x.moveTo(6, 1.2);
      x.quadraticCurveTo(8, 2.1, 8.3, 0.9);
      x.quadraticCurveTo(7.3, 1, 6.1, 0.6);
      x.closePath();
      x.fill();
      x.strokeStyle = "rgba(30,10,4,.35)";
      x.lineWidth = 0.22;
      x.beginPath();
      x.ellipse(4.6, 0.5, 2, 1.55, -0.15, 0, TAU);
      x.stroke();
      out.claw = { canvas: c, ppu, px: 0.02, py: 0.5 };
    }
    return out;
  }
  const FROGS = [
    { back: "#5E8441", light: "#9CBC64", dark: "#2E4A2B", spot: "#3B5C31", fold: "#D9DEA4", belly: "#DED6A8", eye: "#D9B45C", pupil: "#1B2415", web: "#94AC66", sac: "#E7DDA4" },
    { back: "#727B40", light: "#ADB46B", dark: "#3B4527", spot: "#4D5A31", fold: "#D2D29A", belly: "#D4CB96", eye: "#CBA64A", pupil: "#20241A", web: "#9EA767", sac: "#DED19A" }
  ];
  function frogSprites(v, ppu = 4) {
    const F = FROGS[v], out = {}, n = valueNoise(911 + v * 37);
    const bodyLight = (x, h) => {
      const g = x.createLinearGradient(0, -h, 0, h);
      g.addColorStop(0, F.dark);
      g.addColorStop(0.22, F.back);
      g.addColorStop(0.5, F.light);
      g.addColorStop(0.78, F.back);
      g.addColorStop(1, F.dark);
      return g;
    };
    const mottle = (x, w, h, count) => {
      for (let i = 0; i < count; i++) {
        const px = (hash(i * 3.17 + v * 11) - 0.5) * w * 2, py = (hash(i * 7.31 + v * 23) - 0.5) * h * 2;
        const q = fbm(n, px * 0.22, py * 0.26, 3);
        x.fillStyle = q > 0.53 ? "rgba(28,54,30,.15)" : "rgba(226,232,166,.09)";
        x.beginPath();
        x.ellipse(px, py, 0.45 + q * 1.05, 0.35 + q * 0.7, px * 0.09, 0, TAU);
        x.fill();
      }
      x.fillStyle = "rgba(30,52,32,.1)";
      for (let gx = -w; gx < w; gx += 1.2) for (let gy = -h; gy < h; gy += 1.2) {
        x.beginPath();
        x.ellipse(gx + hash(gx * 7 + gy) * 0.4, gy, 0.22, 0.15, 0, 0, TAU);
        x.fill();
      }
    };
    const satin = (x, w, h) => {
      const g = x.createLinearGradient(0, -h, 0, h);
      g.addColorStop(0, "rgba(8,28,16,.16)");
      g.addColorStop(0.28, "rgba(255,248,208,.1)");
      g.addColorStop(0.55, "rgba(255,248,208,.03)");
      g.addColorStop(1, "rgba(8,28,16,.2)");
      x.fillStyle = g;
      x.fillRect(-w, -h, w * 2, h * 2);
    };
    {
      const c = canvas(36 * ppu, 26 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(18, 13);
      const p = new Path2D();
      p.moveTo(15.4, 0);
      p.bezierCurveTo(15.4, -3.8, 13.2, -6.6, 9.2, -7.5);
      p.bezierCurveTo(6, -8.2, 2, -8.7, -2.5, -8.4);
      p.bezierCurveTo(-8.5, -8, -13.4, -6.2, -15, -3.1);
      p.bezierCurveTo(-16.4, -1.2, -16.4, 1.2, -15, 3.1);
      p.bezierCurveTo(-13.4, 6.2, -8.5, 8, -2.5, 8.4);
      p.bezierCurveTo(2, 8.7, 6, 8.2, 9.2, 7.5);
      p.bezierCurveTo(13.2, 6.6, 15.4, 3.8, 15.4, 0);
      p.closePath();
      x.fillStyle = bodyLight(x, 9);
      x.fill(p);
      x.save();
      x.clip(p);
      mottle(x, 16, 8.5, 120);
      for (const [mx, my, mr] of [[-7, -2.4, 2.1], [-1.5, 3.1, 1.7], [3, -3.4, 1.4], [-11, 1.4, 1.5], [6, 1.8, 1.1]]) {
        x.beginPath();
        x.ellipse(mx, my, mr * 1.35, mr, -0.3, 0, TAU);
        x.fillStyle = "rgba(38,64,36,.15)";
        x.fill();
      }
      for (const s of [-1, 1]) {
        x.beginPath();
        x.moveTo(8, s * 5.4);
        x.bezierCurveTo(2, s * 6.6, -6, s * 6.2, -13.5, s * 3.4);
        x.strokeStyle = F.fold;
        x.globalAlpha = 0.24;
        x.lineWidth = 0.6;
        x.stroke();
        x.beginPath();
        x.moveTo(8, s * 5.9);
        x.bezierCurveTo(2, s * 7.1, -6, s * 6.8, -13.5, s * 3.9);
        x.strokeStyle = "rgba(30,55,30,.22)";
        x.globalAlpha = 1;
        x.lineWidth = 0.35;
        x.stroke();
      }
      satin(x, 17, 9);
      x.restore();
      x.strokeStyle = "rgba(28,50,28,.5)";
      x.lineWidth = 0.4;
      x.stroke(p);
      for (const s of [-1, 1]) {
        const ex = 8.6, ey = s * 5.9;
        x.beginPath();
        x.ellipse(3.4, s * 6.7, 1.5, 1.35, 0, 0, TAU);
        x.fillStyle = "rgba(42,66,38,.5)";
        x.fill();
        x.strokeStyle = "rgba(200,210,150,.24)";
        x.lineWidth = 0.2;
        x.stroke();
        const eg = x.createRadialGradient(ex + 0.4, ey - 0.5, 0.3, ex, ey, 3.1);
        eg.addColorStop(0, "#f4e6a6");
        eg.addColorStop(0.35, F.eye);
        eg.addColorStop(1, "#6b6a2d");
        x.beginPath();
        x.ellipse(ex, ey, 2.7, 2.4, s * 0.12, 0, TAU);
        x.fillStyle = eg;
        x.fill();
        x.strokeStyle = "rgba(30,48,26,.65)";
        x.lineWidth = 0.32;
        x.stroke();
        x.beginPath();
        x.ellipse(ex + 0.35, ey, 1.5, 0.65, s * 0.1, 0, TAU);
        x.fillStyle = F.pupil;
        x.fill();
        x.beginPath();
        x.arc(ex + 1.1, ey - 1, 0.38, 0, TAU);
        x.fillStyle = "rgba(255,253,230,.9)";
        x.fill();
        x.beginPath();
        x.ellipse(13.3, s * 1.8, 0.42, 0.3, 0, 0, TAU);
        x.fillStyle = "rgba(28,46,28,.6)";
        x.fill();
      }
      x.beginPath();
      x.moveTo(13.6, -3.5);
      x.quadraticCurveTo(16.2, 0, 13.6, 3.5);
      x.strokeStyle = "rgba(36,55,32,.5)";
      x.lineWidth = 0.35;
      x.stroke();
      out.body = { canvas: c, ppu, px: 0.5, py: 0.5 };
    }
    {
      const c = canvas(21 * ppu, 12 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(1.2, 6);
      x.lineJoin = "round";
      const thigh = new Path2D();
      thigh.moveTo(0, -2.5);
      thigh.bezierCurveTo(3.5, -4.6, 7.5, -4.4, 9.6, -2.6);
      thigh.bezierCurveTo(11.6, -1, 10.8, 1.2, 11.6, 2.4);
      thigh.bezierCurveTo(8, 4.6, 3.5, 4.2, 0, 2.5);
      thigh.closePath();
      x.fillStyle = bodyLight(x, 4.6);
      x.fill(thigh);
      x.save();
      x.clip(thigh);
      mottle(x, 10, 4.2, 28);
      satin(x, 11, 5);
      x.restore();
      x.strokeStyle = "rgba(28,48,28,.48)";
      x.lineWidth = 0.3;
      x.stroke(thigh);
      const foot = new Path2D();
      foot.moveTo(10.4, 1.2);
      foot.quadraticCurveTo(14, -3.6, 19.2, -3.2);
      foot.quadraticCurveTo(17, -1.4, 18.6, -0.7);
      foot.quadraticCurveTo(16.6, 0.5, 19.6, 1.4);
      foot.quadraticCurveTo(17, 2.4, 18, 4.1);
      foot.quadraticCurveTo(14.2, 4.2, 10.4, 3.1);
      foot.closePath();
      const fg = x.createLinearGradient(10, -3, 20, 4);
      fg.addColorStop(0, F.back);
      fg.addColorStop(1, F.web);
      x.fillStyle = fg;
      x.fill(foot);
      x.strokeStyle = "rgba(35,58,32,.5)";
      x.lineWidth = 0.28;
      x.stroke(foot);
      for (const [tx, ty] of [[19.2, -3.2], [18.6, -0.7], [19.6, 1.4], [18, 4.1]]) {
        x.beginPath();
        x.moveTo(11, 2);
        x.quadraticCurveTo(15, (2 + ty) / 2, tx, ty);
        x.strokeStyle = "rgba(228,226,166,.45)";
        x.lineWidth = 0.3;
        x.stroke();
      }
      out.hind = { canvas: c, ppu, px: 1.2 / 21, py: 0.5 };
    }
    {
      const c = canvas(13 * ppu, 8 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(1, 4);
      x.lineCap = "round";
      x.strokeStyle = F.back;
      x.lineWidth = 2.6;
      x.beginPath();
      x.moveTo(0, 0);
      x.quadraticCurveTo(4, -1, 7.3, 0.5);
      x.stroke();
      x.strokeStyle = "rgba(226,230,160,.32)";
      x.lineWidth = 0.55;
      x.beginPath();
      x.moveTo(0.4, -0.8);
      x.quadraticCurveTo(4, -1.7, 7, -0.2);
      x.stroke();
      for (const [tx, ty] of [[11.4, -2.5], [11.8, -0.7], [11.4, 1.3], [10.2, 2.8]]) {
        x.beginPath();
        x.moveTo(7, 0.4);
        x.quadraticCurveTo(9.4, ty * 0.8, tx, ty);
        x.strokeStyle = F.back;
        x.lineWidth = 0.8;
        x.stroke();
        x.beginPath();
        x.arc(tx, ty, 0.42, 0, TAU);
        x.fillStyle = F.web;
        x.fill();
      }
      out.front = { canvas: c, ppu, px: 1 / 13, py: 0.5 };
    }
    {
      const c = canvas(20 * ppu, 18 * ppu), x = c.getContext("2d");
      x.scale(ppu, ppu);
      x.translate(6, 9);
      const g = x.createRadialGradient(2, -1, 0.8, 4, 0, 8.4);
      g.addColorStop(0, F.sac);
      g.addColorStop(0.6, F.belly);
      g.addColorStop(1, "rgba(74,98,55,0)");
      x.beginPath();
      x.ellipse(4, 0, 7.7, 8, 0, 0, TAU);
      x.fillStyle = g;
      x.fill();
      x.beginPath();
      x.ellipse(2, -3.4, 3.2, 1.4, -0.3, 0, TAU);
      x.fillStyle = "rgba(255,250,215,.2)";
      x.fill();
      out.throat = { canvas: c, ppu, px: 6 / 20, py: 0.5 };
    }
    return out;
  }
  function pelletSprite() {
    const c = canvas(28, 28), ctx = c.getContext("2d"), g = ctx.createRadialGradient(11, 10, 1, 14, 14, 11);
    g.addColorStop(0, "#e2c27c");
    g.addColorStop(0.35, "#b88645");
    g.addColorStop(0.85, "#7c5226");
    g.addColorStop(1, "rgba(90,60,30,0)");
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.arc(14, 14, 11, 0, TAU);
    ctx.fill();
    ctx.fillStyle = "rgba(255,248,220,.75)";
    ctx.beginPath();
    ctx.ellipse(10.5, 9.5, 2.6, 1.8, -0.6, 0, TAU);
    ctx.fill();
    return { canvas: c, ppu: 4, px: 0.5, py: 0.5 };
  }
  function dotSprite() {
    const c = canvas(48, 48), ctx = c.getContext("2d"), g = ctx.createRadialGradient(24, 24, 0, 24, 24, 23);
    g.addColorStop(0, "rgba(255,255,255,1)");
    g.addColorStop(0.25, "rgba(255,255,255,.75)");
    g.addColorStop(0.6, "rgba(255,255,255,.18)");
    g.addColorStop(1, "rgba(255,255,255,0)");
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 48, 48);
    return { canvas: c, ppu: 4, px: 0.5, py: 0.5 };
  }
  function flakeSprite() {
    const c = canvas(32, 32), ctx = c.getContext("2d"), g = ctx.createRadialGradient(15, 15, 0, 16, 16, 15);
    g.addColorStop(0, "rgba(255,255,255,1)");
    g.addColorStop(0.45, "rgba(250,252,255,.92)");
    g.addColorStop(0.8, "rgba(240,246,255,.35)");
    g.addColorStop(1, "rgba(240,246,255,0)");
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, 32, 32);
    return { canvas: c, ppu: 4, px: 0.5, py: 0.5 };
  }
  function ringSprite() {
    const c = canvas(64, 64), ctx = c.getContext("2d");
    ctx.strokeStyle = "rgba(255,255,255,.3)";
    ctx.lineWidth = 7;
    ctx.beginPath();
    ctx.arc(32, 32, 24, 0, Math.PI * 2);
    ctx.stroke();
    ctx.strokeStyle = "rgba(255,255,255,.95)";
    ctx.lineWidth = 2.4;
    ctx.beginPath();
    ctx.arc(32, 32, 24, 0, Math.PI * 2);
    ctx.stroke();
    return { canvas: c, ppu: 4, px: 0.5, py: 0.5 };
  }
  function streakSprite() {
    const c = canvas(10, 90), ctx = c.getContext("2d"), g = ctx.createLinearGradient(0, 0, 0, 90);
    g.addColorStop(0, "rgba(255,255,255,0)");
    g.addColorStop(0.75, "rgba(255,255,255,.55)");
    g.addColorStop(1, "rgba(255,255,255,.9)");
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.moveTo(4.4, 0);
    ctx.lineTo(5.6, 0);
    ctx.lineTo(6.4, 89);
    ctx.lineTo(3.6, 89);
    ctx.closePath();
    ctx.fill();
    return { canvas: c, ppu: 1, px: 0.5, py: 1 };
  }
  function petalSprite(ppu = 4) {
    const c = canvas(20 * ppu, 10 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(1, 5);
    const p = new Path2D();
    p.moveTo(0, 0);
    p.bezierCurveTo(3, -4.2, 12, -4.6, 18, 0);
    p.bezierCurveTo(12, 4.6, 3, 4.2, 0, 0);
    p.closePath();
    const g = ctx.createLinearGradient(0, 0, 18, 0);
    g.addColorStop(0, "#f6efe8");
    g.addColorStop(0.55, "#f1cfd6");
    g.addColorStop(1, "#e493a8");
    ctx.fillStyle = g;
    ctx.fill(p);
    ctx.save();
    ctx.clip(p);
    ctx.strokeStyle = "rgba(205,120,145,.35)";
    ctx.lineWidth = 0.2;
    for (let k = -3; k <= 3; k++) {
      ctx.beginPath();
      ctx.moveTo(0.5, 0);
      ctx.quadraticCurveTo(9, k * 1.1, 18, k * 0.3);
      ctx.stroke();
    }
    const s = ctx.createLinearGradient(0, -4, 0, 4);
    s.addColorStop(0, "rgba(255,255,255,.35)");
    s.addColorStop(0.5, "rgba(255,255,255,0)");
    s.addColorStop(1, "rgba(120,60,80,.15)");
    ctx.fillStyle = s;
    ctx.fillRect(0, -5, 19, 10);
    ctx.restore();
    return { canvas: c, ppu, px: 0.5, py: 0.5 };
  }
  function lotusDew(ctx, cx, cy, rx, ry, dry = false, petals = false) {
    const beads = petals ? [[-0.29, -0.11, 0.034], [0.26, 0.15, 0.025]] : [[-0.32, -0.25, 0.062], [0.34, 0.18, 0.052], [-0.1, 0.43, 0.028], [0.1, -0.4, 0.023]];
    ctx.save();
    ctx.globalCompositeOperation = "source-atop";
    ctx.globalAlpha = dry ? 0.5 : 0.9;
    for (const [dx, dy, size] of dry ? beads.slice(0, 2) : beads) {
      const x = cx + dx * rx, y = cy + dy * ry, r = size * rx, h = r * 0.85;
      ctx.fillStyle = "rgba(6,37,34,.27)";
      ctx.beginPath();
      ctx.ellipse(x + r * 0.18, y + h * 0.35, r * 1.07, h, 0, 0, TAU);
      ctx.fill();
      const glass = ctx.createRadialGradient(x - r * 0.28, y - h * 0.3, r * 0.08, x, y, r);
      glass.addColorStop(0, "rgba(231,250,228,.60)");
      glass.addColorStop(0.35, "rgba(156,213,186,.24)");
      glass.addColorStop(0.72, "rgba(34,97,77,.16)");
      glass.addColorStop(1, "rgba(183,231,211,.52)");
      ctx.fillStyle = glass;
      ctx.beginPath();
      ctx.ellipse(x, y, r, h, 0, 0, TAU);
      ctx.fill();
      ctx.strokeStyle = "rgba(220,244,220,.55)";
      ctx.lineWidth = Math.max(0.4, r * 0.12);
      ctx.beginPath();
      ctx.ellipse(x, y, r * 0.82, h * 0.82, 0, 0.1, Math.PI * 0.68);
      ctx.stroke();
      ctx.fillStyle = "rgba(250,255,238,.88)";
      ctx.beginPath();
      ctx.ellipse(x - r * 0.28, y - h * 0.35, r * 0.24, h * 0.17, -0.45, 0, TAU);
      ctx.fill();
    }
    ctx.restore();
  }
  function lotusLeafSprite(age = "green", ppu = 2) {
    const c = canvas(96 * ppu, 80 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(48, 40);
    const dry = age === "dry", yellow = age === "yellow", rnd = randomSeed(dry ? 143 : yellow ? 97 : 41);
    const path = new Path2D();
    for (let i = 0; i <= 100; i++) {
      const a = 0.15 + i / 100 * (TAU - 0.38), r = 39 * (1 + Math.sin(a * 11) * 0.035 + Math.sin(a * 5 + 1) * 0.03);
      const x = Math.cos(a) * r, y = Math.sin(a) * r * (dry ? 0.54 : 0.8);
      if (i === 0) path.moveTo(x, y);
      else path.lineTo(x, y);
    }
    path.lineTo(34, 0);
    path.closePath();
    const g = ctx.createRadialGradient(-10, -11, 2, 3, 4, 43);
    const colors = dry ? ["#ba985b", "#80613b", "#493d2e"] : yellow ? ["#d6bd60", "#9b9b47", "#566c37"] : ["#a5bd6c", "#608d53", "#2d604b"];
    colors.forEach((color, i) => g.addColorStop(i / 2, color));
    ctx.fillStyle = g;
    ctx.fill(path);
    ctx.strokeStyle = dry ? "#65503a" : "#3f6745";
    ctx.lineWidth = 0.8;
    ctx.stroke(path);
    ctx.save();
    ctx.clip(path);
    ctx.lineWidth = 0.45;
    ctx.strokeStyle = dry ? "rgba(224,190,127,.07)" : "rgba(225,230,146,.06)";
    for (let i = 0; i < 18; i++) {
      const a = i / 18 * TAU, x = Math.cos(a) * 42, y = Math.sin(a) * (dry ? 25 : 34);
      ctx.beginPath();
      ctx.moveTo(2, 2);
      ctx.quadraticCurveTo(x * 0.55 + 2, y * 0.4 + 2, x, y);
      ctx.stroke();
      for (let j = 1; j <= 3; j++) {
        const q = j / 4;
        ctx.beginPath();
        ctx.moveTo(x * q, y * q);
        ctx.lineTo(x * q - Math.sin(a) * 6, y * q + Math.cos(a) * 4);
        ctx.stroke();
      }
    }
    for (let i = 0; i < 700; i++) {
      ctx.fillStyle = rnd() < 0.5 ? "rgba(234,223,154,.06)" : "rgba(27,58,37,.07)";
      ctx.fillRect(rnd() * 90 - 45, rnd() * 70 - 35, 0.5 + rnd() * 1.5, 0.4 + rnd());
    }
    if (dry) {
      ctx.strokeStyle = "rgba(58,43,29,.55)";
      ctx.lineWidth = 1.4;
      for (const a of [0.9, 2.5, 3.8, 5.3]) {
        ctx.beginPath();
        ctx.moveTo(Math.cos(a) * 34, Math.sin(a) * 20);
        ctx.lineTo(Math.cos(a) * 17, Math.sin(a) * 11);
        ctx.stroke();
      }
    }
    ctx.restore();
    ctx.fillStyle = dry ? "#6c5234" : "#b9c778";
    ctx.beginPath();
    ctx.ellipse(2, 2, 2.3, 1.8, 0, 0, TAU);
    ctx.fill();
    lotusDew(ctx, 2, 2, 39, dry ? 23 : 31, dry);
    return { canvas: c, ppu, px: 0.5, py: 0.5 };
  }
  function lotusFlowerSprite(bud = false, ppu = 2) {
    const c = canvas(84 * ppu, 84 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(42, 42);
    const petal = (angle, length, width, inner) => {
      ctx.save();
      ctx.rotate(angle);
      const p = new Path2D();
      p.moveTo(0, 5);
      p.bezierCurveTo(-width, -length * 0.2, -width * 0.5, -length * 0.8, 0, -length);
      p.bezierCurveTo(width * 0.5, -length * 0.8, width, -length * 0.2, 0, 5);
      const g = ctx.createLinearGradient(0, 3, 0, -length);
      g.addColorStop(0, "#e9ce9f");
      g.addColorStop(0.35, inner ? "#fff1df" : "#f2d6ce");
      g.addColorStop(0.8, "#eba2b1");
      g.addColorStop(1, "#bd627f");
      ctx.fillStyle = g;
      ctx.fill(p);
      ctx.strokeStyle = "rgba(153,74,100,.11)";
      ctx.lineWidth = 0.5;
      ctx.stroke(p);
      ctx.strokeStyle = "rgba(255,241,226,.10)";
      ctx.lineWidth = 0.3;
      for (const offset of [-0.3, 0, 0.3]) {
        ctx.beginPath();
        ctx.moveTo(0, 1);
        ctx.quadraticCurveTo(width * offset, -length * 0.45, 0, -length * 0.9);
        ctx.stroke();
      }
      ctx.restore();
    };
    if (bud) {
      ctx.strokeStyle = "#5b7950";
      ctx.lineWidth = 2.2;
      ctx.beginPath();
      ctx.moveTo(0, 30);
      ctx.quadraticCurveTo(4, 16, 0, 2);
      ctx.stroke();
      petal(-0.18, 23, 10, false);
      petal(0.13, 26, 9, true);
    } else {
      for (let i = 0; i < 11; i++) petal(i / 11 * TAU, 35 + Math.sin(i * 2) * 2, 13, false);
      for (let i = 0; i < 8; i++) petal((i + 0.35) / 8 * TAU, 25, 11, true);
      for (let i = 0; i < 6; i++) petal((i + 0.1) / 6 * TAU, 15, 7, true);
      ctx.fillStyle = "#ddaf55";
      ctx.beginPath();
      ctx.arc(0, 0, 6, 0, TAU);
      ctx.fill();
      for (let i = 0; i < 15; i++) {
        const a = i / 15 * TAU;
        ctx.fillStyle = "#f6de87";
        ctx.beginPath();
        ctx.arc(Math.cos(a) * 6, Math.sin(a) * 6, 1.1, 0, TAU);
        ctx.fill();
      }
      lotusDew(ctx, 0, 0, 35, 35, false, true);
    }
    return { canvas: c, ppu, px: 0.5, py: 0.5 };
  }
  function lotusPodSprite(dry = false, ppu = 2) {
    const c = canvas(60 * ppu, 86 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    const rnd = randomSeed(dry ? 263 : 167), noise = valueNoise(dry ? 61 : 53);
    ctx.strokeStyle = dry ? "#66583f" : "#355747";
    ctx.lineWidth = 2.8;
    ctx.beginPath();
    ctx.moveTo(25, 79);
    ctx.bezierCurveTo(32, 61, 26, 52, 29, 33);
    ctx.stroke();
    ctx.strokeStyle = dry ? "#b19d75" : "#8d9f61";
    ctx.lineWidth = 0.8;
    ctx.stroke();
    const g = ctx.createLinearGradient(13, 13, 44, 38);
    g.addColorStop(0, dry ? "#a69167" : "#859a58");
    g.addColorStop(0.5, dry ? "#776344" : "#5d753f");
    g.addColorStop(1, dry ? "#40392d" : "#294e3d");
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.moveTo(10, 22);
    ctx.lineTo(22, 42);
    ctx.quadraticCurveTo(30, 46, 38, 41);
    ctx.lineTo(50, 22);
    ctx.closePath();
    ctx.fill();
    ctx.strokeStyle = dry ? "rgba(184,156,98,.26)" : "rgba(142,161,80,.25)";
    ctx.lineWidth = 1;
    for (let i = 0; i < 8; i++) {
      ctx.beginPath();
      ctx.moveTo(12 + i * 5, 23);
      ctx.quadraticCurveTo(22 + i * 2, 34, 25 + i * 1.5, 41);
      ctx.stroke();
    }
    const cap = new Path2D();
    for (let i = 0; i <= 64; i++) {
      const a = i / 64 * TAU, r = 1 + Math.sin(a * 9 + 1) * 0.025 + Math.cos(a * 5) * 0.03, x = 30 + Math.cos(a) * 21 * r, y = 21 + Math.sin(a) * 12.5 * r;
      i ? cap.lineTo(x, y) : cap.moveTo(x, y);
    }
    cap.closePath();
    const light = ctx.createLinearGradient(11, 10, 46, 33);
    light.addColorStop(0, dry ? "#c6ae7b" : "#b2b676");
    light.addColorStop(0.5, dry ? "#927d54" : "#819552");
    light.addColorStop(1, dry ? "#5c523b" : "#486740");
    ctx.fillStyle = light;
    ctx.fill(cap);
    ctx.save();
    ctx.clip(cap);
    for (let i = 0; i < 190; i++) {
      const x = 8 + rnd() * 44, y = 7 + rnd() * 29, v = noise(x * 0.32, y * 0.38);
      ctx.strokeStyle = v > 0.5 ? "rgba(205,197,131,.17)" : "rgba(36,58,40,.23)";
      ctx.lineWidth = 0.4 + rnd() * 1.2;
      ctx.beginPath();
      ctx.moveTo(x, y);
      ctx.lineTo(x + 1 + rnd() * 2, y - 0.5 - rnd());
      ctx.stroke();
    }
    for (const [x, y] of [[20, 19], [29, 14], [40, 18], [18, 25], [30, 24], [40, 27]]) {
      const hollow = ctx.createRadialGradient(x - 0.4, y + 0.5, 0.2, x, y, 3.6);
      hollow.addColorStop(0, dry ? "#2e2d25" : "#253e30");
      hollow.addColorStop(0.65, dry ? "#594d32" : "#47613b");
      hollow.addColorStop(1, dry ? "#a39161" : "#92a25c");
      ctx.fillStyle = hollow;
      ctx.beginPath();
      ctx.ellipse(x, y, 3.2, 2.7, -0.2, 0, TAU);
      ctx.fill();
      ctx.strokeStyle = dry ? "rgba(218,193,137,.5)" : "rgba(202,207,133,.5)";
      ctx.lineWidth = 0.55;
      ctx.beginPath();
      ctx.ellipse(x, y, 3, 2.5, -0.2, Math.PI, TAU);
      ctx.stroke();
    }
    ctx.restore();
    if (dry) {
      ctx.strokeStyle = "rgba(239,241,228,.7)";
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.ellipse(30, 19, 20, 12, -0.08, Math.PI, TAU);
      ctx.stroke();
    }
    return { canvas: c, ppu, px: 0.5, py: 0.72 };
  }
  function lotusStemSprite(ppu = 2) {
    const c = canvas(68 * ppu, 94 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.strokeStyle = "#8e7755";
    ctx.lineWidth = 2.4;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.moveTo(22, 86);
    ctx.bezierCurveTo(20, 57, 34, 40, 29, 18);
    ctx.lineTo(42, 10);
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(45, 87);
    ctx.quadraticCurveTo(39, 58, 51, 34);
    ctx.lineTo(43, 28);
    ctx.stroke();
    ctx.strokeStyle = "rgba(226,216,186,.65)";
    ctx.lineWidth = 0.65;
    ctx.beginPath();
    ctx.moveTo(21, 84);
    ctx.quadraticCurveTo(24, 49, 29, 24);
    ctx.stroke();
    return { canvas: c, ppu, px: 0.5, py: 0.86 };
  }
  function lanternSprite(ppu = 2) {
    const c = canvas(60 * ppu, 60 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(30, 30);
    const rnd = randomSeed(613), noise = valueNoise(37);
    const petal = (angle, len, wide, inner, alpha) => {
      ctx.save();
      ctx.rotate(angle);
      ctx.globalAlpha = alpha;
      const p = new Path2D();
      p.moveTo(0, 3.5);
      p.bezierCurveTo(-wide, -len * 0.12, -wide * 0.95, -len * 0.62, -wide * 0.38, -len * 0.86);
      p.quadraticCurveTo(0, -len, wide * 0.38, -len * 0.86);
      p.bezierCurveTo(wide * 0.95, -len * 0.62, wide, -len * 0.12, 0, 3.5);
      const g = ctx.createLinearGradient(0, 3.5, 0, -len);
      if (inner) {
        g.addColorStop(0, "#fdeed9");
        g.addColorStop(0.5, "#f7d2ba");
        g.addColorStop(1, "#e9ab90");
      } else {
        g.addColorStop(0, "#f2d8c6");
        g.addColorStop(0.45, "#ecc0ac");
        g.addColorStop(0.8, "#dc9c8a");
        g.addColorStop(1, "#c98477");
      }
      ctx.fillStyle = g;
      ctx.fill(p);
      ctx.globalAlpha = alpha * 0.38;
      ctx.strokeStyle = "rgba(140,82,68,.9)";
      ctx.lineWidth = 0.45;
      ctx.beginPath();
      ctx.moveTo(0, 1.5);
      ctx.quadraticCurveTo(wide * 0.1, -len * 0.45, 0, -len * 0.88);
      ctx.stroke();
      ctx.globalAlpha = alpha * 0.32;
      ctx.strokeStyle = "rgba(255,247,230,.95)";
      ctx.lineWidth = 0.6;
      ctx.stroke(p);
      ctx.restore();
    };
    for (let i = 0; i < 8; i++) petal(i / 8 * TAU + 0.1, 20 + Math.sin(i * 1.7) * 1.4, 8.4, false, 0.94);
    for (let i = 0; i < 6; i++) petal((i + 0.45) / 6 * TAU, 13, 6.2, true, 0.92);
    const glow = ctx.createRadialGradient(0, 0, 0, 0, 0, 8);
    glow.addColorStop(0, "rgba(255,236,186,.85)");
    glow.addColorStop(0.42, "rgba(247,197,130,.45)");
    glow.addColorStop(1, "rgba(226,164,102,0)");
    ctx.fillStyle = glow;
    ctx.beginPath();
    ctx.arc(0, 0, 8, 0, TAU);
    ctx.fill();
    ctx.fillStyle = "rgba(255,242,204,.9)";
    ctx.beginPath();
    ctx.arc(0, 0, 1.7, 0, TAU);
    ctx.fill();
    for (let i = 0; i < 150; i++) {
      const a = rnd() * TAU, r = Math.sqrt(rnd()) * 20, x = Math.cos(a) * r, y = Math.sin(a) * r;
      ctx.fillStyle = noise(x * 0.22, y * 0.22) > 0.5 ? "rgba(255,246,226,.06)" : "rgba(122,74,60,.06)";
      ctx.fillRect(x, y, 0.8, 0.8);
    }
    const soft = canvas(60 * ppu, 60 * ppu), sc = soft.getContext("2d");
    sc.filter = `blur(${0.8 * ppu}px)`;
    sc.drawImage(c, 0, 0);
    sc.filter = "none";
    return { canvas: soft, ppu, px: 0.5, py: 0.5 };
  }
  function leafWaterSprite(ppu = 2) {
    const c = canvas(56 * ppu, 42 * ppu), ctx = c.getContext("2d");
    ctx.scale(ppu, ppu);
    ctx.translate(28, 21);
    const p = new Path2D();
    for (let i = 0; i <= 48; i++) {
      const a = i / 48 * TAU, r = 1 + Math.sin(a * 3 + 1.2) * 0.04 + Math.cos(a * 5) * 0.03, x = Math.cos(a) * 20 * r, y = Math.sin(a) * 13 * r;
      i ? p.lineTo(x, y) : p.moveTo(x, y);
    }
    p.closePath();
    const g = ctx.createLinearGradient(0, -13, 0, 13);
    g.addColorStop(0, "rgba(214,238,232,.68)");
    g.addColorStop(0.45, "rgba(150,190,183,.56)");
    g.addColorStop(1, "rgba(92,137,132,.6)");
    ctx.fillStyle = g;
    ctx.fill(p);
    ctx.save();
    ctx.clip(p);
    const sky = ctx.createLinearGradient(0, -13, 0, 2);
    sky.addColorStop(0, "rgba(238,249,242,.5)");
    sky.addColorStop(1, "rgba(238,249,242,0)");
    ctx.fillStyle = sky;
    ctx.fillRect(-22, -14, 44, 18);
    const dark = ctx.createLinearGradient(0, 3, 0, 13);
    dark.addColorStop(0, "rgba(36,74,72,0)");
    dark.addColorStop(1, "rgba(28,60,58,.32)");
    ctx.fillStyle = dark;
    ctx.fillRect(-22, 2, 44, 12);
    ctx.restore();
    ctx.strokeStyle = "rgba(228,248,240,.55)";
    ctx.lineWidth = 1.1;
    ctx.stroke(p);
    ctx.strokeStyle = "rgba(255,255,250,.75)";
    ctx.lineWidth = 0.5;
    ctx.beginPath();
    ctx.ellipse(-3, -3.5, 6.5, 2.4, -0.35, 0, TAU);
    ctx.stroke();
    ctx.fillStyle = "rgba(255,255,250,.8)";
    ctx.beginPath();
    ctx.ellipse(2.5, 1, 1.6, 0.9, -0.3, 0, TAU);
    ctx.fill();
    return { canvas: c, ppu, px: 0.5, py: 0.5 };
  }
  function paintLotusCutout(c, leaf, age) {
    const ctx = c.getContext("2d"), W = c.width, H = c.height, original = ctx.getImageData(0, 0, W, H);
    const soft = canvas(W, H), sc = soft.getContext("2d");
    sc.filter = "blur(3px)";
    sc.drawImage(c, 0, 0);
    const blurred = sc.getImageData(0, 0, W, H).data, data = original.data, noise = valueNoise(47 + age * 29);
    const tones = age === 2 ? [[40, 44, 39], [99, 83, 57], [166, 141, 86]] : age === 1 ? [[34, 62, 50], [119, 121, 57], [189, 166, 89]] : [[13, 48, 46], [31, 86, 73], [111, 162, 91]];
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
      const i = (y * W + x) * 4;
      if (!data[i + 3]) continue;
      const nx = (x - W * 0.49) / (W * 0.44), ny = (y - H * 0.52) / (H * 0.43), a = Math.atan2(ny, nx), r = Math.hypot(nx, ny);
      const luma = (blurred[i] * 0.3 + blurred[i + 1] * 0.59 + blurred[i + 2] * 0.11) / 255;
      const brush = Math.floor(noise(x / 11, y / 8) * 6) / 5 - 0.5;
      if (leaf) {
        const fold = Math.cos(a * 13 + r * 2) * 0.011 + Math.sin(a * 6 - r * 3) * 8e-3;
        const q = clamp01(0.53 - nx * 0.13 - ny * 0.18 + fold + brush * 0.08 + (luma - 0.4) * 0.065 - smooth(0.83, 1.12, r) * 0.17);
        const k = q < 0.5 ? 0 : 1, t = q < 0.5 ? q * 2 : q * 2 - 1;
        for (let ch = 0; ch < 3; ch++) data[i + ch] = mix(tones[k][ch], tones[k + 1][ch], t) + (noise(x / 2.5, y / 3) - 0.5) * 2;
      } else {
        const green = blurred[i + 1] > blurred[i] * 1.06 && y > H * 0.48;
        const gold = blurred[i] > blurred[i + 2] * 1.3 && blurred[i + 1] > blurred[i + 2] * 1.18;
        const colors = green ? [[27, 61, 49], [108, 137, 78]] : gold ? [[145, 111, 52], [230, 204, 113]] : [[115, 65, 87], [246, 220, 212]];
        const q = clamp01((luma - 0.21) / 0.69 + brush * 0.025 - nx * 0.045 - ny * 0.035);
        for (let ch = 0; ch < 3; ch++) data[i + ch] = mix(mix(colors[0][ch], colors[1][ch], q), blurred[i + ch], gold || green ? 0.1 : 0.15) + (noise(x / 3, y / 4) - 0.5) * 1.5;
      }
    }
    ctx.putImageData(original, 0, 0);
    if (!leaf) {
      if (age === 3) lotusDew(ctx, W * 0.5, H * 0.5, W * 0.43, H * 0.43, false, true);
      return;
    }
    ctx.save();
    ctx.globalCompositeOperation = "source-atop";
    ctx.lineCap = "round";
    const rnd = randomSeed(93), cx = W * 0.49, cy = H * 0.52;
    for (let j = 0; j < 16; j++) {
      const a = j / 16 * TAU + 0.04, ex = Math.cos(a) * W * 0.44, ey = Math.sin(a) * H * 0.42;
      ctx.strokeStyle = age === 2 ? "rgba(194,173,118,.04)" : "rgba(192,211,130,.045)";
      ctx.lineWidth = 0.75 + rnd() * 0.2;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.quadraticCurveTo(cx + ex * 0.5 - ey * 0.035, cy + ey * 0.48 + ex * 0.025, cx + ex * 0.94, cy + ey * 0.94);
      ctx.stroke();
      for (let k = 1; k < 6; k++) {
        const t = k / 7, px = cx + ex * t, py = cy + ey * t, side = k % 2 ? 1 : -1;
        ctx.strokeStyle = k % 3 ? "rgba(174,196,118,.02)" : "rgba(8,46,45,.03)";
        ctx.lineWidth = 1.2 + rnd() * 1;
        ctx.beginPath();
        ctx.moveTo(px, py);
        ctx.lineTo(px + ex * 0.07 - ey * side * 0.09, py + ey * 0.07 + ex * side * 0.06);
        ctx.stroke();
      }
    }
    ctx.fillStyle = age === 2 ? "#99825b" : "#9eae6e";
    ctx.beginPath();
    ctx.ellipse(cx, cy, 3, 2, -0.3, 0, TAU);
    ctx.fill();
    ctx.restore();
    lotusDew(ctx, cx, cy, W * 0.44, H * 0.42, age === 2);
  }
  function originalLotusSprites(image) {
    const sprites = {};
    for (const [i, name] of ["lotusLeaf", "lotusYellowLeaf", "lotusDryLeaf", "lotusFlower", "lotusBud"].entries()) {
      const w = i < 3 ? 192 : 168, h = i < 3 ? 160 : 168, c = canvas(w, h);
      c.getContext("2d").drawImage(image, i * 192 + (192 - w) / 2, 0, w, h, 0, 0, w, h);
      paintLotusCutout(c, i < 3, i);
      let painted = c, py = i === 4 ? 0.82 : 0.5;
      if (i === 3) {
        painted = canvas(w, 208);
        const ctx = painted.getContext("2d");
        ctx.lineCap = "round";
        ctx.strokeStyle = "#264f43";
        ctx.lineWidth = 4;
        ctx.beginPath();
        ctx.moveTo(85, 188);
        ctx.bezierCurveTo(82, 170, 91, 151, 83, 126);
        ctx.stroke();
        ctx.strokeStyle = "#839b65";
        ctx.lineWidth = 1.2;
        ctx.stroke();
        ctx.drawImage(c, 0, 0);
        py = 0.86;
      }
      sprites[name] = { canvas: painted, ppu: 2, px: 0.5, py };
    }
    return sprites;
  }
  function driftingSprites(image, seasons) {
    const sprites = {};
    for (const defs of Object.values(seasons)) for (const d of defs) {
      const c = canvas(d.w, d.h);
      c.getContext("2d").drawImage(image, d.tx, d.ty, d.w, d.h, 0, 0, d.w, d.h);
      sprites[d.sprite] = { canvas: c, ppu: 1, px: 0.5, py: 0.5 };
    }
    return sprites;
  }
  function miscSprites(previewOnly = false) {
    if (previewOnly) return { fin: finSprite(4, false), finMoto: finSprite(4, true) };
    const s = { fin: finSprite(4, false), finMoto: finSprite(4, true), pellet: pelletSprite(), dot: dotSprite(), flake: flakeSprite(), streak: streakSprite(), ring: ringSprite(), petal: petalSprite() };
    Object.assign(s, { lotusLeaf: lotusLeafSprite(), lotusYellowLeaf: lotusLeafSprite("yellow"), lotusDryLeaf: lotusLeafSprite("dry"), lotusFlower: lotusFlowerSprite(), lotusBud: lotusFlowerSprite(true), lotusPod: lotusPodSprite(), lotusDryPod: lotusPodSprite(true), lotusStem: lotusStemSprite(), lantern: lanternSprite(), leafWater: leafWaterSprite() });
    for (let v = 0; v < TURTLES.length; v++) {
      const t = turtleSprites(v);
      for (const k in t) s[`turtle${v}_${k}`] = t[k];
    }
    for (let b = 0; b < BUTTERFLIES.length; b++) {
      const t = butterflySprites(b);
      s[`bf${b}_wing`] = t.wing;
      s[`bf${b}_body`] = t.body;
    }
    for (let d = 0; d < DRAGONFLIES.length; d++) {
      const t = dragonflySprites(d);
      s[`df${d}_wing`] = t.wing;
      s[`df${d}_body`] = t.body;
    }
    for (let v = 0; v < CRABS.length; v++) {
      const t = crabSprites(v);
      for (const k in t) s[`crab${v}_${k}`] = t[k];
    }
    for (let v = 0; v < FROGS.length; v++) {
      const t = frogSprites(v);
      for (const k in t) s[`frog${v}_${k}`] = t[k];
    }
    return s;
  }
  root.PondArt = { fishSprite, fishLayers, halfWidth, girthOf, miscSprites, originalLotusSprites, driftingSprites, valueNoise, TURTLE_COUNT: TURTLES.length, BUTTERFLY_COUNT: BUTTERFLIES.length, DRAGONFLY_COUNT: DRAGONFLIES.length, CRAB_COUNT: CRABS.length, FROG_COUNT: FROGS.length };
})(window);
