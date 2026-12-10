// Checks that the JavaScript engine reproduces the Java engine's outputs (golden files from Golden.java).
import fs from 'node:fs';
import * as E from '../js/engine.js';
import * as L from '../js/logic.js';
const dir = process.argv[2] || '/home/claude/golden/';
const lib = JSON.parse(fs.readFileSync(new URL('../data/library.json', import.meta.url)));
const gold = JSON.parse(fs.readFileSync(dir + 'golden.json'));
const read = n => { const b = fs.readFileSync(dir + n + '.bin'); const dv = new DataView(b.buffer, b.byteOffset, b.length);
  const w = dv.getInt32(0, true), h = dv.getInt32(4, true); const p = new Int32Array(w * h); for (let i = 0; i < p.length; i++) p[i] = dv.getInt32(8 + 4 * i, true); return E.px(w, h, p); };
let fails = 0, checks = 0, worst = 0;
const ok = (c, msg) => { checks++; if (!c) { fails++; console.log('FAIL ' + msg); } };
// pixels may differ by float rounding: at most 8/255, on under 0.5% of pixels
function cmp(a, b, name, tol = 8) {
  if (a.w !== b.w || a.h !== b.h) return ok(false, `${name} size ${a.w}x${a.h} vs ${b.w}x${b.h}`);
  let max = 0, off = 0;
  for (let i = 0; i < a.p.length; i++) {
    const x = a.p[i], y = b.p[i];
    const d = Math.max(Math.abs(E.R(x) - E.R(y)), Math.abs(E.G(x) - E.G(y)), Math.abs(E.B(x) - E.B(y)));
    if (d > max) max = d; if (d > 1) off++;
  }
  worst = Math.max(worst, max);
  ok(max <= tol && off / a.p.length < 0.005, `${name}: max diff ${max}, ${(100 * off / a.p.length).toFixed(3)}% pixels off by >1`);
}
const close = (a, b, eps) => Math.abs(a - b) <= eps;
for (const [n, g] of Object.entries(gold.inputs)) {
  const img = read('in_' + n);
  const s = E.stats(img);
  ok(close(E.estimateNoise(img), g.noise, 1e-3), `${n} noise ${E.estimateNoise(img)} vs ${g.noise}`);
  ok(E.suggestMode(s) === g.mode, `${n} mode ${E.suggestMode(s)} vs ${g.mode}`);
  ok(E.suggestReason(s) === g.reason, `${n} reason`);
  ok(E.describe(s) === g.describe, `${n} describe "${E.describe(s)}" vs "${g.describe}"`);
  for (const k of ['meanL', 'stdL', 'meanSat', 'skinFrac']) ok(close(s[k], g[k], 1e-4), `${n} ${k} ${s[k]} vs ${g[k]}`);
  ok(close(s.sharpness, g.sharpness, 0.01 * Math.max(1, g.sharpness)), `${n} sharpness ${s.sharpness} vs ${g.sharpness}`);
  const sg = L.suggestGrades(lib.grades, s, null, 5).map(x => x.grade.id + '|' + x.reason);
  ok(JSON.stringify(sg) === JSON.stringify(g.grades), `${n} grade suggestions ${sg} vs ${g.grades}`);
  const sw = L.suggestGrades(lib.grades, s, 'wedding', 5).map(x => x.grade.id);
  ok(JSON.stringify(sw) === JSON.stringify(g.gradesWedding), `${n} wedding suggestions`);
  for (const m of Object.keys(E.MODES)) cmp(E.enhance(img, m, 1, true), read(`enh_${n}_${m}`), `${n} enhance ${m}`);
  cmp(E.enhance(img, 'NATURAL', 0.5, true), read(`enh_${n}_NATURAL_half`), `${n} enhance NATURAL 50%`);
  for (const gr of lib.grades) cmp(E.applyLook(gr.look, img, 1), read(`look_${n}_${gr.id}`), `${n} grade ${gr.id}`);
  cmp(E.applyLook(lib.grades.find(x => x.id === 'teal_orange').look, img, 0.6), read(`look_${n}_teal_orange_06`), `${n} teal 60%`);
  cmp(E.cropToRatio(img, 0.8), read('crop_' + n), `${n} crop`, 0); // geometry must be exact
  cmp(E.shrink(img, 100), read('shrink_' + n), `${n} shrink`, 0);
}
for (const r of gold.rank) {
  const [subject, place, occasion, outfit, hour, search] = r.q;
  const got = L.rank(lib.shots, { subject, place, occasion, outfit, hour, search }).map(x => x.shot.id + '|' + x.reasons.join(' · '));
  ok(JSON.stringify(got) === JSON.stringify(r.ids), `rank ${JSON.stringify(r.q)}\n  js:   ${got.slice(0, 4)}\n  java: ${r.ids.slice(0, 4)}`);
}
for (const r of gold.inspire) {
  const got = L.inspiration(...r.in);
  ok(got.title === r.title, `inspire title ${got.title} vs ${r.title}`);
  ok(got.adaaPlace === r.adaa, `inspire adaa ${got.adaaPlace} vs ${r.adaa}`);
  ok(JSON.stringify(got.hashtags) === JSON.stringify(r.tags), `inspire tags ${got.hashtags} vs ${r.tags}`);
  const urls = got.searches.map(x => x.label + '|' + x.url);
  ok(JSON.stringify(urls) === JSON.stringify(r.urls), `inspire urls\n  js:   ${urls}\n  java: ${r.urls}`);
}
console.log(`${checks - fails}/${checks} parity checks passed (largest pixel difference ${worst}/255)`);
process.exit(fails ? 1 : 0);
