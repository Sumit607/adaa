// Photo editor: enhance, colour grades, adjustments, Instagram crops, save and share.
import * as L from './logic.js';
import { S, h, toast, native, icon } from './ui.js';

const picker = () => document.getElementById('picker');
export function pickPhoto(shot) { S.pendingShot = shot; picker().click(); }

export function chipRow(values, current, anyLabel, set, labels) {
  const row = h('div', { class: 'row' });
  const chips = [];
  const add = (val, label) => {
    const c = h('button', { class: 'chip' + (val === current ? ' on' : ''), type: 'button', 'aria-pressed': String(val === current) }, label);
    c.addEventListener('click', () => {
      const off = val !== null && c.classList.contains('on');
      chips.forEach(x => { x.classList.remove('on'); x.setAttribute('aria-pressed', 'false'); });
      const pick = off ? null : val;
      const target = chips.find(x => x._val === pick);
      if (target) { target.classList.add('on'); target.setAttribute('aria-pressed', 'true'); }
      set(pick);
    });
    c._val = val; chips.push(c); row.append(c);
  };
  if (anyLabel) add(null, anyLabel);
  values.forEach((v, i) => add(v, labels ? labels[i] : cap(v)));
  return row;
}

// ------------------------------------------------------------------ Editor

let worker = null, seq = 0;
const waiting = new Map();
function work(msg, transfer) {
  if (!worker) {
    worker = new Worker('/js/worker.js', { type: 'module' });
    worker.onmessage = e => { const w = waiting.get(e.data.id); if (!w) return; waiting.delete(e.data.id); e.data.error ? w.reject(new Error(e.data.error)) : w.resolve(e.data.result); };
  }
  const id = ++seq;
  return new Promise((resolve, reject) => { waiting.set(id, { resolve, reject }); worker.postMessage({ ...msg, id }, transfer || []); });
}

async function imageToRGBA(src) {
  let bmp, w, hgt;
  if (src instanceof HTMLCanvasElement) { w = src.width; hgt = src.height; bmp = src; }
  else { bmp = await createImageBitmap(src, { imageOrientation: 'from-image' }); w = bmp.width; hgt = bmp.height; }
  const scale = Math.min(1, 2048 / Math.max(w, hgt));
  const cw = Math.max(1, Math.round(w * scale)), ch = Math.max(1, Math.round(hgt * scale));
  const c = document.createElement('canvas'); c.width = cw; c.height = ch;
  const ctx = c.getContext('2d');
  ctx.drawImage(bmp, 0, 0, cw, ch);
  return { w: cw, h: ch, rgba: ctx.getImageData(0, 0, cw, ch).data };
}

export function editorPage(app) {
  const shot = S.pendingShot;
  const source = S.pendingImage;
  S.pendingImage = null; S.pendingShot = null;
  const lib = S.lib;
  const params = { mode: null, enhanceStrength: 1, grade: null, gradeStrength: 0.8, adjust: {}, crop: 0 };
  let gradeId = null;
  if (shot) { const g = lib.grades.find(x => x.id === shot.grade); if (g) { params.grade = g.look; gradeId = g.id; } }
  const wrap = h('div', { class: 'editor' });
  const saveBtn = h('button', { class: 'btn', type: 'button' }, 'Save');
  const shareBtn = h('button', { class: 'btn primary', type: 'button' }, 'Share');
  wrap.append(h('div', { class: 'topbar' }, h('button', { class: 'iconbtn', type: 'button', 'aria-label': 'Back', onclick: () => history.back() }, icon('back')), h('h1', {}, 'Edit'), saveBtn, shareBtn));
  const canvas = h('canvas', { 'aria-label': 'photo - hold to compare with the original' });
  const spinner = h('div', { class: 'spinner' });
  const status = h('div', { class: 'status' }, 'Loading photo...');
  wrap.append(h('div', { class: 'stage' }, canvas, spinner, status));
  const tabNames = ['Enhance', 'Grade', 'Adjust', 'Crop'];
  const tabs = h('div', { class: 'tabs' });
  const panel = h('div', { class: 'panel' });
  wrap.append(tabs, panel);
  app.append(wrap);

  let info = null, after = null, before = null, gen = 0, dirty = true, lastBlob = null;
  const panels = [];
  tabNames.forEach((n, i) => tabs.append(h('button', { type: 'button', onclick: () => show(i) }, n)));
  function show(i) { [...tabs.children].forEach((b, k) => b.classList.toggle('on', k === i)); panels.forEach((p, k) => (p.hidden = k !== i)); }
  const paint = img => { canvas.width = img.w; canvas.height = img.h; canvas.getContext('2d').putImageData(new ImageData(img.rgba, img.w, img.h), 0, 0); };
  canvas.addEventListener('pointerdown', () => { if (before) { paint(before); status.textContent = 'Original'; } });
  const release = () => { if (after) { paint(after); status.textContent = 'Hold the photo to compare'; } };
  canvas.addEventListener('pointerup', release); canvas.addEventListener('pointerleave', release); canvas.addEventListener('pointercancel', release);

  async function render() {
    const my = ++gen;
    dirty = true;
    spinner.hidden = false;
    try {
      const r = await work({ op: 'render', params });
      if (my !== gen) return;
      after = r.after; before = r.before;
      paint(after);
      status.textContent = 'Hold the photo to compare';
    } catch (e) { status.textContent = 'Edit failed: ' + e.message; }
    if (my === gen) spinner.hidden = true;
  }

  async function exportBlob() {
    if (!dirty && lastBlob) return lastBlob;
    spinner.hidden = false; status.textContent = 'Saving full-quality photo...';
    const r = await work({ op: 'export', params });
    const c = document.createElement('canvas'); c.width = r.w; c.height = r.h;
    c.getContext('2d').putImageData(new ImageData(r.rgba, r.w, r.h), 0, 0);
    const blob = await new Promise(res => c.toBlob(res, 'image/jpeg', 0.95));
    spinner.hidden = true; status.textContent = `${r.w} x ${r.h} · ready`;
    dirty = false; lastBlob = blob;
    return blob;
  }
  const b64 = blob => new Promise(res => { const fr = new FileReader(); fr.onload = () => res(String(fr.result).split(',')[1]); fr.readAsDataURL(blob); });
  const fileName = () => `Adaa_${Date.now()}.jpg`;
  saveBtn.addEventListener('click', async () => {
    const blob = await exportBlob();
    if (native && native.saveImage) { toast(native.saveImage(await b64(blob), fileName())); return; }
    const a = h('a', { href: URL.createObjectURL(blob), download: fileName() });
    document.body.append(a); a.click(); a.remove();
    toast('Saved to your Downloads');
  });
  shareBtn.addEventListener('click', async () => {
    const blob = await exportBlob();
    if (native && native.shareImage) { native.shareImage(await b64(blob), fileName()); return; }
    const file = new File([blob], fileName(), { type: 'image/jpeg' });
    if (navigator.canShare && navigator.canShare({ files: [file] })) { try { await navigator.share({ files: [file], title: 'Adaa' }); } catch { /* cancelled */ } }
    else { toast('Sharing is not supported here - use Save instead'); }
  });

  // ---- panels
  function enhancePanel() {
    const p = h('div');
    p.append(h('div', { class: 'gold', style: 'padding:0 16px 10px;font-weight:700' }, '★ ' + info.reason));
    const modes = [[null, 'Off'], ...Object.entries(L_MODES).map(([k, v]) => [k, (k === info.mode ? '★ ' : '') + v.label])];
    const about = h('div', { class: 'note' }, 'Pick a mode to clean up and sharpen your photo.');
    p.append(chipRow(modes.map(m => m[0]).slice(1), params.mode, 'Off', v => {
      params.mode = v; about.textContent = v ? L_MODES[v].about : 'Pick a mode to clean up and sharpen your photo.'; render();
    }, modes.slice(1).map(m => m[1])));
    [...p.querySelectorAll('.chip')].forEach((c, i) => c.setAttribute('aria-label', 'enhance ' + (i === 0 ? 'off' : modes[i][1].replace('★ ', ''))));
    p.append(about);
    p.append(rangeRow('Strength', 100, v => { params.enhanceStrength = v / 100; if (params.mode) render(); }));
    p.append(h('div', { class: 'note' }, 'Runs on your phone - no upload. Cleans noise and sharpens without changing faces. HD Boost doubles photos under 1600 px when you save.'));
    return p;
  }
  function gradePanel() {
    const p = h('div');
    p.append(h('div', { class: 'gold', style: 'padding:0 16px 6px;font-weight:700' }, 'Adaa sees: ' + info.describe));
    p.append(h('div', { class: 'note' }, 'Suggested for this photo'));
    const sug = L.suggestGrades(lib.grades, info.stats, shot ? shot.places[0] : null, 5);
    const tilesA = h('div', { class: 'tiles' }), tilesB = h('div', { class: 'tiles' });
    const all = [];
    const tile = (g, caption) => {
      const t = h('button', { class: 'tile' + ((g ? g.id : null) === gradeId ? ' on' : ''), type: 'button', 'aria-label': 'grade ' + (g ? g.name : 'none') }, h('canvas', { width: 110, height: 84 }), h('b', {}, g ? g.name : 'None'), h('small', {}, caption));
      t._g = g; all.push(t);
      t.addEventListener('click', () => { gradeId = g ? g.id : null; params.grade = g ? g.look : null; all.forEach(x => x.classList.toggle('on', (x._g ? x._g.id : null) === gradeId)); render(); });
      return t;
    };
    sug.forEach(x => tilesA.append(tile(x.grade, x.reason)));
    tilesB.append(tile(null, 'No grade'));
    for (const pack of L.PACKS) lib.grades.filter(g => g.pack === pack).forEach(g => tilesB.append(tile(g, g.pack)));
    p.append(tilesA, h('div', { class: 'note', style: 'margin-top:8px' }, 'All grades'), tilesB);
    p.append(rangeRow('Strength', 80, v => { params.gradeStrength = v / 100; if (params.grade) render(); }));
    // thumbnails rendered in the worker
    work({ op: 'thumbs', looks: all.map(t => (t._g ? t._g.look : null)) }).then(th => th.forEach((img, i) => {
      const c = all[i].querySelector('canvas'); c.width = img.w; c.height = img.h; c.getContext('2d').putImageData(new ImageData(img.rgba, img.w, img.h), 0, 0);
    }));
    return p;
  }
  function adjustPanel() {
    const p = h('div');
    const defs = [['Exposure', 'exposure', 1], ['Contrast', 'contrast', 0.5], ['Highlights', 'highlights', 1], ['Shadows', 'shadows', 1], ['Saturation', 'saturation', 1],
      ['Warmth', 'warmth', 1], ['Tint', 'tint', 1], ['Fade', 'fade', 0.35, true], ['Vignette', 'vignette', 1, true], ['Grain', 'grain', 1, true]];
    const inputs = [];
    for (const [label, key, k, positive] of defs) {
      const val = h('span', {}, '0');
      const r = h('input', { type: 'range', min: -100, max: 100, value: 0, 'aria-label': label });
      r.addEventListener('input', () => { val.textContent = r.value; const v = r.value / 100; params.adjust[key] = (positive ? Math.max(0, v) : v) * k; });
      r.addEventListener('change', render);
      inputs.push(r);
      p.append(h('div', { class: 'adj' }, h('span', {}, label), r, val));
    }
    p.append(h('div', { class: 'pad', style: 'margin-top:8px' }, h('button', { class: 'btn', type: 'button', onclick: () => { inputs.forEach(r => { r.value = 0; r.nextSibling.textContent = '0'; }); params.adjust = {}; render(); } }, 'Reset adjustments')));
    return p;
  }
  function cropPanel() {
    const p = h('div');
    p.append(h('div', { class: 'note' }, 'Instagram sizes - the photo is cropped from the centre.'));
    const opts = [['Original', 0], ['4:5 Portrait post', 4 / 5], ['1:1 Square', 1], ['9:16 Story / Reel', 9 / 16], ['1.91:1 Landscape', 1.91]];
    const box = h('div', { class: 'crops' });
    const btns = opts.map(([label, r]) => {
      const b = h('button', { class: 'chip' + (r === params.crop ? ' on' : ''), type: 'button' }, label);
      b.addEventListener('click', () => { btns.forEach(x => x.classList.remove('on')); b.classList.add('on'); params.crop = r; render(); });
      return b;
    });
    box.append(...btns); p.append(box);
    return p;
  }
  function rangeRow(label, start, fn) {
    const r = h('input', { type: 'range', min: 0, max: 100, value: start, 'aria-label': label });
    r.addEventListener('change', () => fn(+r.value));
    return h('div', { class: 'adj', style: 'padding-top:10px' }, h('span', {}, label), r, h('span', {}, ''));
  }

  (async () => {
    try {
      let src = source;
      let sample = false;
      if (!src) { sample = true; src = await fetch('/img/sample.jpg').then(r => r.blob()); }
      const img = await imageToRGBA(src);
      info = await work({ op: 'load', w: img.w, h: img.h, rgba: img.rgba }, [img.rgba.buffer]);
      panels.push(enhancePanel(), gradePanel(), adjustPanel(), cropPanel());
      panel.append(...panels);
      show(0);
      await render();
      if (sample) toast('Sample photo (NASA, public domain). Tap + to edit your own.');
    } catch (e) {
      spinner.hidden = true; status.textContent = "Couldn't open this photo: " + e.message;
    }
  })();
}
const L_MODES = {
  NATURAL: { label: 'Natural', about: 'Light clean-up. Keeps the face exactly as it is.' },
  HD_BOOST: { label: 'HD Boost', about: 'Upscales small photos 2x and sharpens detail.' },
  NIGHT_FIX: { label: 'Night Fix', about: 'Lifts dark areas, removes noise and colour cast.' },
  OLD_PHOTO: { label: 'Old Photo', about: 'Removes dust and fading, restores contrast and colour.' },
};

