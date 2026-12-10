// Adaa: search any place, monument or event and get trending reels and real photo ideas for it,
// copy a shot with the guided camera, then edit, enhance and grade it.
import * as L from './logic.js';
import { poseCanvas } from './pose.js';
import { S, h, cap, store, toast, openExternal, credit, trackUse, icon, native, myntra } from './ui.js';
import { cameraPage } from './camera.js';
import { editorPage, pickPhoto } from './editor.js';

const app = document.getElementById('app');
const nav = document.getElementById('nav');

// ------------------------------------------------------------------ who the ideas are for

const WHO = [
  { id: 'man', label: 'Men', long: 'Me (man)', subject: ['men'], tags: ['menstyle', 'mensfashion', 'menswear'] },
  { id: 'woman', label: 'Women', long: 'Me (woman)', subject: ['women'], tags: ['girlsstyle', 'womensfashion', 'ootd'] },
  { id: 'couple', label: 'Couples', long: 'Couple', subject: ['couple'], tags: ['couplegoals', 'couplephotography'] },
  { id: 'friends', label: 'Friends', long: 'Friends / group', subject: ['friends', 'group'], tags: ['squad', 'friendsforever'] },
];
const me = () => WHO.find(w => w.id === store.get('who', 'man')) || WHO[0];

// ------------------------------------------------------------------ live data (Vercel API) with offline fallback

const cache = new Map();
const photoById = new Map(JSON.parse(sessionStorage.getItem('adaa.photos') || '[]'));
function remember(list) {
  list.forEach(p => photoById.set(p.id, p));
  try { sessionStorage.setItem('adaa.photos', JSON.stringify([...photoById].slice(-400))); } catch { /* full */ }
}
const norm = q => String(q || '').toLowerCase().replace(/\s+/g, ' ').trim();

async function getJSON(url) {
  if (cache.has(url)) return cache.get(url);
  const p = fetch(url).then(async r => { const d = await r.json().catch(() => ({})); if (!r.ok) throw Object.assign(new Error(d.error || r.status), { code: d.error }); return d; });
  cache.set(url, p);
  p.catch(() => cache.delete(url));
  return p;
}

async function searchPhotos(q, page = 1, whoId = me().id) {
  try {
    const d = await getJSON(`/api/photos?q=${encodeURIComponent(norm(q))}&who=${whoId}&page=${page}`);
    remember(d.photos);
    return { photos: d.photos, more: d.more, live: true };
  } catch (e) {
    return { photos: page === 1 ? libraryPhotos(q) : [], more: false, live: false, error: e.code || 'offline' };
  }
}
async function searchReels(q, whoId = me().id) {
  try { return (await getJSON(`/api/reels?q=${encodeURIComponent(norm(q))}&who=${whoId}`)).reels || []; } catch { return null; }
}

// photos from the built-in idea library, used when live search isn't available
function libraryPhotos(q) {
  const words = norm(q).split(' ').filter(w => w.length > 2);
  const subj = me().subject;
  const scored = S.lib.shots.map(s => {
    const p = S.photos[s.id]; if (!p) return null;
    const text = [s.title, ...s.places, ...s.occasions, s.outfitTip, p.alt].join(' ').toLowerCase();
    const hit = words.filter(w => text.includes(w)).length;
    if (!subj.includes(s.subject)) return null; // only ideas for who you picked
    return { s, p, score: hit * 3 + (s.trending ? 1 : 0) };
  }).filter(Boolean).sort((a, b) => b.score - a.score);
  const list = scored.map(({ s, p }) => ({ id: 'lib-' + s.id, w: 3, h: 4, color: '#26262f', alt: p.alt || s.title, thumb: p.thumb, url: p.url, name: p.name, profile: p.profile, page: p.page, dl: p.download_location, shot: s.id }));
  remember(list);
  return list;
}

// ------------------------------------------------------------------ boot and router

async function boot() {
  const [l, p, t] = await Promise.all([
    fetch('/data/library.json').then(r => r.json()),
    fetch('/data/photos.json').then(r => r.json()).catch(() => ({})),
    fetch('/data/trends.json').then(r => r.json()).catch(() => ({ trends: [], places: [], events: [] })),
  ]);
  S.lib = l; S.photos = p; S.trends = t;
  window.addEventListener('hashchange', route);
  document.getElementById('nav-edit').addEventListener('click', () => pickPhoto(null));
  const picker = document.getElementById('picker');
  picker.addEventListener('change', () => {
    const f = picker.files && picker.files[0];
    picker.value = '';
    if (f) { S.pendingImage = f; location.hash = '#/editor'; }
  });
  route();
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('/sw.js').catch(() => {});
}

function route() {
  if (S.cleanup) { try { S.cleanup(); } catch { /* ignore */ } S.cleanup = null; }
  closeSheet();
  const raw = location.hash.replace(/^#\/?/, '');
  const [page, ...rest] = raw.split('/');
  const arg = decodeURIComponent(rest.join('/') || '');
  app.innerHTML = '';
  window.scrollTo(0, 0);
  const tab = page === '' ? 'home' : page === 's' ? 'home' : page;
  nav.hidden = !['', 's', 'poses', 'saved'].includes(page);
  for (const a of nav.querySelectorAll('[data-tab]')) a.classList.toggle('on', a.dataset.tab === tab);
  if (page === 's') return searchPage(arg);
  if (page === 'photo') return photoPage(arg);
  if (page === 'shot') return shotPage(arg);
  if (page === 'poses') return posesPage();
  if (page === 'saved') return savedPage();
  if (page === 'camera') return cameraPage(app, arg);
  if (page === 'editor') return editorPage(app);
  if (page === 'inspire' || page === 'place') { location.replace('#/s/' + encodeURIComponent(arg || 'aesthetic')); return; }
  homePage();
}

// ------------------------------------------------------------------ shared pieces

function searchBar(value = '', autofocus = false) {
  const input = h('input', { class: 'search-input', type: 'search', placeholder: 'Search a place, monument or event', 'aria-label': 'Search', enterkeyhint: 'search', value });
  input.addEventListener('keydown', e => {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    const q = input.value.trim();
    if (!q) return;
    input.blur();
    const rec = store.get('recent', []).filter(x => norm(x) !== norm(q)); rec.unshift(q); store.set('recent', rec.slice(0, 8));
    location.hash = '#/s/' + encodeURIComponent(q);
  });
  if (autofocus) setTimeout(() => input.focus(), 50);
  return h('label', { class: 'search' }, icon('search'), input);
}

function whoPill() {
  const w = me();
  return h('button', { class: 'pill', type: 'button', 'aria-label': 'Ideas for ' + w.label + ' - change', onclick: openWhoSheet }, icon('user', 'ic sm'), w.label, h('span', { class: 'caret' }, '▾'));
}

let sheetEl = null;
function closeSheet() { if (sheetEl) { sheetEl.remove(); sheetEl = null; } }
function sheet(title, body) {
  closeSheet();
  sheetEl = h('div', { class: 'sheet-wrap', onclick: e => { if (e.target === sheetEl) closeSheet(); } },
    h('div', { class: 'sheet', role: 'dialog', 'aria-label': title }, h('div', { class: 'grab' }), h('h2', {}, title), body));
  document.body.append(sheetEl);
}
function openWhoSheet() {
  const cur = me().id;
  sheet('Show ideas for', h('div', { class: 'opts' }, WHO.map(w => h('button', { class: 'opt' + (w.id === cur ? ' on' : ''), type: 'button', onclick: () => { store.set('who', w.id); closeSheet(); route(); } },
    h('b', {}, w.long), w.id === cur ? h('span', { class: 'tick' }, '✓') : null))));
}

function sectionHead(title, sub) {
  return h('div', { class: 'sec' }, h('h2', {}, title), sub ? h('span', {}, sub) : null);
}

function chips(list, onPick, cls = 'chip') {
  return h('div', { class: 'row' }, list.map(x => h('button', { class: cls, type: 'button', onclick: () => onPick(x) }, typeof x === 'string' ? x : x.label)));
}

const fmtViews = n => n >= 1e7 ? Math.round(n / 1e6) + 'M' : n >= 1e6 ? (n / 1e6).toFixed(1).replace('.0', '') + 'M' : n >= 1e3 ? Math.round(n / 1e3) + 'K' : String(n);

// ---- reels row (YouTube Shorts, played inside the app)
function reelsRow(q, label) {
  const box = h('section', { class: 'reels-sec' });
  const row = h('div', { class: 'reels' }, [0, 1, 2, 3].map(() => h('div', { class: 'reel skel' })));
  box.append(sectionHead(label || 'Trending reels', 'most viewed this year'), row);
  searchReels(q).then(list => {
    if (list === null || !list.length) {
      row.replaceWith(h('div', { class: 'empty-row' },
        h('span', {}, list === null ? 'Reels are not available right now.' : 'No reels found for this search.'),
        h('button', { class: 'linkbtn', type: 'button', onclick: () => openExternal(L.youtube(`${q} photo poses ${me().id === 'man' ? 'for boys' : ''} shorts`)) }, 'Search on YouTube ', icon('ext', 'ic xs'))));
      return;
    }
    row.replaceChildren(...list.map((r, i) => h('button', { class: 'reel', type: 'button', 'aria-label': 'play reel ' + r.title, onclick: () => playReel(list, i) },
      h('img', { src: r.thumb, alt: '', loading: 'lazy', decoding: 'async' }),
      h('span', { class: 'views' }, icon('play', 'ic xs'), fmtViews(r.views)),
      h('span', { class: 'rt' }, r.title))));
  });
  return box;
}

function playReel(list, i) {
  closeSheet();
  const r = list[i];
  const frame = h('iframe', {
    src: `https://www.youtube.com/embed/${r.id}?autoplay=1&playsinline=1&rel=0&modestbranding=1`,
    allow: 'autoplay; encrypted-media; picture-in-picture; fullscreen', allowfullscreen: true,
    referrerpolicy: 'strict-origin-when-cross-origin', title: r.title,
  });
  const go = d => { const j = i + d; if (j >= 0 && j < list.length) playReel(list, j); };
  sheetEl = h('div', { class: 'player', role: 'dialog', 'aria-label': 'Reel player' },
    h('div', { class: 'player-top' },
      h('button', { class: 'iconbtn dark', type: 'button', 'aria-label': 'Close', onclick: closeSheet }, icon('close')),
      h('span', {}, `${i + 1} / ${list.length}`)),
    h('div', { class: 'frame' }, frame),
    h('div', { class: 'player-info' },
      h('b', {}, r.title),
      h('span', { class: 'muted' }, `${r.channel} · ${fmtViews(r.views)} views`),
      h('div', { class: 'player-btns' },
        h('button', { class: 'btn ghost sm', type: 'button', disabled: i === 0 ? true : null, onclick: () => go(-1) }, 'Previous'),
        h('button', { class: 'btn ghost sm', type: 'button', onclick: () => openExternal('https://www.youtube.com/shorts/' + r.id) }, 'YouTube ', icon('ext', 'ic xs')),
        h('button', { class: 'btn primary sm', type: 'button', disabled: i === list.length - 1 ? true : null, onclick: () => go(1) }, 'Next'))));
  document.body.append(sheetEl);
}

// ---- masonry photo grid with "load more"
function photoGrid(q, opts = {}) {
  const box = h('section', { class: 'grid-sec' });
  const cols = [h('div', { class: 'col' }), h('div', { class: 'col' })];
  const heights = [0, 0];
  const grid = h('div', { class: 'masonry' }, cols);
  const status = h('div', { class: 'grid-status' }, h('div', { class: 'spin' }));
  if (opts.title !== false) box.append(sectionHead(opts.title || 'Photo ideas', opts.sub));
  box.append(grid, status);
  const queries = Array.isArray(q) ? q : [q];
  let page = 1, more = true, loading = false, shown = new Set();
  const add = p => {
    if (shown.has(p.id)) return;
    shown.add(p.id);
    const ratio = p.h && p.w ? p.h / p.w : 1.33;
    const c = heights[0] <= heights[1] ? 0 : 1;
    heights[c] += Math.min(Math.max(ratio, 0.75), 1.8);
    const img = h('img', { src: p.thumb, alt: p.alt || 'photo idea', loading: 'lazy', decoding: 'async' });
    const tile = h('a', { class: 'ptile', href: '#/photo/' + encodeURIComponent(p.id), style: `background:${p.color};aspect-ratio:${1 / Math.min(Math.max(ratio, 0.75), 1.8)}`, 'aria-label': 'photo idea: ' + (p.alt || '') },
      img, isSavedPhoto(p.id) ? h('span', { class: 'saved-dot' }, icon('heartFill', 'ic xs')) : null);
    img.addEventListener('error', () => tile.remove());
    tile.addEventListener('click', () => sessionStorage.setItem('adaa.ctx', JSON.stringify({ q: queries[0], ids: [...shown] })));
    cols[c].append(tile);
  };
  async function load() {
    if (loading || !more) return;
    loading = true;
    const results = await Promise.all(queries.map(x => searchPhotos(x, page)));
    // interleave several searches so the feed mixes them
    const lists = results.map(r => r.photos);
    for (let k = 0; k < Math.max(0, ...lists.map(l => l.length)); k++) lists.forEach(l => l[k] && add(l[k]));
    more = results.some(r => r.more);
    page++;
    loading = false;
    if (!shown.size) status.replaceChildren(h('p', { class: 'muted' }, 'No photos found. Try a simpler search, like "Goa beach" or "Taj Mahal".'));
    else if (!more) status.replaceChildren(results.some(r => !r.live) ? h('p', { class: 'muted small' }, 'Showing saved ideas - live photos will appear when you are online.') : h('p', { class: 'muted small' }, "That's everything for this search."));
  }
  const io = 'IntersectionObserver' in window ? new IntersectionObserver(es => es.some(e => e.isIntersecting) && load(), { rootMargin: '800px' }) : null;
  load().then(() => io && io.observe(status));
  const prev = S.cleanup;
  S.cleanup = () => { if (io) io.disconnect(); if (prev) prev(); };
  return box;
}

// ---- Instagram (hashtag links open the Instagram app)
function instagramRow(q, extra = []) {
  const base = L.tag(q);
  const tags = new Set(extra);
  if (base) [base, base + 'photography', base + 'diaries', base + 'vibes'].forEach(t => tags.add(t));
  me().tags.forEach(t => tags.add(t));
  return h('section', {}, sectionHead('On Instagram', 'opens the Instagram app'),
    h('div', { class: 'row' }, [...tags].slice(0, 7).map(t => h('button', { class: 'chip ig', type: 'button', onclick: () => openExternal(L.instagramTag(t)) }, icon('ig', 'ic xs'), '#' + t))));
}

// ------------------------------------------------------------------ AI model looks and shopping

const slug = q => norm(q).replace(/&/g, ' ').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');
function topicFor(q) {
  const T = S.trends, looks = T.looks || {};
  const t = trendFor(q);
  if (t && t.ai) return t.ai;
  const sq = slug(q);
  if (looks[sq]) return sq;
  return Object.keys(looks).find(k => sq.includes(k) || k.includes(sq) && sq.length > 3) || null;
}
function shopQuery(q) {
  const topic = topicFor(q);
  const gender = me().id === 'woman' ? 'woman' : 'man';
  const look = topic && S.trends.looks[topic];
  return look ? look[gender] : `${gender === 'woman' ? 'women' : 'men'} ${norm(q)} outfit`;
}
function shopButton(q, cls = 'btn ghost') {
  const sq = shopQuery(q);
  return h('button', { class: cls, type: 'button', 'aria-label': 'Shop this look on Myntra', onclick: () => openExternal(myntra(sq)) }, icon('bag', 'ic sm'), 'See the look on Myntra');
}

function aiRow(q, sub) {
  const topic = topicFor(q);
  if (!topic) return null;
  const who = me().id;
  const box = h('section', { class: 'ai-sec' });
  const row = h('div', { class: 'reels' });
  box.append(sectionHead('Model looks', sub || 'AI pose references'), row);
  let alive = 4;
  for (let v = 0; v < 4; v++) {
    const p = { id: `ai-${topic}-${who}-${v}`, w: 1024, h: 1536, color: '#1d1d26', alt: `Model look ${v + 1}: ${cap(q)}`, url: `/api/ai?t=${topic}&who=${who}&v=${v}`, source: 'ai' };
    p.thumb = p.url;
    remember([p]);
    const img = h('img', { src: p.url, alt: p.alt, decoding: 'async' });
    const tile = h('a', { class: 'reel ai skel', href: '#/photo/' + encodeURIComponent(p.id), 'aria-label': 'model look ' + (v + 1),
      onclick: () => sessionStorage.setItem('adaa.ctx', JSON.stringify({ q, ids: [] })) },
      img, h('span', { class: 'views' }, icon('sparkle', 'ic xs'), 'AI'));
    img.addEventListener('load', () => tile.classList.remove('skel'));
    img.addEventListener('error', () => { tile.remove(); if (--alive === 0) box.remove(); });
    row.append(tile);
  }
  return box;
}

// ------------------------------------------------------------------ Home

function homePage() {
  const page = h('div', { class: 'page' });
  const w = me();
  page.append(h('header', { class: 'topbar home' }, h('div', { class: 'logo' }, 'Adaa'), whoPill()));
  page.append(h('div', { class: 'pad' }, searchBar()));
  const recent = store.get('recent', []);
  if (recent.length) page.append(h('div', { class: 'row tight' }, recent.slice(0, 6).map(r => h('a', { class: 'chip soft', href: '#/s/' + encodeURIComponent(r) }, '↺ ' + r))));
  const T = S.trends;
  page.append(sectionHead('Trending now', 'December'));
  page.append(chips(T.trends, t => (location.hash = '#/s/' + encodeURIComponent(t.label)), 'chip hot'));
  page.append(sectionHead('Popular places'));
  page.append(chips(T.places, p => (location.hash = '#/s/' + encodeURIComponent(p))));
  page.append(sectionHead('Events'));
  page.append(chips(T.events, p => (location.hash = '#/s/' + encodeURIComponent(p))));
  page.append(aiRow(T.trends[0].label, T.trends[0].label) || '');
  page.append(reelsRow({ man: 'boys', woman: 'girls', couple: 'couple', friends: 'friends' }[w.id], `Trending reels for ${w.label.toLowerCase()}`));
  const feedQueries = T.trends.slice(0, 3).map(t => trendPhotoQuery(t));
  page.append(photoGrid(feedQueries, { title: 'Photo ideas for you', sub: 'trending this month' }));
  app.append(page);
}

function trendFor(q) { return S.trends.trends.find(t => norm(t.label) === norm(q)); }
function trendPhotoQuery(t) { const w = me().id; return t.photo[w] || t.photo.any || t.photo.man; }

// ------------------------------------------------------------------ Search results

function searchPage(q) {
  if (!q) { location.replace('#/'); return; }
  const page = h('div', { class: 'page' });
  page.append(h('header', { class: 'topbar' },
    h('button', { class: 'iconbtn', type: 'button', 'aria-label': 'Back', onclick: () => (history.length > 1 ? history.back() : (location.hash = '#/')) }, icon('back')),
    h('div', { style: 'flex:1;min-width:0' }, searchBar(q)), whoPill()));
  const t = trendFor(q);
  const photoQ = t ? trendPhotoQuery(t) : q;
  const reelQ = t ? t.reel : q;
  page.append(h('h1', { class: 'title' }, cap(q)));
  page.append(aiRow(q) || '');
  page.append(reelsRow(reelQ));
  page.append(h('div', { class: 'pad', style: 'margin-top:14px' }, shopButton(q)));
  page.append(instagramRow(t ? t.tags[0] : q, t ? t.tags : []));
  const place = L.adaaPlace(null, q);
  page.append(photoGrid(photoQ, { title: 'Photo ideas', sub: 'tap one to copy it' }));
  if (place) page.append(h('a', { class: 'btn ghost', href: '#/poses', style: 'margin:8px 16px 0;width:auto' }, `Step-by-step pose guides`));
  app.append(page);
}

// ------------------------------------------------------------------ Photo detail

function isSavedPhoto(id) { return store.get('savedPhotos', []).some(p => p.id === id); }
function toggleSavedPhoto(p) {
  const list = store.get('savedPhotos', []);
  const i = list.findIndex(x => x.id === p.id);
  if (i >= 0) list.splice(i, 1); else list.unshift(p);
  store.set('savedPhotos', list);
  return i < 0;
}

function photoPage(id) {
  const p = photoById.get(id) || store.get('savedPhotos', []).find(x => x.id === id);
  if (!p) { location.replace('#/'); return; }
  const ctx = JSON.parse(sessionStorage.getItem('adaa.ctx') || '{}');
  const page = h('div', { class: 'page detail' });
  const ratio = p.h && p.w ? Math.min(p.h / p.w, 1.5) : 1.33;
  const img = h('img', { src: p.url, alt: p.alt || 'photo idea', decoding: 'async' });
  const saveBtn = h('button', { class: 'iconbtn dark', type: 'button' });
  const paint = () => { const on = isSavedPhoto(p.id); saveBtn.innerHTML = ''; saveBtn.append(icon(on ? 'heartFill' : 'heart')); saveBtn.classList.toggle('hot', on); saveBtn.setAttribute('aria-label', on ? 'Saved' : 'Save'); };
  paint();
  saveBtn.addEventListener('click', () => { const on = toggleSavedPhoto(p); paint(); toast(on ? 'Saved' : 'Removed from saved'); });
  page.append(h('div', { class: 'hero', style: `aspect-ratio:${1 / ratio};background:${p.color}` }, img,
    h('button', { class: 'iconbtn dark back', type: 'button', 'aria-label': 'Back', onclick: () => (history.length > 1 ? history.back() : (location.hash = '#/')) }, icon('back')),
    h('div', { class: 'hero-actions' }, saveBtn)));
  const body = h('div', { class: 'body' });
  body.append(credit(p, 'credit-line'));
  if (p.alt) body.append(h('p', { class: 'alt' }, cap(p.alt)));
  body.append(h('div', { class: 'btn-row' },
    h('button', { class: 'btn primary', type: 'button', onclick: () => { trackUse(p); S.pendingRef = p; location.hash = '#/camera/ref'; } }, icon('camera', 'ic sm'), 'Copy this shot'),
    h('button', { class: 'btn ghost', type: 'button', onclick: () => pickPhoto(tipShot(ctx.q, p)) }, icon('edit', 'ic sm'), 'Edit my photo')));
  body.append(h('div', { style: 'margin-top:10px' }, shopButton(ctx.q || p.alt || '')));
  // practical tips from the closest pose guide in the library
  const s = tipShot(ctx.q, p);
  if (s) {
    const g = S.lib.grades.find(x => x.id === s.grade);
    body.append(h('h3', { class: 'caps' }, 'How to shoot it'),
      h('dl', { class: 'tips' },
        h('dt', {}, 'Camera'), h('dd', {}, s.angle),
        h('dt', {}, 'Framing'), h('dd', {}, s.framing),
        h('dt', {}, 'Light'), h('dd', {}, s.lightTip),
        h('dt', {}, 'Outfit'), h('dd', {}, s.outfitTip),
        g ? [h('dt', {}, 'Edit'), h('dd', {}, `${g.name} grade - ${g.about}`)] : null));
  }
  page.append(body);
  const others = (ctx.ids || []).filter(x => x !== id).map(x => photoById.get(x)).filter(Boolean).slice(0, 12);
  if (others.length) {
    const more = h('div', { class: 'strip' }, others.map(o => h('a', { class: 'mini', href: '#/photo/' + encodeURIComponent(o.id), style: `background:${o.color}` }, h('img', { src: o.thumb, alt: o.alt || '', loading: 'lazy' }))));
    page.append(sectionHead('More like this'), more);
  }
  app.append(page);
}

function tipShot(q, p) {
  const text = norm(`${q || ''} ${p ? p.alt : ''}`);
  if (p && p.shot) return S.lib.shots.find(s => s.id === p.shot);
  const place = L.adaaPlace(null, text) || ['beach', 'cafe', 'mountain', 'street', 'temple', 'rooftop', 'garden', 'monument', 'home', 'wedding', 'mall', 'campus'].find(pl => text.includes(pl)) || null;
  const ranked = L.rank(S.lib.shots, { subject: me().subject[0], place, occasion: null, outfit: null, search: '', trendingOnly: false, hour: new Date().getHours(), saved: new Set() });
  return ranked.length ? ranked[0].shot : null;
}

// ------------------------------------------------------------------ Pose guides (step-by-step library)

function posesPage() {
  const page = h('div', { class: 'page' });
  page.append(h('header', { class: 'topbar home' }, h('div', { class: 'logo sm' }, 'Pose guides'), whoPill()));
  page.append(h('p', { class: 'lead' }, 'Step-by-step poses with camera angle, framing, outfit and the colour grade to use.'));
  let place = null;
  const list = h('div', { class: 'cards' });
  page.append(chipsToggle(['Anywhere', ...S.lib.places.map(cap)], 0, i => { place = i === 0 ? null : S.lib.places[i - 1]; render(); }), list);
  app.append(page);
  function render() {
    const subj = me().subject;
    const ranked = L.rank(S.lib.shots, { subject: null, place, occasion: null, outfit: null, search: '', trendingOnly: false, hour: new Date().getHours(), saved: new Set() })
      .filter(r => subj.includes(r.shot.subject));
    list.replaceChildren(...(ranked.length ? ranked.map(r => shotCard(r.shot)) : [h('p', { class: 'muted pad' }, 'No guides for this place yet - try Anywhere.')]));
  }
  render();
}

function chipsToggle(labels, start, onPick) {
  const row = h('div', { class: 'row' });
  const btns = labels.map((l, i) => h('button', { class: 'chip' + (i === start ? ' on' : ''), type: 'button', onclick: () => { btns.forEach(b => b.classList.remove('on')); btns[i].classList.add('on'); onPick(i); } }, l));
  row.append(...btns);
  return row;
}

function shotThumb(s, w, hh) {
  const p = S.photos[s.id];
  if (!p) return poseCanvas(S.lib, s, w, hh);
  const img = h('img', { src: p.thumb, alt: p.alt || s.title, loading: 'lazy', decoding: 'async' });
  img.addEventListener('error', () => img.replaceWith(poseCanvas(S.lib, s, w, hh)));
  return img;
}

function shotCard(s) {
  return h('a', { class: 'card', href: '#/shot/' + s.id, 'aria-label': 'idea ' + s.title },
    h('div', { class: 'thumb' }, shotThumb(s, 92, 120)),
    h('div', { class: 'card-body' },
      h('h3', {}, s.title),
      h('p', { class: 'muted' }, cap(s.places.slice(0, 2).join(', ')) + (s.trending ? ' · Trending' : '')),
      h('p', { class: 'small' }, s.steps[0])));
}

function shotPage(id) {
  const s = S.lib.shots.find(x => x.id === id);
  if (!s) { location.replace('#/poses'); return; }
  const p = S.photos[s.id];
  const page = h('div', { class: 'page detail' });
  const hero = h('div', { class: 'hero', style: 'aspect-ratio:4/5' });
  if (p) {
    const big = h('img', { src: p.url, alt: p.alt || s.title, decoding: 'async' });
    big.addEventListener('error', () => big.replaceWith(poseCanvas(S.lib, s, 360, 450)));
    hero.append(big, h('div', { class: 'inset', 'aria-label': 'pose outline' }, poseCanvas(S.lib, s, 64, 88)));
  } else requestAnimationFrame(() => hero.append(poseCanvas(S.lib, s, hero.clientWidth || 360, 450)));
  hero.append(h('button', { class: 'iconbtn dark back', type: 'button', 'aria-label': 'Back', onclick: () => (history.length > 1 ? history.back() : (location.hash = '#/poses')) }, icon('back')));
  page.append(hero);
  const body = h('div', { class: 'body' });
  if (p) body.append(credit(p, 'credit-line'));
  body.append(h('h1', { class: 'h1' }, s.title), h('p', { class: 'muted' }, `${L.subjectLabel(s.subject)} · ${cap(s.places.join(', '))}`));
  const saved = new Set(store.get('saved', []));
  const saveBtn = h('button', { class: 'btn ghost', type: 'button' });
  const paint = () => { const on = new Set(store.get('saved', [])).has(s.id); saveBtn.replaceChildren(icon(on ? 'heartFill' : 'heart', 'ic sm'), on ? 'Saved' : 'Save'); };
  paint();
  saveBtn.addEventListener('click', () => { const v = new Set(store.get('saved', [])); v.has(s.id) ? v.delete(s.id) : v.add(s.id); store.set('saved', [...v]); paint(); });
  void saved;
  body.append(h('div', { class: 'btn-row' }, h('a', { class: 'btn primary', href: '#/camera/' + s.id }, icon('camera', 'ic sm'), 'Try this pose'), saveBtn));
  body.append(h('h3', { class: 'caps' }, 'How to pose'));
  s.steps.forEach((t, i) => body.append(h('div', { class: 'step' }, h('i', {}, String(i + 1)), h('div', {}, t))));
  const g = S.lib.grades.find(x => x.id === s.grade);
  body.append(h('dl', { class: 'tips' },
    h('dt', {}, 'Camera'), h('dd', {}, s.angle), h('dt', {}, 'Framing'), h('dd', {}, s.framing),
    h('dt', {}, 'Outfit'), h('dd', {}, s.outfitTip), h('dt', {}, 'Light'), h('dd', {}, s.lightTip),
    g ? [h('dt', {}, 'Edit'), h('dd', {}, `${g.name} grade - ${g.about}`)] : null,
    h('dt', {}, 'Post as'), h('dd', {}, s.format), s.reel ? [h('dt', {}, 'Reel idea'), h('dd', {}, s.reel)] : null));
  body.append(h('a', { class: 'btn ghost', href: '#/s/' + encodeURIComponent(s.places[0] || s.title), style: 'margin-top:16px' }, `More ${s.places[0] || ''} photos and reels`));
  page.append(body);
  app.append(page);
}

// ------------------------------------------------------------------ Saved

function savedPage() {
  const page = h('div', { class: 'page' });
  page.append(h('header', { class: 'topbar home' }, h('div', { class: 'logo sm' }, 'Saved')));
  const photos = store.get('savedPhotos', []);
  const shots = store.get('saved', []).map(id => S.lib.shots.find(s => s.id === id)).filter(Boolean);
  if (!photos.length && !shots.length) {
    page.append(h('div', { class: 'empty' }, icon('heart', 'ic lg'), h('b', {}, 'Nothing saved yet'), h('p', { class: 'muted' }, 'Tap the heart on any photo idea to keep it here for your next shoot.'), h('a', { class: 'btn primary', href: '#/', style: 'width:auto;display:inline-flex' }, 'Find ideas')));
  }
  if (photos.length) {
    remember(photos);
    const cols = [h('div', { class: 'col' }), h('div', { class: 'col' })];
    photos.forEach((p, i) => cols[i % 2].append(h('a', { class: 'ptile', href: '#/photo/' + encodeURIComponent(p.id), style: `background:${p.color};aspect-ratio:${p.w && p.h ? p.w / Math.min(Math.max(p.h, p.w * 0.75), p.w * 1.8) : 0.75}`, onclick: () => sessionStorage.setItem('adaa.ctx', JSON.stringify({ q: '', ids: photos.map(x => x.id) })) },
      h('img', { src: p.thumb, alt: p.alt || '', loading: 'lazy' }))));
    page.append(sectionHead('Photo ideas', String(photos.length)), h('div', { class: 'masonry' }, cols));
  }
  if (shots.length) page.append(sectionHead('Pose guides', String(shots.length)), h('div', { class: 'cards' }, shots.map(shotCard)));
  app.append(page);
}

boot().catch(e => { app.textContent = 'Adaa could not start: ' + e.message; });
void native;
