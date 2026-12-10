// Shared helpers and app state for the Adaa web app.

export const S = {
  lib: null,            // shot library (data/library.json)
  photos: {},           // reference photos for library shots (data/photos.json)
  trends: null,         // trending searches (data/trends.json)
  pendingImage: null,   // image waiting for the editor (Blob or canvas)
  pendingShot: null,    // library shot the editor/camera was opened from
  pendingRef: null,     // reference photo shown as a see-through guide in the camera
  cleanup: null,        // stops the camera etc. when leaving a screen
};

export const native = window.AdaaNative || null; // present inside the Adaa Android app

export const h = (tag, attrs = {}, ...kids) => {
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

export const cap = s => (s ? s.charAt(0).toUpperCase() + s.slice(1) : '');

export const store = {
  get(k, d) { try { const v = localStorage.getItem('adaa.' + k); return v == null ? d : JSON.parse(v); } catch { return d; } },
  set(k, v) { try { localStorage.setItem('adaa.' + k, JSON.stringify(v)); } catch { /* private mode */ } },
};

let toastTimer;
export function toast(msg) {
  const t = document.getElementById('toast');
  t.textContent = msg; t.hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => (t.hidden = true), 2600);
}

export function openExternal(url) {
  if (native && native.openExternal) native.openExternal(url);
  else window.open(url, '_blank', 'noopener');
}

export const utm = '?utm_source=adaa&utm_medium=referral';

// "Photo: Name on Unsplash / Pixabay" with links (as the sites ask), or a label for AI references
export function credit(p, cls = 'credit') {
  if (p.source === 'ai') return h('span', { class: cls }, 'AI reference photo · made by Adaa for pose ideas');
  const link = (url, text) => h('a', { href: url, target: '_blank', rel: 'noopener', onclick: e => { e.preventDefault(); e.stopPropagation(); openExternal(url); } }, text);
  if (p.source === 'pixabay') return h('span', { class: cls }, 'Photo: ', link(p.profile, p.name), ' on ', link(p.page || 'https://pixabay.com/', 'Pixabay'));
  return h('span', { class: cls }, 'Photo: ', link(p.profile, p.name), ' on ', link('https://unsplash.com/' + utm, 'Unsplash'));
}

export const myntra = q => `https://www.myntra.com/${encodeURIComponent(q.trim().toLowerCase().replace(/\s+/g, '-'))}?rawQuery=${encodeURIComponent(q.trim())}`;

// tells Unsplash a photo was used (Unsplash API guidelines)
export function trackUse(p) {
  if (p && p.dl && p.source !== 'pixabay' && p.source !== 'ai') fetch('/api/track?u=' + encodeURIComponent(p.dl)).catch(() => {});
}

const svg = (d, extra = '') => `<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" ${extra}>${d}</svg>`;
export const ICON = {
  home: svg('<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>'),
  poses: svg('<circle cx="12" cy="4.5" r="2"/><path d="M12 7v7m0 0-3 7m3-7 3 7M6 10l6-2 6 2"/>'),
  plus: svg('<path d="M12 5v14M5 12h14"/>'),
  heart: svg('<path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1.1L12 21l7.8-7.5 1-1.1a5.5 5.5 0 0 0 0-7.8z"/>'),
  heartFill: svg('<path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1.1L12 21l7.8-7.5 1-1.1a5.5 5.5 0 0 0 0-7.8z" fill="currentColor"/>'),
  search: svg('<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>'),
  back: svg('<path d="M15 18 9 12l6-6"/>'),
  close: svg('<path d="M18 6 6 18M6 6l12 12"/>'),
  camera: svg('<path d="M4 8h3l2-3h6l2 3h3a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z"/><circle cx="12" cy="13.5" r="3.5"/>'),
  play: svg('<path d="M8 5v14l11-7z" fill="currentColor" stroke="none"/>'),
  ext: svg('<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>'),
  user: svg('<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>'),
  edit: svg('<path d="M4 20h4L19 9l-4-4L4 16z"/><path d="m14 6 4 4"/>'),
  flip: svg('<path d="M4 12a8 8 0 0 1 14-5.3M20 12a8 8 0 0 1-14 5.3"/><path d="M18 3v4h-4M6 21v-4h4"/>'),
  timer: svg('<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M9 2h6"/>'),
  ig: svg('<rect x="3" y="3" width="18" height="18" rx="5"/><circle cx="12" cy="12" r="4"/><circle cx="17.5" cy="6.5" r="1" fill="currentColor"/>'),
  bag: svg('<path d="M5 8h14l-1 12H6z"/><path d="M9 8V6a3 3 0 0 1 6 0v2"/>'),
  sparkle: svg('<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/>'),
  share: svg('<path d="M4 12v7a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-7M16 6l-4-4-4 4M12 2v14"/>'),
};
export const icon = (name, cls = 'ic') => h('span', { class: cls, html: ICON[name] });
