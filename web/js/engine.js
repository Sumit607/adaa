// Adaa image engine - a line-for-line port of the tested Java engine (core/Px, Enhancer, ImageStats, Look).
// Images are {w, h, p} where p is an Int32Array of ARGB pixels, exactly like the Java Px class.

const fround = Math.fround;

export function px(w, h, p) {
  if (!(w > 0 && h > 0)) throw new Error('empty image');
  p = p || new Int32Array(w * h);
  if (p.length !== w * h) throw new Error('size mismatch');
  return { w, h, p };
}
export const A = c => c >>> 24;
export const R = c => (c >> 16) & 0xff;
export const G = c => (c >> 8) & 0xff;
export const B = c => c & 0xff;
// Java Math.round(float) = floor(x + 0.5)
export const round = v => Math.floor(v + 0.5);
export const clampI = v => (v < 0 ? 0 : v > 255 ? 255 : v);
export const clampF = v => { const i = round(v); return i < 0 ? 0 : i > 255 ? 255 : i; };
export const pack = (a, r, g, b) => ((a << 24) | (clampI(r) << 16) | (clampI(g) << 8) | clampI(b)) | 0;
export const luma = c => ((R(c) * 299 + G(c) * 587 + B(c) * 114) / 1000) | 0;

export function copy(img) { return px(img.w, img.h, img.p.slice()); }

export function mix(from, to, t) {
  if (from.w !== to.w || from.h !== to.h) throw new Error('size mismatch');
  if (t >= 0.999) return to;
  const out = px(from.w, from.h);
  for (let i = 0; i < from.p.length; i++) {
    const x = from.p[i], y = to.p[i];
    out.p[i] = pack(A(y), round(R(x) + t * (R(y) - R(x))), round(G(x) + t * (G(y) - G(x))), round(B(x) + t * (B(y) - B(x))));
  }
  return out;
}

export function shrink(img, maxSide) {
  const { w, h, p } = img;
  const longSide = Math.max(w, h);
  if (longSide <= maxSide) return img;
  const s = fround(maxSide / longSide);
  // 32-bit float maths, exactly like the Java version
  const nw = Math.max(1, round(fround(w * s))), nh = Math.max(1, round(fround(h * s)));
  const out = px(nw, nh);
  for (let y = 0; y < nh; y++) {
    const sy = Math.min(h - 1, fround(y / s) | 0);
    for (let x = 0; x < nw; x++) out.p[y * nw + x] = p[sy * w + Math.min(w - 1, fround(x / s) | 0)];
  }
  return out;
}

export function cropToRatio(img, ratio) {
  const { w, h, p } = img;
  const cur = w / h;
  let nw = w, nh = h;
  if (Math.abs(cur - ratio) < 0.005) return img;
  if (cur > ratio) nw = Math.max(1, round(h * ratio)); else nh = Math.max(1, round(w / ratio));
  const x0 = ((w - nw) / 2) | 0, y0 = ((h - nh) / 2) | 0;
  const out = px(nw, nh);
  for (let y = 0; y < nh; y++) out.p.set(p.subarray((y + y0) * w + x0, (y + y0) * w + x0 + nw), y * nw);
  return out;
}

// ------------------------------------------------------------------ conversions for the browser

export function fromRGBA(data, w, h) {
  const out = px(w, h);
  for (let i = 0, j = 0; i < out.p.length; i++, j += 4) out.p[i] = (0xff << 24) | (data[j] << 16) | (data[j + 1] << 8) | data[j + 2];
  return out;
}
export function toRGBA(img, data) {
  data = data || new Uint8ClampedArray(img.w * img.h * 4);
  for (let i = 0, j = 0; i < img.p.length; i++, j += 4) {
    const c = img.p[i];
    data[j] = R(c); data[j + 1] = G(c); data[j + 2] = B(c); data[j + 3] = 255;
  }
  return data;
}

// ------------------------------------------------------------------ ImageStats

export function hsv(r, g, b, out) {
  const mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn;
  let hue;
  if (d === 0) hue = 0;
  else if (mx === r) hue = 60 * (((g - b) / d) % 6);
  else if (mx === g) hue = 60 * ((b - r) / d + 2);
  else hue = 60 * ((r - g) / d + 4);
  if (hue < 0) hue += 360;
  out[0] = hue; out[1] = mx === 0 ? 0 : d / mx; out[2] = mx / 255;
  return out;
}

export function isSkin(r, g, b) {
  const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
  return r > 60 && g > 30 && b > 15 && (mx - mn) > 12 && Math.abs(r - g) > 10 && r > g && r > b && r - b < 170 && g > b * 0.85;
}

function laplacianVariance(s) {
  const { w, h, p } = s;
  if (w < 3 || h < 3) return 0;
  let sum = 0, sum2 = 0, n = 0;
  for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) {
    const i = y * w + x;
    const lap = 4 * luma(p[i]) - luma(p[i - 1]) - luma(p[i + 1]) - luma(p[i - w]) - luma(p[i + w]);
    sum += lap; sum2 += lap * lap; n++;
  }
  const mean = sum / n;
  return sum2 / n - mean * mean;
}

export function stats(img) {
  const s = shrink(img, 256);
  const n = s.p.length;
  let sumL = 0, sumL2 = 0, sumSat = 0, sumWarm = 0;
  let green = 0, blue = 0, skin = 0, red = 0, gold = 0, dark = 0, bright = 0;
  const h = [0, 0, 0];
  for (const c of s.p) {
    const r = R(c), g = G(c), b = B(c);
    const l = fround(luma(c) / 255);
    sumL += l; sumL2 += l * l;
    hsv(r, g, b, h);
    const hue = h[0], sat = h[1], val = h[2];
    sumSat += sat; sumWarm += (r - b) / 255;
    if (l < 0.2) dark++;
    if (l > 0.8) bright++;
    if (isSkin(r, g, b)) skin++;
    else if (sat > 0.2 && val > 0.15) {
      if (hue >= 70 && hue < 170) green++;
      else if (hue >= 180 && hue < 255) blue++;
      else if ((hue < 12 || hue >= 335) && sat > 0.45) red++;
      else if (hue >= 35 && hue < 60 && sat > 0.4) gold++;
    }
  }
  const meanL = sumL / n;
  const v = sumL2 / n - meanL * meanL;
  return {
    longSide: Math.max(img.w, img.h), meanL, stdL: Math.sqrt(Math.max(0, v)), meanSat: sumSat / n, warmth: sumWarm / n,
    greenFrac: green / n, blueFrac: blue / n, skinFrac: skin / n, redFrac: red / n, goldFrac: gold / n,
    darkFrac: dark / n, brightFrac: bright / n, sharpness: laplacianVariance(shrink(img, 800)),
  };
}

export function describe(s) {
  let t;
  if (s.meanL < 0.28) t = 'Low light';
  else if (s.warmth > 0.09 && s.meanL < 0.75) t = 'Warm, golden light';
  else if (s.meanL > 0.62) t = 'Bright, airy light';
  else t = 'Even light';
  if (s.greenFrac > 0.22) t += ' · greenery';
  if (s.blueFrac > 0.22) t += ' · sky or water';
  if (s.redFrac + s.goldFrac > 0.08) t += ' · rich festive colours';
  if (s.skinFrac > 0.06) t += ' · people';
  return t;
}

// ------------------------------------------------------------------ Enhancer

export const MODES = {
  NATURAL: { label: 'Natural', about: 'Light clean-up. Keeps the face exactly as it is.' },
  HD_BOOST: { label: 'HD Boost', about: 'Upscales small photos 2x and sharpens detail.' },
  NIGHT_FIX: { label: 'Night Fix', about: 'Lifts dark areas, removes noise and colour cast.' },
  OLD_PHOTO: { label: 'Old Photo', about: 'Removes dust and fading, restores contrast and colour.' },
};
export const UPSCALE_BELOW = 1600;

export function enhance(src, mode, strength, allowUpscale = true) {
  strength = Math.max(0, Math.min(1, strength));
  let base = src, out;
  const noise = estimateNoise(src);
  switch (mode) {
    case 'HD_BOOST': {
      let work = keepTexture(src, denoise(src, 2, Math.max(12, 2.2 * noise)), 0.2);
      if (allowUpscale && Math.max(src.w, src.h) < UPSCALE_BELOW) { work = upscale2x(work); base = upscale2x(src); }
      work = stretch(work, 0.4, 99.6, false, 0.7);
      work = unsharp(work, 1.1, 1.1, 2);
      work = clarity(work, 0.22);
      out = vibrance(work, 0.12);
      break;
    }
    case 'NIGHT_FIX': {
      let work = stretch(src, 1.0, 99.5, true, 0.8);
      work = liftShadows(work, 0.62);
      work = denoise(work, 3, Math.max(26, 3 * noise));
      out = unsharp(work, 1.0, 0.55, 4);
      break;
    }
    case 'OLD_PHOTO': {
      let work = median3(src);
      work = denoise(work, 2, Math.max(18, 2.6 * noise));
      work = stretch(work, 1.0, 99.0, true, 1.0);
      work = unsharp(work, 1.2, 0.9, 3);
      out = vibrance(work, 0.18);
      break;
    }
    default: {
      let work = keepTexture(src, denoise(src, 2, Math.max(8, Math.min(32, 2.2 * noise))), 0.25);
      work = stretch(work, 0.3, 99.7, false, 0.55);
      work = unsharp(work, 1.0, 0.65, Math.max(3, round(noise)));
      out = vibrance(work, 0.08);
    }
  }
  return mix(base, out, strength);
}

export function suggestMode(s) {
  if (s.meanL < 0.26) return 'NIGHT_FIX';
  const noBW = s.darkFrac < 0.02 && s.brightFrac < 0.02;
  if ((s.meanSat < 0.12 && s.stdL < 0.17) || (s.stdL < 0.12 && noBW && s.meanSat < 0.3)) return 'OLD_PHOTO';
  if (s.longSide < UPSCALE_BELOW || s.sharpness < 60) return 'HD_BOOST';
  return 'NATURAL';
}

export function suggestReason(s) {
  switch (suggestMode(s)) {
    case 'NIGHT_FIX': return 'This photo is dark - Night Fix will lift it.';
    case 'OLD_PHOTO': return 'Looks faded - Old Photo will restore it.';
    case 'HD_BOOST': return s.longSide < UPSCALE_BELOW
      ? `Small photo (${s.longSide} px) - HD Boost will upscale it.`
      : 'Looks a little soft - HD Boost will sharpen it.';
    default: return 'Looks good - Natural will just polish it.';
  }
}

export function estimateNoise(s) {
  const { w, h, p } = s;
  if (w < 3 || h < 3) return 0;
  const hist = new Int32Array(256);
  let n = 0;
  const step = Math.max(1, ((w * h) / 400000) | 0);
  const L = new Int32Array(p.length);
  for (let i = 0; i < p.length; i++) L[i] = luma(p[i]);
  for (let i = w + 1; i < w * h - w - 1; i += step) {
    const x = i % w;
    if (x === 0 || x === w - 1) continue;
    let sum = 0;
    for (let dy = -w; dy <= w; dy += w) for (let dx = -1; dx <= 1; dx++) sum += L[i + dy + dx];
    const res = Math.abs(L[i] - round(sum / 9));
    hist[Math.min(255, res)]++;
    n++;
  }
  let acc = 0, med = 0;
  for (let v = 0; v < 256; v++) { acc += hist[v]; if (acc * 2 >= n) { med = v; break; } }
  return 1.4826 * med / 0.943;
}

export function denoise(src, radius, sigmaRange) {
  const { w, h, p } = src;
  const out = px(w, h);
  const rangeW = new Float32Array(256);
  for (let d = 0; d < 256; d++) rangeW[d] = Math.exp(-(d * d) / (2.0 * sigmaRange * sigmaRange));
  const k = 2 * radius + 1;
  const spatial = new Float32Array(k * k);
  const sigmaS = Math.max(1, radius * 0.75);
  for (let dy = -radius; dy <= radius; dy++) for (let dx = -radius; dx <= radius; dx++)
    spatial[(dy + radius) * k + dx + radius] = Math.exp(-(dx * dx + dy * dy) / (2.0 * sigmaS * sigmaS));
  const r8 = new Uint8Array(w * h), g8 = new Uint8Array(w * h), b8 = new Uint8Array(w * h);
  for (let i = 0; i < p.length; i++) { const c = p[i]; r8[i] = R(c); g8[i] = G(c); b8[i] = B(c); }
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const ci = y * w + x;
      const cr = r8[ci], cg = g8[ci], cb = b8[ci];
      let sr = 0, sg = 0, sb = 0, sw = 0;
      for (let dy = -radius; dy <= radius; dy++) {
        let yy = y + dy; if (yy < 0) yy = 0; else if (yy >= h) yy = h - 1;
        const row = yy * w, srow = (dy + radius) * k + radius;
        for (let dx = -radius; dx <= radius; dx++) {
          let xx = x + dx; if (xx < 0) xx = 0; else if (xx >= w) xx = w - 1;
          const j = row + xx;
          const nr = r8[j], ng = g8[j], nb = b8[j];
          const d = ((Math.abs(nr - cr) + Math.abs(ng - cg) + Math.abs(nb - cb)) / 3) | 0;
          const wt = spatial[srow + dx] * rangeW[d];
          sr += nr * wt; sg += ng * wt; sb += nb * wt; sw += wt;
        }
      }
      out.p[ci] = pack(A(p[ci]), clampF(sr / sw), clampF(sg / sw), clampF(sb / sw));
    }
  }
  return out;
}

export function keepTexture(original, denoised, amount) {
  const out = px(original.w, original.h);
  for (let i = 0; i < original.p.length; i++) {
    const o = original.p[i], d = denoised.p[i];
    out.p[i] = pack(A(o), round(R(d) + amount * (R(o) - R(d))), round(G(d) + amount * (G(o) - G(d))), round(B(d) + amount * (B(o) - B(d))));
  }
  return out;
}

export function median3(src) {
  const { w, h, p } = src;
  const out = px(w, h);
  const rr = new Int32Array(9), gg = new Int32Array(9), bb = new Int32Array(9);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let i = 0;
    for (let dy = -1; dy <= 1; dy++) {
      const yy = Math.min(h - 1, Math.max(0, y + dy));
      for (let dx = -1; dx <= 1; dx++) {
        const n = p[yy * w + Math.min(w - 1, Math.max(0, x + dx))];
        rr[i] = R(n); gg[i] = G(n); bb[i] = B(n); i++;
      }
    }
    rr.sort(); gg.sort(); bb.sort();
    out.p[y * w + x] = pack(A(p[y * w + x]), rr[4], gg[4], bb[4]);
  }
  return out;
}

function percentile(hist, n, pct) {
  const target = Math.ceil(n * pct / 100.0);
  let acc = 0;
  for (let v = 0; v < 256; v++) { acc += hist[v]; if (acc >= target) return v; }
  return 255;
}

export function stretch(src, lowPct, highPct, perChannel, strength) {
  const hist = [new Int32Array(256), new Int32Array(256), new Int32Array(256), new Int32Array(256)];
  for (const c of src.p) { hist[0][R(c)]++; hist[1][G(c)]++; hist[2][B(c)]++; hist[3][luma(c)]++; }
  const n = src.p.length;
  const lo = [0, 0, 0, 0], hi = [0, 0, 0, 0];
  for (let ch = 0; ch < 4; ch++) {
    lo[ch] = percentile(hist[ch], n, lowPct);
    hi[ch] = percentile(hist[ch], n, highPct);
    if (hi[ch] - lo[ch] < 32) { lo[ch] = Math.max(0, Math.min(lo[ch], 0)); hi[ch] = 255; }
  }
  const lut = [new Int32Array(256), new Int32Array(256), new Int32Array(256)];
  for (let ch = 0; ch < 3; ch++) {
    const l = perChannel ? lo[ch] : lo[3], hg = perChannel ? hi[ch] : hi[3];
    const scale = fround(255 / Math.max(1, hg - l));
    for (let v = 0; v < 256; v++) { const target = (v - l) * scale; lut[ch][v] = clampF(v + strength * (target - v)); }
  }
  const out = px(src.w, src.h);
  for (let i = 0; i < n; i++) { const c = src.p[i]; out.p[i] = pack(A(c), lut[0][R(c)], lut[1][G(c)], lut[2][B(c)]); }
  return out;
}

export function liftShadows(src, gamma) {
  const ratio = new Float32Array(256);
  for (let l = 0; l < 256; l++) { const nl = 255 * Math.pow(l / 255.0, gamma); ratio[l] = l === 0 ? 1 : Math.min(3, nl / l); }
  const out = px(src.w, src.h);
  for (let i = 0; i < src.p.length; i++) {
    const c = src.p[i], l = luma(c), k = ratio[l];
    const add = l === 0 ? round(255 * fround(Math.pow(1 / 255.0, gamma))) : 0;
    out.p[i] = pack(A(c), clampF(R(c) * k + add), clampF(G(c) * k + add), clampF(B(c) * k + add));
  }
  return out;
}

export function blur(src, sigma) {
  const { w, h, p } = src;
  const radius = Math.max(1, Math.ceil(sigma * 2.5));
  const kern = new Float32Array(2 * radius + 1);
  let sum = 0;
  for (let i = -radius; i <= radius; i++) { kern[i + radius] = Math.exp(-(i * i) / (2.0 * sigma * sigma)); sum += kern[i + radius]; }
  for (let i = 0; i < kern.length; i++) kern[i] /= sum;
  const tr = new Float32Array(w * h), tg = new Float32Array(w * h), tb = new Float32Array(w * h);
  for (let y = 0; y < h; y++) {
    const row = y * w;
    for (let x = 0; x < w; x++) {
      let r = 0, g = 0, b = 0;
      for (let k = -radius; k <= radius; k++) {
        const c = p[row + Math.min(w - 1, Math.max(0, x + k))], wt = kern[k + radius];
        r += R(c) * wt; g += G(c) * wt; b += B(c) * wt;
      }
      tr[row + x] = r; tg[row + x] = g; tb[row + x] = b;
    }
  }
  const out = px(w, h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    let r = 0, g = 0, b = 0;
    for (let k = -radius; k <= radius; k++) {
      const j = Math.min(h - 1, Math.max(0, y + k)) * w + x, wt = kern[k + radius];
      r += tr[j] * wt; g += tg[j] * wt; b += tb[j] * wt;
    }
    out.p[y * w + x] = pack(A(p[y * w + x]), clampF(r), clampF(g), clampF(b));
  }
  return out;
}

export function unsharp(src, sigma, amount, threshold) {
  const bl = blur(src, sigma);
  const out = px(src.w, src.h);
  for (let i = 0; i < src.p.length; i++) {
    const c = src.p[i];
    const d = luma(c) - luma(bl.p[i]);
    if (Math.abs(d) <= threshold) { out.p[i] = c; continue; }
    const add = round(d * amount);
    out.p[i] = pack(A(c), R(c) + add, G(c) + add, B(c) + add);
  }
  return out;
}

export function clarity(src, amount) {
  const sigma = Math.max(3, Math.max(src.w, src.h) / 120);
  const bl = blur(src, sigma);
  const out = px(src.w, src.h);
  for (let i = 0; i < src.p.length; i++) {
    const c = src.p[i], l = luma(c);
    const mid = 1 - Math.abs(l - 128) / 128;
    const add = round((l - luma(bl.p[i])) * amount * mid);
    out.p[i] = pack(A(c), R(c) + add, G(c) + add, B(c) + add);
  }
  return out;
}

export function vibrance(src, amount) {
  const out = px(src.w, src.h);
  for (let i = 0; i < src.p.length; i++) {
    const c = src.p[i], r = R(c), g = G(c), b = B(c);
    const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
    const sat = mx === 0 ? 0 : (mx - mn) / mx;
    const k = 1 + amount * (1 - sat);
    const l = luma(c);
    out.p[i] = pack(A(c), clampF(l + (r - l) * k), clampF(l + (g - l) * k), clampF(l + (b - l) * k));
  }
  return out;
}

function cubic(t) {
  const t2 = t * t, t3 = t2 * t;
  return [-0.5 * t3 + t2 - 0.5 * t, 1.5 * t3 - 2.5 * t2 + 1, -1.5 * t3 + 2 * t2 + 0.5 * t, 0.5 * t3 - 0.5 * t2];
}

export function upscale2x(src) {
  const { w, h, p } = src;
  const nw = w * 2, nh = h * 2;
  const t0 = new Float32Array(nw * h), t1 = new Float32Array(nw * h), t2 = new Float32Array(nw * h);
  for (let y = 0; y < h; y++) for (let x = 0; x < nw; x++) {
    const fx = (x + 0.5) / 2 - 0.5, ix = Math.floor(fx), wts = cubic(fx - ix);
    let r = 0, g = 0, b = 0;
    for (let k = -1; k <= 2; k++) {
      const c = p[y * w + Math.min(w - 1, Math.max(0, ix + k))], wt = wts[k + 1];
      r += R(c) * wt; g += G(c) * wt; b += B(c) * wt;
    }
    t0[y * nw + x] = r; t1[y * nw + x] = g; t2[y * nw + x] = b;
  }
  const out = px(nw, nh);
  for (let y = 0; y < nh; y++) {
    const fy = (y + 0.5) / 2 - 0.5, iy = Math.floor(fy), wts = cubic(fy - iy);
    const srcRow = Math.min(h - 1, Math.max(0, iy));
    for (let x = 0; x < nw; x++) {
      let r = 0, g = 0, b = 0;
      for (let k = -1; k <= 2; k++) {
        const j = Math.min(h - 1, Math.max(0, iy + k)) * nw + x, wt = wts[k + 1];
        r += t0[j] * wt; g += t1[j] * wt; b += t2[j] * wt;
      }
      out.p[y * nw + x] = pack(A(p[srcRow * w + Math.min(w - 1, x >> 1)]), clampF(r), clampF(g), clampF(b));
    }
  }
  return out;
}

// ------------------------------------------------------------------ Look (grades and editor sliders)

export function newLook() {
  return { exposure: 0, contrast: 0, highlights: 0, shadows: 0, saturation: 0, vibrance: 0, warmth: 0, tint: 0,
    fade: 0, vignette: 0, grain: 0, shadowTone: [0, 0, 0], highlightTone: [0, 0, 0], mono: false, protectSkin: true };
}

export function isIdentity(l) {
  return !l.exposure && !l.contrast && !l.highlights && !l.shadows && !l.saturation && !l.vibrance && !l.warmth && !l.tint
    && !l.fade && !l.vignette && !l.grain && !l.mono && l.shadowTone.every(v => !v) && l.highlightTone.every(v => !v);
}

const clamp01 = v => (v < 0 ? 0 : v > 1 ? 1 : v);
const smooth = (e0, e1, x) => { const t = clamp01((x - e0) / (e1 - e0)); return t * t * (3 - 2 * t); };

export function applyLook(look, src, strength) {
  if (strength <= 0.001 || isIdentity(look)) return src;
  const l = Object.assign(newLook(), look);
  const out = px(src.w, src.h);
  const expMul = Math.pow(2, l.exposure);
  const cx = src.w / 2, cy = src.h / 2, maxD2 = cx * cx + cy * cy;
  const c = [0, 0, 0];
  for (let y = 0; y < src.h; y++) for (let x = 0; x < src.w; x++) {
    const i = y * src.w + x, pv = src.p[i];
    const r0 = R(pv), g0 = G(pv), b0 = B(pv);
    const skin = l.protectSkin && isSkin(r0, g0, b0);
    const colorK = skin ? 0.45 : 1;
    c[0] = r0 / 255 * expMul; c[1] = g0 / 255 * expMul; c[2] = b0 / 255 * expMul;
    c[0] *= 1 + 0.12 * l.warmth * colorK;
    c[2] *= 1 - 0.12 * l.warmth * colorK;
    c[1] *= 1 - 0.08 * l.tint * colorK;
    let lum = 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2];
    const hw = smooth(0.45, 1, lum), sw = 1 - smooth(0, 0.55, lum);
    const d = 0.28 * (l.highlights * hw + l.shadows * sw);
    c[0] += d; c[1] += d; c[2] += d;
    if (l.contrast) for (let k = 0; k < 3; k++) c[k] = (c[k] - 0.5) * (1 + l.contrast) + 0.5;
    lum = 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2];
    const mx = Math.max(c[0], c[1], c[2]), mn = Math.min(c[0], c[1], c[2]);
    const sat = mx <= 0 ? 0 : (mx - mn) / mx;
    let satK = 1 + (l.mono ? -1 : l.saturation) + l.vibrance * (1 - sat) * colorK;
    if (l.mono) satK = 0;
    for (let k = 0; k < 3; k++) c[k] = lum + (c[k] - lum) * Math.max(0, satK);
    lum = clamp01(0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]);
    const sT = (1 - lum) * (1 - lum) * colorK, hT = lum * lum * colorK;
    for (let k = 0; k < 3; k++) c[k] += l.shadowTone[k] * sT + l.highlightTone[k] * hT;
    if (l.fade > 0) for (let k = 0; k < 3; k++) c[k] = l.fade + c[k] * (1 - l.fade * 0.9);
    if (l.vignette > 0) {
      const dx = x - cx, dy = y - cy;
      const v = 1 - l.vignette * 0.55 * Math.pow((dx * dx + dy * dy) / maxD2, 1.1);
      for (let k = 0; k < 3; k++) c[k] *= v;
    }
    if (l.grain > 0) {
      let hsh = Math.imul(x, 73856093) ^ Math.imul(y, 19349663);
      hsh ^= hsh >>> 13;
      hsh = Math.imul(hsh, 0x5bd1e995);
      hsh ^= hsh >>> 15;
      const nz = ((hsh & 0xffff) / 65535 - 0.5) * l.grain * 0.10;
      for (let k = 0; k < 3; k++) c[k] += nz;
    }
    let r = clampF(c[0] * 255), g = clampF(c[1] * 255), b = clampF(c[2] * 255);
    if (strength < 0.999) { r = round(r0 + strength * (r - r0)); g = round(g0 + strength * (g - g0)); b = round(b0 + strength * (b - b0)); }
    out.p[i] = pack(A(pv), r, g, b);
  }
  return out;
}
