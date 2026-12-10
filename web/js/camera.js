// Guided camera. The reference photo sits over the live camera as a see-through guide
// (or, for a pose guide from the library, the pose outline), so you can line yourself up with it.
import { drawPose } from './pose.js';
import { S, h, icon } from './ui.js';

export function cameraPage(app, id) {
  const lib = S.lib;
  const shot = (id && id !== 'ref' && lib.shots.find(x => x.id === id)) || null;
  const ref = (id === 'ref' && S.pendingRef) || (shot && S.photos[shot.id]) || null;
  const picker = document.getElementById('picker');

  const wrap = h('div', { class: 'cam' });
  const video = h('video', { playsinline: true, muted: true, autoplay: true });
  const ghost = ref ? h('img', { class: 'ghost', src: ref.url, alt: '', crossorigin: 'anonymous' }) : null;
  const overlay = h('canvas', { class: 'overlay', 'aria-label': 'pose guide' });
  const flash = h('div', { class: 'flash' });
  const msg = h('div', { class: 'msg' });
  const count = h('div', { class: 'count' });
  wrap.append(video);
  if (ghost) { wrap.append(ghost); ghost.addEventListener('error', () => { ghost.remove(); mode = shot ? 'outline' : 'off'; paintMode(); }); }
  wrap.append(overlay, flash);

  // guide modes: the reference photo, the pose outline (library ideas only), or nothing
  const modes = [];
  if (ref) modes.push(['photo', 'Photo']);
  if (shot) modes.push(['outline', 'Outline']);
  modes.push(['off', 'Off']);
  let mode = modes[0][0];
  let opacity = ref ? 0.4 : 0.75, scale = 1, ox = 0, oy = 0, facing = 'environment', timer = 0, stream = null, busy = false;

  const title = shot ? shot.title : ref ? 'Copy this shot' : 'Camera';
  const hint = shot ? shot.angle : ref ? 'Line yourself up with the see-through photo, then shoot.' : '';
  wrap.append(h('div', { class: 'top' },
    h('div', { class: 'row1' }, h('button', { class: 'iconbtn dark', type: 'button', 'aria-label': 'Back', onclick: () => history.back() }, icon('back')), h('b', {}, title)),
    hint ? h('p', {}, hint) : null));
  wrap.append(msg, count);

  const guideRow = h('div', { class: 'seg', role: 'group', 'aria-label': 'Guide' });
  const segBtns = modes.map(([m, label]) => {
    const b = h('button', { type: 'button', 'aria-label': 'guide ' + label }, label);
    b.addEventListener('click', () => { mode = m; paintMode(); });
    b._m = m; guideRow.append(b); return b;
  });
  const fade = h('input', { type: 'range', min: 10, max: 90, value: Math.round(opacity * 100), 'aria-label': 'Guide strength' });
  fade.addEventListener('input', () => { opacity = fade.value / 100; paintMode(); });
  const size = h('input', { type: 'range', min: 0, max: 100, value: 50, 'aria-label': 'Outline size' });
  size.addEventListener('input', () => { scale = 0.5 + size.value / 100; draw(); });
  const sizeRow = h('div', { class: 'slider' }, h('span', {}, 'Size'), size);

  const timerBtn = h('button', { class: 'round', type: 'button', 'aria-label': 'Timer' }, icon('timer'), h('small', {}, 'Off'));
  timerBtn.addEventListener('click', () => { timer = timer === 0 ? 3 : timer === 3 ? 10 : 0; timerBtn.lastChild.textContent = timer ? timer + 's' : 'Off'; });
  const flip = h('button', { class: 'round', type: 'button', 'aria-label': 'Switch camera' }, icon('flip'), h('small', {}, 'Flip'));
  flip.addEventListener('click', () => { facing = facing === 'environment' ? 'user' : 'environment'; start(); });
  const shutter = h('button', { class: 'shutter', type: 'button', 'aria-label': 'Shutter' });
  shutter.addEventListener('click', shoot);
  wrap.append(h('div', { class: 'bottom' },
    modes.length > 1 ? guideRow : null,
    h('div', { class: 'slider' }, h('span', {}, 'Guide'), fade),
    shot ? sizeRow : null,
    h('div', { class: 'controls' }, flip, shutter, timerBtn)));
  app.append(wrap);

  function paintMode() {
    segBtns.forEach(b => b.classList.toggle('on', b._m === mode));
    if (ghost) { ghost.hidden = mode !== 'photo'; ghost.style.opacity = String(opacity); }
    sizeRow.hidden = mode !== 'outline';
    draw();
  }
  function draw() {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = overlay.clientWidth, hh = overlay.clientHeight;
    if (!w) return;
    overlay.width = w * dpr; overlay.height = hh * dpr;
    const ctx = overlay.getContext('2d');
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.clearRect(0, 0, w, hh);
    if (shot && mode === 'outline') drawPose(ctx, lib, shot, w, hh, { overlay: true, opacity, scale, offsetX: ox, offsetY: oy });
  }
  // drag the outline (or the photo) to move it
  let drag = null;
  overlay.addEventListener('pointerdown', e => { drag = { x: e.clientX, y: e.clientY }; overlay.setPointerCapture(e.pointerId); });
  overlay.addEventListener('pointermove', e => {
    if (!drag) return;
    ox += e.clientX - drag.x; oy += e.clientY - drag.y; drag = { x: e.clientX, y: e.clientY };
    if (ghost) ghost.style.transform = `translate(${ox}px, ${oy}px)`;
    draw();
  });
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
      fallback(err && err.name === 'NotAllowedError' ? 'Adaa needs the camera to show the guide live.' : "Couldn't open the camera.");
    }
  }
  function stop() { if (stream) stream.getTracks().forEach(t => t.stop()); stream = null; }
  function fallback(why) {
    msg.replaceChildren(why, h('br'), h('br'), h('button', { class: 'btn primary', type: 'button', onclick: () => {
      picker.setAttribute('capture', 'environment'); S.pendingShot = shot; picker.click(); picker.removeAttribute('capture');
    } }, "Use the phone's camera app"));
  }
  const timers = [];
  function shoot() {
    if (busy || !stream || !video.videoWidth) return;
    if (timer) {
      busy = true;
      let n = timer;
      count.textContent = n;
      const iv = setInterval(() => { n--; if (n > 0) count.textContent = n; else { clearInterval(iv); count.textContent = ''; busy = false; capture(); } }, 1000);
      timers.push(() => clearInterval(iv));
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
    S.pendingImage = c; S.pendingShot = shot;
    setTimeout(() => (location.hash = '#/editor'), 180);
  }
  S.cleanup = () => { stop(); timers.forEach(f => f()); window.removeEventListener('resize', draw); window.removeEventListener('keydown', onKey); window.removeEventListener('adaa-shutter', shoot); };
  requestAnimationFrame(paintMode);
  start();
}
