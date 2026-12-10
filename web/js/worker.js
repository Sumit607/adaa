// Background worker: all photo processing runs here so the screen never freezes.
import * as E from './engine.js';

let original = null, small = null, cache = {};
const WORK_SIDE = 2048, PREVIEW_SIDE = 1080;

function fit(img, maxSide) { return Math.max(img.w, img.h) > maxSide ? E.shrink(img, maxSide) : img; }

/** The full edit recipe (same order as the Android editor). */
function pipeline(src, enhanced, p, forExport) {
  let x = src;
  if (p.mode) {
    const e = enhanced || E.enhance(src, p.mode, 1, forExport);
    const base = e.w === src.w ? src : E.upscale2x(src);
    x = E.mix(base, e, p.enhanceStrength);
  }
  if (p.grade) x = E.applyLook(p.grade, x, p.gradeStrength);
  x = E.applyLook(Object.assign(E.newLook(), p.adjust, { protectSkin: false }), x, 1);
  if (p.crop > 0) x = E.cropToRatio(x, p.crop);
  return x;
}

function out(img) {
  const rgba = E.toRGBA(img);
  return { w: img.w, h: img.h, rgba };
}

self.onmessage = e => {
  const { id, op } = e.data;
  try {
    let result, transfer = [];
    if (op === 'load') {
      const { w, h, rgba } = e.data;
      const full = E.fromRGBA(rgba, w, h);
      original = fit(full, WORK_SIDE);
      small = fit(original, PREVIEW_SIDE);
      cache = {};
      const s = E.stats(original);
      result = { stats: s, describe: E.describe(s), mode: E.suggestMode(s), reason: E.suggestReason(s), w: original.w, h: original.h };
    } else if (op === 'thumbs') {
      const t = E.shrink(small, 220);
      result = e.data.looks.map(l => (l ? out(E.applyLook(l, t, 1)) : out(t)));
      transfer = result.map(r => r.rgba.buffer);
    } else if (op === 'render') {
      const p = e.data.params;
      let enh = null;
      if (p.mode) { enh = cache[p.mode] || (cache[p.mode] = E.enhance(small, p.mode, 1, false)); }
      const img = pipeline(small, enh, p, false);
      const before = p.crop > 0 ? E.cropToRatio(small, p.crop) : small;
      result = { after: out(img), before: out(before) };
      transfer = [result.after.rgba.buffer, result.before.rgba.buffer];
    } else if (op === 'export') {
      result = out(pipeline(original, null, e.data.params, true));
      transfer = [result.rgba.buffer];
    } else throw new Error('unknown op ' + op);
    self.postMessage({ id, result }, transfer);
  } catch (err) {
    self.postMessage({ id, error: String(err && err.message || err) });
  }
};
