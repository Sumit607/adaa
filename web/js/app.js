// Adaa web app: Discover, Shot Cards with real photos, Find inspiration, guided camera, editor.
import * as L from './logic.js';
import { drawPose, poseCanvas } from './pose.js';

const app = document.getElementById('app');
const nav = document.getElementById('nav');
const picker = document.getElementById('picker');
const native = window.AdaaNative || null; // present inside the Adaa Android app

let lib = null, photos = {};
const state = { subject: null, place: null, occasion: null, outfit: null, search: '', trendingOnly: false };
let pendingImage = null;      // image waiting for the editor (Blob or HTMLCanvasElement)
let pendingShot = null;       // Shot Card the editor was opened from (sets the grade)
let cleanup = null;           // stops the camera etc. when leaving a screen

// ------------------------------------------------------------------ helpers

const h = (tag, attrs = {}, ...kids) => {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k === 'class') el.className = v;
    else if (k === 'html') el.innerHTML = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const kid of kids.flat()) if (kid != null && kid !== false) el.append(kid.nodeType ? kid : document.createTextNode(kid));
  return el;
};
const cap = s => (s ? s.charAt(0).toUpperCase() + s.slice(1) : '');
const store = {
  get(k, d) { try { const v = localStorage.getItem('adaa.' + k); return v == null ? d : JSON.parse(v); } catch { return d; } },
  set(k, v) { try { localStorage.setItem('adaa.' + k, JSON.stringify(v)); } catch { /* private mode */ } },
};
const saved = () => new Set(store.get('saved', []));
function toggleSaved(id) { const s = saved(); s.has(id) ? s.delete(id) : s.add(id); store.set('saved', [...s]); return s.has(id); }
let toastTimer;
function toast(msg) {
  const t = document.getElementById('toast');
  t.textContent = msg; t.hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => (t.hidden = true), 2600);
}
const utm = '?utm_source=adaa&utm_medium=referral';
function openExternal(url) {
  if (native && native.openExternal) native.openExternal(url);
  else window.open(url, '_blank', 'noopener');
}
function credit(p) {
  return h('span', { class: 'credit' }, 'Photo: ',
    h('a', { href: p.profile, target: '_blank', rel: 'noopener', onclick: e => { e.preventDefault(); openExternal(p.profile); } }, p.name),
    ' on ', h('a', { href: 'https://unsplash.com/' + utm, target: '_blank', rel: 'noopener', onclick: e => { e.preventDefault(); openExternal('https://unsplash.com/' + utm); } }, 'Unsplash'));
}

// ------------------------------------------------------------------ router

async function boot() {
  const [l, p] = await Promise.all([fetch('/data/library.json').then(r => r.json()), fetch('/data/photos.json').then(r => r.json()).catch(() => ({}))]);
  lib = l; photos = p;
  window.addEventListener('hashchange', route);
  document.getElementById('nav-edit').addEventListener('click', () => pickPhoto(null));
  picker.addEventListener('change', () => {
    const f = picker.files && picker.files[0];
    picker.value = '';
    if (f) { pendingImage = f; location.hash = '#/editor'; }
  });
  route();
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('/sw.js').catch(() => {});
}

function route() {
  if (cleanup) { try { cleanup(); } catch { /* ignore */ } cleanup = null; }
  const parts = location.hash.replace(/^#\/?/, '').split('/');
  const [page, arg] = parts;
  app.innerHTML = '';
  window.scrollTo(0, 0);
  nav.hidden = !(page === '' || page === 'saved');
  for (const a of nav.querySelectorAll('a')) a.classList.toggle('on', (a.dataset.tab === 'saved') === (page === 'saved'));
  if (page === 'shot') return shotPage(arg);
  if (page === 'inspire') return inspirePage(decodeURIComponent(arg || ''));
  if (page === 'camera') return cameraPage(arg);
  if (page === 'editor') return editorPage();
  if (page === 'place') { state.place = arg || null; history.replaceState(null, '', '#/'); }
  discoverPage(page === 'saved');
}

function pickPhoto(shot) { pendingShot = shot; picker.click(); }

// ------------------------------------------------------------------ Discover / Saved

function chipRow(values, current, anyLabel, set, labels) {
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

function discoverPage(savedOnly) {
  const page = h('div', { class: 'page' });
  const hour = new Date().getHours();
  const light = L.lightNow(hour);
  page.append(h('header', { class: 'head' },
    h('h1', {}, 'Adaa'),
    h('div', { class: 'muted' }, savedOnly ? 'Your saved ideas' : 'What should you shoot today?'),
    h('div', { class: 'gold', style: 'font-size:13px;margin-top:6px' }, light === 'golden' ? "It's golden hour - perfect light right now." : light === 'night' ? 'Night time - ideas that shine after dark come first.' : 'Daylight - ideas for bright, even light come first.')));
  const search = h('input', { class: 'input', type: 'search', placeholder: 'Search: saree temple, couple beach, group...', 'aria-label': 'Search ideas', value: state.search });
  search.addEventListener('input', () => { state.search = search.value; renderList(); });
  page.append(h('div', { class: 'pad', style: 'margin:8px 0' }, search));
  page.append(h('a', { class: 'banner', href: '#/inspire', 'aria-label': 'Find inspiration' }, h('b', {}, '✨  Find aesthetic photos & Reels'), h('span', {}, 'Search any place - beach, cafe, fort, jungle, Hampi, Goa - on Instagram, YouTube and Pinterest')));
  page.append(h('div', { class: 'label' }, "Who's in the photo?"));
  page.append(chipRow(['men', 'women', 'couple', 'friends', 'group'], state.subject, 'Everyone', v => { state.subject = v; renderList(); }, ['Men', 'Women', 'Couple', '2 friends', 'Group']));
  page.append(h('div', { class: 'label' }, 'Where are you?'));
  page.append(chipRow(lib.places, state.place, 'Anywhere', v => { state.place = v; renderList(); }));
  page.append(h('div', { class: 'label' }, 'Occasion'));
  page.append(chipRow(lib.occasions, state.occasion, 'Any', v => { state.occasion = v; renderList(); }));
  page.append(h('div', { class: 'label' }, 'Outfit'));
  page.append(chipRow(lib.outfits, state.outfit, 'Any', v => { state.outfit = v; renderList(); }));
  const trend = h('button', { class: 'chip' + (state.trendingOnly ? ' on' : ''), type: 'button' }, 'Trending only');
  trend.addEventListener('click', () => { state.trendingOnly = !state.trendingOnly; trend.classList.toggle('on', state.trendingOnly); renderList(); });
  page.append(h('div', { class: 'row', style: 'margin-top:12px' }, trend));
  const count = h('div', { class: 'count' });
  const list = h('div', { class: 'cards' });
  page.append(count, list);
  app.append(page);

  function renderList() {
    const sv = saved();
    const ranked = L.rank(lib.shots, { ...state, hour, saved: sv }).filter(r => !savedOnly || sv.has(r.shot.id));
    count.textContent = savedOnly ? (ranked.length ? `${ranked.length} saved ${ranked.length === 1 ? 'idea' : 'ideas'}` : 'No saved ideas yet - tap Save on any idea.')
      : ranked.length ? `${ranked.length} ideas, best match first` : 'No ideas match - try fewer filters.';
    list.replaceChildren(...ranked.map(r => card(r, sv)));
  }
  renderList();
}

function thumbFor(s, w, hgt) {
  const p = photos[s.id];
  if (!p) return poseCanvas(lib, s, w, hgt);
  const img = h('img', { src: p.thumb, alt: p.alt || s.title, loading: 'lazy', decoding: 'async', width: w, height: hgt });
  img.addEventListener('error', () => img.replaceWith(poseCanvas(lib, s, w, hgt))); // offline: show the pose drawing
  return img;
}

function card(r, sv) {
  const s = r.shot;
  const g = lib.grades.find(x => x.id === s.grade);
  const why = r.reasons.join(' · ');
  return h('a', { class: 'card', href: '#/shot/' + s.id, 'aria-label': 'idea ' + s.title },
    h('div', { class: 'thumb' }, thumbFor(s, 96, 128)),
    h('div', { style: 'flex:1;min-width:0' },
      h('h3', {}, s.title, sv.has(s.id) ? h('span', { class: 'heart' }, '♥') : null),
      h('p', { class: 'muted' }, `${L.subjectLabel(s.subject)} · ${cap(s.places.join(', '))}`),
      why ? h('p', { class: 'gold' }, cap(why)) : null,
      h('p', { class: 'tip' }, s.angle),
      g ? h('p', { class: 'muted', style: 'font-size:12px' }, 'Grade: ' + g.name) : null));
}

// ------------------------------------------------------------------ Shot Card

function shotPage(id) {
  const s = lib.shots.find(x => x.id === id);
  if (!s) { location.hash = '#/'; return; }
  const p = photos[s.id];
  const page = h('div', { class: 'page', style: 'padding-bottom:40px' });
  const hero = h('div', { class: 'hero' + (p ? '' : ' drawn') });
  if (p) {
    const big = h('img', { src: p.url, alt: p.alt || s.title, decoding: 'async' });
    big.addEventListener('error', () => { hero.classList.add('drawn'); big.replaceWith(poseCanvas(lib, s, hero.clientWidth || 360, 340)); });
    hero.append(big);
    const inset = h('div', { class: 'inset', 'aria-label': 'pose outline' });
    inset.append(poseCanvas(lib, s, 70, 96));
    hero.append(inset, credit(p));
  } else {
    requestAnimationFrame(() => hero.append(poseCanvas(lib, s, hero.clientWidth || 360, 340)));
  }
  hero.append(h('button', { class: 'back', type: 'button', 'aria-label': 'Back', onclick: () => history.length > 1 ? history.back() : (location.hash = '#/') }, '←'));
  if (s.trending) hero.append(h('span', { class: 'trend' }, 'Trending'));
  page.append(hero);
  const body = h('div', { class: 'body' });
  body.append(h('h2', {}, s.title));
  body.append(h('div', { class: 'muted', style: 'margin:4px 0 12px' }, `${L.subjectLabel(s.subject)} · ${cap(s.places.join(', '))}${s.occasions.length ? ' · ' + s.occasions.join(', ') : ''}`));
  const saveBtn = h('button', { class: 'btn', type: 'button' });
  const paint = () => { const on = saved().has(s.id); saveBtn.textContent = on ? '♥ Saved' : '♡ Save'; saveBtn.style.color = on ? 'var(--accent)' : ''; };
  paint();
  saveBtn.addEventListener('click', () => { toggleSaved(s.id); paint(); });
  body.append(h('div', { class: 'btn-row' }, h('a', { class: 'btn primary', href: '#/camera/' + s.id, style: 'flex:1.4' }, 'Try this shot'), h('div', { style: 'flex:1' }, saveBtn)));
  const section = (title, text) => { body.append(h('div', { class: 'caps' }, title)); if (text) body.append(h('div', {}, text)); };
  section('How to pose');
  s.steps.forEach((t, i) => body.append(h('div', { class: 'step' }, h('i', {}, String(i + 1)), h('div', {}, t))));
  section('Camera angle', s.angle);
  section('Framing', s.framing);
  section('Outfit', s.outfitTip);
  section('Light', s.lightTip);
  const g = lib.grades.find(x => x.id === s.grade);
  if (g) section('Colour grade: ' + g.name, g.about);
  section('Post it as', s.format);
  if (s.reel) section('Reel idea', s.reel);
  const more = h('a', { class: 'btn', href: '#/inspire/' + encodeURIComponent(s.places[0] || ''), style: 'margin-top:22px' }, `More ${s.places[0] || ''} photos & Reels on Instagram / YouTube`);
  const edit = h('button', { class: 'btn', type: 'button', style: 'margin-top:10px', onclick: () => pickPhoto(s) }, 'Edit a photo with this look');
  body.append(more, edit);
  page.append(body);
  app.append(page);
}

// ------------------------------------------------------------------ Find inspiration

function inspirePage(initial) {
  const page = h('div', { class: 'page', style: 'padding-bottom:40px' });
  page.append(h('div', { class: 'topbar' }, h('button', { class: 'back', type: 'button', 'aria-label': 'Back', onclick: () => (location.hash = '#/') }, '←'), h('h1', {}, 'Find inspiration')));
  page.append(h('div', { class: 'muted pad', style: 'padding:0 20px 10px;font-size:14px' }, 'Type any place. Adaa opens the best aesthetic photos and Reels for it on Instagram, YouTube and Pinterest.'));
  const where = h('input', { class: 'input', type: 'search', placeholder: 'e.g. Hampi, Goa beach, Coorg, Marine Drive', 'aria-label': 'place to search', enterkeyhint: 'search' });
  where.value = initial;
  where.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); where.blur(); search(); } });
  page.append(h('div', { class: 'pad' }, where));
  const recentRow = h('div', { class: 'row', style: 'margin-top:8px' });
  page.append(recentRow);
  let type = null, who = null, style = null;
  page.append(h('div', { class: 'label' }, 'Kind of place'), chipRow(L.PLACE_TYPES, null, null, v => (type = v)));
  page.append(h('div', { class: 'label' }, "Who's in it"), chipRow(L.WHO, null, null, v => (who = v)));
  page.append(h('div', { class: 'label' }, 'Style'), chipRow(L.STYLES, null, null, v => (style = v)));
  page.append(h('div', { class: 'pad', style: 'margin-top:20px' }, h('button', { class: 'btn primary', type: 'button', onclick: search }, 'Find photos & reels')));
  const results = h('div', { class: 'pad', id: 'results' });
  page.append(results);
  app.append(page);

  function showRecent() {
    recentRow.replaceChildren(...store.get('recent', []).map(r => h('button', { class: 'chip', type: 'button', onclick: () => { where.value = r; search(); } }, '↺ ' + r)));
  }
  function search() {
    const w = where.value.trim();
    if (!w && !type) { toast('Type a place or pick a kind of place'); return; }
    if (w) { const rec = store.get('recent', []).filter(x => x !== w); rec.unshift(w); store.set('recent', rec.slice(0, 6)); showRecent(); }
    const r = L.inspiration(w, type, who, style);
    const colors = { Instagram: '#E1306C', YouTube: '#FF0033', Pinterest: '#E60023' };
    results.replaceChildren(
      h('h2', { style: 'font-size:18px;margin:24px 0 10px' }, 'Inspiration for ' + r.title),
      ...r.searches.map(s => h('a', { class: 'result', href: s.url, target: '_blank', rel: 'noopener', 'aria-label': 'open ' + s.label,
        onclick: e => { e.preventDefault(); openExternal(s.url); } },
        h('span', { class: 'badge', style: 'background:' + colors[s.app] }, s.app === 'Instagram' ? 'IG' : s.app === 'YouTube' ? '▶' : 'P'),
        h('span', { style: 'min-width:0' }, h('b', {}, s.label), h('small', {}, s.query)), h('span', { class: 'go' }, '↗'))),
      h('div', { class: 'caps' }, 'Hashtags to explore and use'),
      h('div', { class: 'tags' }, r.hashtags.join(' ')),
      h('button', { class: 'btn', type: 'button', style: 'margin-top:10px', onclick: async () => {
        try { await navigator.clipboard.writeText(r.hashtags.join(' ')); toast('Hashtags copied'); } catch { toast('Press and hold the hashtags to copy them'); }
      } }, 'Copy hashtags'),
      r.adaaPlace ? h('a', { class: 'btn primary', href: '#/place/' + r.adaaPlace, style: 'margin-top:10px' }, `Pose ideas in Adaa for a ${r.adaaPlace}`) : null,
      h('p', { class: 'muted', style: 'font-size:12px;margin-top:14px' }, "Results open in the Instagram, YouTube or Pinterest app (or your browser). Adaa doesn't copy anyone's posts."));
    results.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
  showRecent();
  if (initial) search();
}

// ------------------------------------------------------------------ Guided camera

function cameraPage(id) {
  const s = lib.shots.find(x => x.id === id) || null;
  const p = s && photos[s.id];
  const wrap = h('div', { class: 'cam' });
  const video = h('video', { playsinline: true, muted: true, autoplay: true });
  const overlay = h('canvas', { class: 'overlay', 'aria-label': 'pose outline' });
  const flash = h('div', { class: 'flash' });
  const msg = h('div', { class: 'msg' });
  const count = h('div', { class: 'count' });
  wrap.append(video, overlay, flash);
  const top = h('div', { class: 'top' },
    h('div', { class: 'row1' }, h('button', { type: 'button', 'aria-label': 'Back', style: 'font-size:22px;color:#fff', onclick: () => history.back() }, '←'), s ? s.title : 'Camera'),
    s ? h('p', {}, s.angle, h('br'), 'Drag the outline to move it. Line yourself up, then shoot.') : null);
  wrap.append(top);
  if (p) {
    const refImg = h('img', { src: p.thumb, alt: '' });
    const ref = h('button', { class: 'ref', type: 'button', 'aria-label': 'reference photo' }, refImg);
    refImg.addEventListener('error', () => ref.remove());
    ref.addEventListener('click', () => ref.classList.toggle('big'));
    wrap.append(ref);
  }
  wrap.append(msg, count);
  let opacity = 0.75, scale = 1, ox = 0, oy = 0, facing = 'environment', timer = 0, stream = null, busy = false;
  const bottom = h('div', { class: 'bottom' });
  const slider = (label, val, fn) => { const r = h('input', { type: 'range', min: 0, max: 100, value: val, 'aria-label': label }); r.addEventListener('input', () => fn(+r.value)); return h('div', { class: 'slider' }, h('span', {}, label), r); };
  if (s) {
    bottom.append(slider('Outline', 75, v => { opacity = v / 100; draw(); }));
    bottom.append(slider('Size', 50, v => { scale = 0.5 + v / 100; draw(); }));
  }
  const timerBtn = h('button', { class: 'btn', type: 'button', 'aria-label': 'Timer' }, 'Timer off');
  timerBtn.addEventListener('click', () => { timer = timer === 0 ? 3 : timer === 3 ? 10 : 0; timerBtn.textContent = timer ? `Timer ${timer}s` : 'Timer off'; });
  const flip = h('button', { class: 'btn', type: 'button', 'aria-label': 'Switch camera' }, 'Flip');
  flip.addEventListener('click', () => { facing = facing === 'environment' ? 'user' : 'environment'; start(); });
  const shutter = h('button', { class: 'shutter', type: 'button', 'aria-label': 'Shutter' });
  shutter.addEventListener('click', shoot);
  bottom.append(h('div', { class: 'controls' }, flip, shutter, timerBtn));
  wrap.append(bottom);
  app.append(wrap);

  function draw() {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = overlay.clientWidth, hh = overlay.clientHeight;
    if (!w) return;
    overlay.width = w * dpr; overlay.height = hh * dpr;
    const ctx = overlay.getContext('2d');
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (s) drawPose(ctx, lib, s, w, hh, { overlay: true, opacity, scale, offsetX: ox, offsetY: oy });
    else ctx.clearRect(0, 0, w, hh);
  }
  let drag = null;
  overlay.addEventListener('pointerdown', e => { drag = { x: e.clientX, y: e.clientY }; overlay.setPointerCapture(e.pointerId); });
  overlay.addEventListener('pointermove', e => { if (!drag) return; ox += e.clientX - drag.x; oy += e.clientY - drag.y; drag = { x: e.clientX, y: e.clientY }; draw(); });
  overlay.addEventListener('pointerup', () => (drag = null));
  window.addEventListener('resize', draw);
  // volume keys (sent by the Adaa Android app) and Enter/space take the photo
  const onKey = e => { if (e.key === 'AudioVolumeDown' || e.key === 'AudioVolumeUp' || e.key === ' ' || e.key === 'Enter') { e.preventDefault(); shoot(); } };
  window.addEventListener('keydown', onKey);
  window.addEventListener('adaa-shutter', shoot);

  async function start() {
    stop();
    msg.textContent = '';
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) { fallback('This browser cannot open the camera.'); return; }
    try {
      stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: facing, width: { ideal: 1920 }, height: { ideal: 1440 } }, audio: false });
      video.srcObject = stream;
      video.classList.toggle('mirror', facing === 'user');
      await video.play().catch(() => {});
    } catch (err) {
      fallback(err && err.name === 'NotAllowedError' ? 'Adaa needs the camera to show the pose guide live.' : "Couldn't open the camera.");
    }
  }
  function stop() { if (stream) stream.getTracks().forEach(t => t.stop()); stream = null; }
  function fallback(why) {
    msg.replaceChildren(why, h('br'), h('br'), h('button', { class: 'btn primary', type: 'button', onclick: () => { picker.setAttribute('capture', 'environment'); pendingShot = s; picker.click(); picker.removeAttribute('capture'); } }, "Use the phone's camera app"));
  }
  function shoot() {
    if (busy || !stream || !video.videoWidth) return;
    if (timer) {
      busy = true;
      let n = timer;
      count.textContent = n;
      const iv = setInterval(() => { n--; if (n > 0) count.textContent = n; else { clearInterval(iv); count.textContent = ''; busy = false; capture(); } }, 1000);
      cleanupTimers.push(() => clearInterval(iv));
      return;
    }
    capture();
  }
  function capture() {
    const c = document.createElement('canvas');
    c.width = video.videoWidth; c.height = video.videoHeight;
    const ctx = c.getContext('2d');
    if (facing === 'user') { ctx.translate(c.width, 0); ctx.scale(-1, 1); }
    ctx.drawImage(video, 0, 0);
    flash.style.opacity = '0.8'; setTimeout(() => (flash.style.opacity = '0'), 120);
    pendingImage = c; pendingShot = s;
    setTimeout(() => (location.hash = '#/editor'), 180);
  }
  const cleanupTimers = [];
  cleanup = () => { stop(); cleanupTimers.forEach(f => f()); window.removeEventListener('resize', draw); window.removeEventListener('keydown', onKey); window.removeEventListener('adaa-shutter', shoot); };
  requestAnimationFrame(draw);
  start();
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

function editorPage() {
  const shot = pendingShot;
  const source = pendingImage;
  pendingImage = null; pendingShot = null;
  const params = { mode: null, enhanceStrength: 1, grade: null, gradeStrength: 0.8, adjust: {}, crop: 0 };
  let gradeId = null;
  if (shot) { const g = lib.grades.find(x => x.id === shot.grade); if (g) { params.grade = g.look; gradeId = g.id; } }
  const wrap = h('div', { class: 'editor' });
  const saveBtn = h('button', { class: 'btn', type: 'button' }, 'Save');
  const shareBtn = h('button', { class: 'btn primary', type: 'button' }, 'Share');
  wrap.append(h('div', { class: 'topbar' }, h('button', { class: 'back', type: 'button', 'aria-label': 'Back', onclick: () => history.back() }, '←'), h('h1', {}, 'Edit'), saveBtn, shareBtn));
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
      if (sample) toast('Sample photo (NASA, public domain). Use "+ Edit a photo" to pick your own.');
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

boot().catch(e => { app.textContent = 'Adaa could not start: ' + e.message; });
