// Draws a Shot Card's people as pose outlines (port of the Android PoseView).
// mode 'card': graded gradient background + solid white figures; mode 'overlay': glowing outline for the camera.

const BASE = { golden: ['#F6B46B', '#7A4B8C'], night: ['#1B2240', '#5A3470'], indoor: ['#D7B89C', '#6B4F3F'], day: ['#8EC5FC', '#4B6A9B'], any: ['#9AA5B8', '#3D4458'] };

export function drawPose(ctx, lib, shot, w, h, opts = {}) {
  const overlay = !!opts.overlay;
  const opacity = opts.opacity ?? 0.75, userScale = opts.scale ?? 1, ox = opts.offsetX || 0, oy = opts.offsetY || 0;
  ctx.clearRect(0, 0, w, h);
  if (!overlay) {
    const [top, bottom] = BASE[shot.light] || BASE.any;
    const g = ctx.createLinearGradient(0, 0, 0, h);
    g.addColorStop(0, top); g.addColorStop(1, bottom);
    ctx.fillStyle = g; ctx.fillRect(0, 0, w, h);
  }
  const groundY = h * (overlay ? 0.92 : 0.94);
  if (!overlay) {
    ctx.strokeStyle = 'rgba(255,255,255,0.2)'; ctx.lineWidth = Math.max(1, h * 0.006);
    ctx.beginPath(); ctx.moveTo(w * 0.06, groundY); ctx.lineTo(w * 0.94, groundY); ctx.stroke();
  }
  ctx.save();
  ctx.translate(ox, oy);
  ctx.translate(w / 2, groundY); ctx.scale(userScale, userScale); ctx.translate(-w / 2, -groundY);
  const figs = [...shot.figures].sort((a, b) => a.scale - b.scale);
  for (const f of figs) drawFigure(ctx, lib, f, w, h, groundY, overlay, opacity);
  ctx.restore();
}

function drawFigure(ctx, lib, f, w, h, groundY, overlay, opacity) {
  const pose = lib.poses[f.pose];
  const figH = h * 0.86 * f.scale, figW = figH / 2;
  const bottom = groundY - (1 - f.scale) * h * 0.16;
  const left = f.cx * w - figW / 2;
  const stroke = Math.max(3, figH * (overlay ? 0.028 : 0.05));
  let pb = 0;
  for (let j = 0; j < 14; j++) pb = Math.max(pb, pose[j * 2 + 1]);
  const xs = [], ys = [];
  for (let j = 0; j < 14; j++) {
    const x = f.mirror ? 100 - pose[j * 2] : pose[j * 2];
    xs.push(left + x / 100 * figW);
    ys.push(bottom - (pb - pose[j * 2 + 1]) / 200 * figH);
  }
  const bones = new Path2D();
  for (let i = 0; i < lib.bones.length; i += 2) { bones.moveTo(xs[lib.bones[i]], ys[lib.bones[i]]); bones.lineTo(xs[lib.bones[i + 1]], ys[lib.bones[i + 1]]); }
  const headR = figH * 0.055;
  bones.moveTo(xs[1], ys[1]); bones.lineTo(xs[0], ys[0] + headR * 0.8);
  ctx.lineCap = 'round'; ctx.lineJoin = 'round';
  if (overlay) {
    ctx.strokeStyle = `rgba(0,0,0,${0.45 * opacity})`; ctx.lineWidth = stroke * 2.4; ctx.stroke(bones);
    ctx.beginPath(); ctx.arc(xs[0], ys[0], headR, 0, Math.PI * 2); ctx.stroke();
    ctx.strokeStyle = `rgba(255,255,255,${opacity})`; ctx.lineWidth = stroke; ctx.stroke(bones);
    ctx.beginPath(); ctx.arc(xs[0], ys[0], headR, 0, Math.PI * 2); ctx.stroke();
  } else {
    ctx.strokeStyle = 'rgba(255,255,255,0.93)'; ctx.lineWidth = stroke; ctx.stroke(bones);
    ctx.fillStyle = 'rgba(255,255,255,0.93)'; ctx.beginPath(); ctx.arc(xs[0], ys[0], headR, 0, Math.PI * 2); ctx.fill();
  }
}

/** A canvas element with the pose drawn at the element's size (device-pixel sharp). */
export function poseCanvas(lib, shot, cssW, cssH, opts) {
  const c = document.createElement('canvas');
  const dpr = Math.min(window.devicePixelRatio || 1, 3);
  c.width = Math.round(cssW * dpr); c.height = Math.round(cssH * dpr);
  c.style.width = cssW + 'px'; c.style.height = cssH + 'px';
  const ctx = c.getContext('2d');
  ctx.scale(dpr, dpr);
  drawPose(ctx, lib, shot, cssW, cssH, opts);
  return c;
}
