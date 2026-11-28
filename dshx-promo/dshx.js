// DSHX whale pixel mascot — 18×10 square-pixel grid
// Adapted from dshx-icon-blue.svg (blue whale holding phone)
// Same sprite() / pixels() interface as the living-screencast demo's clawd.js

export const BLU = '#3578F6';    // body blue (from logo background)
export const BLU_D = '#1E5BD4';  // dark edge / shadow row
export const BEL = '#C8DCFF';    // belly highlight
export const EYE = '#1A2635';    // eye pupil

// grid({eyes, arms, tail}) → [[col, row, kind]]
// kind: 1=body(blue)  2=eye  3=belly
// tail ∈ [-1,0,1]: tail fluke swing position
export function grid({ eyes = 'n', arms = 'down', tail = 0 } = {}) {
  const P = new Map(), put = (c, r, v = 1) => P.set(c + ',' + r, v);

  // ── head ──────────────────────────────────────────
  for (let c = 6; c <= 11; c++) put(c, 0);
  for (let c = 5; c <= 12; c++) put(c, 1);
  for (let c = 4; c <= 13; c++) put(c, 2);

  // ── body ──────────────────────────────────────────
  for (let c = 3; c <= 14; c++) put(c, 3);
  for (let c = 3; c <= 14; c++) put(c, 4);
  for (let c = 3; c <= 14; c++) put(c, 5);
  for (let c = 4; c <= 13; c++) put(c, 6);
  for (let c = 5; c <= 12; c++) put(c, 7);

  // ── belly highlight ───────────────────────────────
  for (let c = 6; c <= 11; c++) put(c, 4, 3);
  for (let c = 7; c <= 10; c++) put(c, 5, 3);

  // ── flippers (= arms) ─────────────────────────────
  if (arms === 'up') {
    for (const r of [0, 1, 2, 3]) { put(1, r); put(2, r); put(15, r); put(16, r); }
  } else if (arms === 'wave') {
    for (const r of [0, 1, 2, 3]) { put(15, r); put(16, r); }
    for (const r of [4, 5]) { put(1, r); put(2, r); }
  } else {
    for (const r of [4, 5]) for (const c of [1, 2, 15, 16]) put(c, r);
  }

  // ── tail fluke (animated) ─────────────────────────
  // tail=-1 → fluke down, 0 → center, 1 → fluke up
  const tf = Math.round(Math.max(-1, Math.min(1, tail)));
  const fr = 8 - tf;  // fluke base row
  const frt = Math.min(9, fr + 1);
  for (const c of [2, 3, 4, 5]) { const r = Math.max(6, Math.min(9, fr)); put(c, r); }
  for (const c of [2, 3, 4])    { const r = Math.max(7, Math.min(9, frt)); put(c, r); }
  for (const c of [12, 13, 14, 15]) { const r = Math.max(6, Math.min(9, fr)); put(c, r); }
  for (const c of [13, 14, 15])     { const r = Math.max(7, Math.min(9, frt)); put(c, r); }
  put(8, 7); put(9, 7); put(8, 8); put(9, 8);  // tail spine

  // ── eyes ──────────────────────────────────────────
  const E = {
    n:     [[5,2],[6,2],[11,2],[12,2]],
    l:     [[4,2],[5,2],[10,2],[11,2]],
    r:     [[6,2],[7,2],[12,2],[13,2]],
    u:     [[5,1],[6,1],[11,1],[12,1]],
    d:     [[5,3],[6,3],[11,3],[12,3]],
    blink: [[5,2],[12,2]],
    happy: [[4,2],[5,1],[6,2],[11,2],[12,1],[13,2]],
    wide:  [[5,1],[5,2],[6,2],[11,1],[11,2],[12,2]],
    shut:  [[4,2],[5,2],[6,2],[11,2],[12,2],[13,2]],
  }[eyes] || [[5,2],[6,2],[11,2],[12,2]];
  for (const [c, r] of E) put(c, r, 2);

  return [...P].map(([k, v]) => { const [c, r] = k.split(',').map(Number); return [c, r, v]; });
}

// x,y = midpoint under the body bottom; px = pixel side; sq squash/stretch; flip = face left; rot radians
export function sprite({ x, y, px = 7, flip = false, sq = 0, rot = 0, op = 1, shadow = 0, ...pose }) {
  const G = grid(pose); let s = '';
  const col = v => v === 2 ? EYE : v === 3 ? BEL : BLU;
  for (let [c, r, v] of G) {
    if (flip) c = 17 - c;
    s += `<rect x="${c}" y="${r}" width="1.04" height="1.04" fill="${col(v)}"/>`;
  }
  // dark edge on body bottom row for volume
  for (let c = 3; c <= 14; c++) {
    const fc = flip ? 17 - c : c;
    s += `<rect x="${fc}" y="7" width="1.04" height="1.04" fill="${BLU_D}" opacity=".45"/>`;
  }
  const sy = 1 - sq, sx = 1 + sq * .7;
  const w = 18 * px * sx, h = 10 * px * sy;
  const sh = shadow > 0
    ? `<div style="position:absolute;left:${x - 7*px}px;top:${y - px*.4}px;width:${14*px}px;height:${px*.8}px;border-radius:50%;background:rgba(0,0,0,${.14*shadow})"></div>`
    : '';
  return sh + `<svg class="px" viewBox="0 0 18 10" width="${w}" height="${h}" style="left:${x-w/2}px;top:${y-h}px;opacity:${op};transform:rotate(${rot}rad);transform-origin:50% 55%" shape-rendering="crispEdges">${s}</svg>`;
}

export function pixels({ x, y, px = 7, flip = false, ...pose }) {
  return grid(pose).map(([c, r, v]) => ({
    x: x + ((flip ? 17 - c : c) - 9 + .5) * px,
    y: y + (r - 10 + .5) * px, v
  }));
}

// Props (same interface as clawd.js)
export function pixart(rows, { x, y, px = 7, pal, op = 1 }) {
  let s = ''; rows.forEach((row, r) => [...row].forEach((ch, c) => { if (pal[ch]) s += `<rect x="${c}" y="${r}" width="1.04" height="1.04" fill="${pal[ch]}"/>`; }));
  const W = rows[0].length, H = rows.length;
  return `<svg class="px" viewBox="0 0 ${W} ${H}" width="${W*px}" height="${H*px}" style="left:${x}px;top:${y}px;opacity:${op}" shape-rendering="crispEdges">${s}</svg>`;
}

// Phone prop (the whale's signature item — whale holds phone)
export const PHONE = (x, y, px = 5, op = 1) => pixart(
  ['.wwww.','.w..w.','.w..w.','.w..w.','.wwww.','......'],
  { x: x - 2.5*px, y: y - 3*px, px, op, pal: { w: '#fff', '.': null } }
);

export const BANG  = (x,y,px=6,op=1) => pixart(['.kkk.','kwwwk','kwkwk','kwwwk','.kkk.','..k..'],{x,y,px,op,pal:{w:'#fff',k:EYE}});
export const SPARK = (x,y,px=6,col='#F2C14E',op=1) => pixart(['..y..','..y..','yy.yy','..y..','..y..'],{x:x-2.5*px,y:y-2.5*px,px,op,pal:{y:col}});
export const CHECK = (x,y,px=6,op=1) => pixart(['.....g','....gg','g..gg.','.ggg..',' .gg...'],{x,y,px,op,pal:{g:'#2F9E4F'}});
export const HEART = (x,y,px=5,op=1) => pixart(['.rr.rr.','rrrrrrr','rrrrrrr','.rrrrr.','..rrr...','...r...'],{x:x-3.5*px,y:y-3*px,px,op,pal:{r:'#E0543A'}});

export function dust(x, y, t, px = 5, n = 6, seed = 1) {
  if (t <= 0 || t >= 1) return ''; let s = '';
  const { hash } = window._LIB || { hash: (n) => ((n * 1317 + 7) % 97) / 97 };
  for (let i = 0; i < n; i++) {
    const side = i % 2 ? 1 : -1, k = (i >> 1) + 1, e = 1 - Math.pow(1 - t, 2);
    const dx = side * (18 + k * 16 + ((seed * 7 + i * 13) % 9)) * e;
    const dy = -(8 + k * 5) * Math.sin(Math.PI * t * .9);
    const sz = px * (1 - t * .7);
    s += `<div style="position:absolute;left:${x+dx-sz/2}px;top:${y+dy-sz}px;width:${sz}px;height:${sz}px;background:#C8DCFF;opacity:${1-t}"></div>`;
  }
  return s;
}
