// film.js — DSHX promo timeline  (90s, 30fps)
// No voice; BGM from bgm.mp3; foley events in EV array.
import { clamp, seg, eo, eio } from '/core/lib.js';

export const DUR = 90;

// ── Camera helper ─────────────────────────────────────────────────────────────
// Smooth step between two camera positions
function lerpc(a, b, t) {
  const k = clamp(t, 0, 1); const e = eio(k);
  return [a[0]+(b[0]-a[0])*e, a[1]+(b[1]-a[1])*e, a[2]+(b[2]-a[2])*e];
}

// Sections: [tStart, tEnd, screenId, cameraStart, cameraEnd, whale]
// camera = [cx, cy, zoom]
// whale = {x, y, eyes, arms, tailSwing, flip}
// All times in seconds
const CAM_DEFAULT = [960, 540, 1.0];
const CAM_PHONE   = [960, 540, 1.15];

// ── Event list (foley cues) ───────────────────────────────────────────────────
export const EV = [
  { t: 4.0, type: 'sfx', name: 'chime',   gain: 0.6 },   // whale assembles
  { t: 8.5, type: 'sfx', name: 'land',    gain: 0.5 },   // whale lands on title
  { t: 10.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch01 wipe
  { t: 17.0,type: 'sfx', name: 'whoosh',  gain: 0.5 },   // bubble flies
  { t: 22.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch02 wipe
  { t: 32.0,type: 'sfx', name: 'click',   gain: 0.6 },   // whale stomps button
  { t: 35.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch03 wipe
  { t: 44.0,type: 'sfx', name: 'whoosh',  gain: 0.5 },   // msg flies between screens
  { t: 48.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch04 wipe
  { t: 54.0,type: 'sfx', name: 'thud',    gain: 0.5 },   // spotlight freeze
  { t: 57.5,type: 'sfx', name: 'whoosh',  gain: 0.5 },   // whale rides URL bar
  { t: 60.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch05 wipe
  { t: 66.0,type: 'sfx', name: 'chime',   gain: 0.4 },   // search result
  { t: 69.0,type: 'sfx', name: 'cheer',   gain: 0.5 },   // whale cheers
  { t: 72.5,type: 'sfx', name: 'swish',   gain: 0.4 },   // ch06 wipe
  { t: 81.0,type: 'sfx', name: 'ding',    gain: 0.6 },   // progress complete
  { t: 82.5,type: 'sfx', name: 'cheer',   gain: 0.6 },   // whale cheers on icon
  { t: 87.0,type: 'sfx', name: 'sweep',   gain: 0.6 },   // tail sweep
  { t: 89.0,type: 'sfx', name: 'ding',    gain: 0.8 },   // logo assembles
];

// ── Frame state ───────────────────────────────────────────────────────────────
export function frame(t) {
  const st = {
    cam: [...CAM_DEFAULT],
    screen: 'title',
    whaleX: 960, whaleY: 460,
    whaleEyes: 'n', whaleArms: 'down', whaleTail: 0,
    whaleFlip: false, whalePx: 7, whaleOp: 1, whaleSq: 0,
    chapter: null, chapOp: 0,
    sub: '', subOp: 0,
    spotlight: null, spotOp: 0,
    ramp: false, rampBlink: false,
    fade: 0,
    split: false,  // for ch03 split screen
    msgBubble: 0,  // 0-1 flying bubble
    glow: 0,
    blink: false,
  };

  // fade-in
  if (t < 0.5) st.fade = 1 - t / 0.5;

  // ── INTRO 0–10 ─────────────────────────────────────────────────────────────
  if (t < 10) {
    st.screen = 'title';
    if (t < 4) {
      // phone not yet visible
      st.whaleOp = 0;
      st.cam = [...CAM_DEFAULT];
    } else if (t < 6) {
      // whale assembling from icon pixels
      const p = (t - 4) / 2;
      st.whaleOp = eo(p);
      st.whaleSq = 0.3 * (1 - p);
      st.whaleEyes = p > 0.5 ? 'wide' : 'shut';
      st.whaleY = 460 - 20 * (1 - p);
      st.cam = lerpc(CAM_DEFAULT, [960, 500, 1.1], p);
    } else if (t < 8) {
      // whale stands on title, idle
      const idle = Math.sin(t * 2.5) * 0.05;
      st.whaleSq = idle;
      st.whaleEyes = 'happy';
      st.whaleArms = t > 7 ? 'up' : 'down';
      st.sub = 'DSHX — 你的 AI，在你的手上';
      st.subOp = clamp((t - 6) / 1.5);
      st.cam = [960, 500, 1.1];
    } else {
      // push into phone, prep for ch01
      const p = (t - 8) / 2;
      st.cam = lerpc([960, 500, 1.1], [960, 540, 1.2], p);
      st.whaleEyes = 'n';
      st.sub = 'DSHX — 你的 AI，在你的手上';
      st.subOp = 1 - p;
    }
  }

  // ── CHAPTER WIPE helper ────────────────────────────────────────────────────
  const inWipe = (t0, label) => {
    if (t < t0 || t > t0 + 1.2) return false;
    st.chapter = label; st.chapOp = t < t0 + 0.2 ? (t - t0) / 0.2
      : t > t0 + 0.9 ? (t0 + 1.2 - t) / 0.3 : 1;
    return true;
  };

  // ── CH01 对话  10–22 ───────────────────────────────────────────────────────
  if (t >= 10 && t < 22) {
    inWipe(10, '01  对话');
    st.screen = 'chat';
    const local = t - 10;
    // whale on chat input bar
    st.whaleX = 870; st.whaleY = 735;
    st.whalePx = 5;
    const idle = Math.sin(t * 3) * 0.04;
    st.whaleSq = idle;
    st.whaleEyes = local < 5 ? 'n' : local < 8 ? 'r' : 'happy';
    // camera push on input area
    if (local < 1) st.cam = lerpc([960, 540, 1.2], [960, 700, 1.4], local);
    else st.cam = [960, 700, 1.4];
    // bubble flies at t=17
    if (t > 17 && t < 19) {
      st.msgBubble = (t - 17) / 2;
      st.whaleY = 735 - 100 * st.msgBubble;
      st.whaleEyes = 'up';
    }
    if (t > 19) {
      // whale back on input, reply appears
      st.whaleEyes = 'happy';
      st.cam = lerpc([960, 700, 1.4], [960, 540, 1.3], (t - 19) / 2.5);
    }
    st.sub = t < 17 ? '文字对话 · 语音对话' : '模型实时回答';
    st.subOp = t < 11 ? (t - 10) : t > 21 ? (22 - t) : 1;
  }

  // ── CH02 手机操作  22–35 ───────────────────────────────────────────────────
  if (t >= 22 && t < 35) {
    inWipe(22, '02  手机操作');
    st.screen = 'phone_ctrl';
    const local = t - 22;
    const row = Math.min(4, Math.floor(local * 0.5));
    st.highlightRow = row;
    // 4x ramp tag at peak
    if (local > 3 && local < 9) { st.ramp = true; st.rampBlink = Math.floor(t * 2) % 2 === 0; }
    // whale walks down the list
    const listTop = 350, rowH = 54;
    st.whaleX = 220; st.whaleY = listTop + row * rowH;
    st.whalePx = 4;
    st.whaleFlip = false;
    st.whaleEyes = 'r';
    st.whaleTail = Math.sin(t * 8) > 0 ? 1 : -1;
    if (local > 10) {
      // whale jumps on button (ctrl_2)
      st.whaleX = 220; st.whaleY = listTop + 2 * rowH - 10;
      st.whaleSq = -0.2;
      st.whaleEyes = 'happy'; st.whaleArms = 'up';
    }
    st.cam = [960, 440, 1.3];
    st.sub = '手机操作 · 读取控件 · 执行点击';
    st.subOp = local < 1 ? local : local > 12 ? (13 - local) : 1;
  }

  // ── CH03 穿透聊天  35–48 ───────────────────────────────────────────────────
  if (t >= 35 && t < 48) {
    inWipe(35, '03  穿透聊天');
    st.screen = 'tunnel';
    st.split = true;
    const local = t - 35;
    // whale jumps between devices
    if (local < 5) {
      st.whaleX = 760; st.whaleY = 630;
    } else if (local < 7) {
      // mid-air jump
      const p = (local - 5) / 2;
      st.whaleX = 760 + (1160 - 760) * eo(p);
      st.whaleY = 630 - 80 * Math.sin(p * Math.PI);
      st.whaleSq = p < 0.5 ? -0.2 : 0.1 * (1 - p);
      st.whaleEyes = 'up';
    } else {
      st.whaleX = 1160; st.whaleY = 630;
      st.whaleFlip = true;
      st.whaleEyes = local > 9 ? 'happy' : 'n';
    }
    if (t > 44 && t < 46) st.msgBubble = (t - 44) / 2;
    st.whalePx = 5;
    st.cam = [960, 540, 1.1];
    st.sub = t < 44 ? '跨网络 · 两台设备直接通信' : 'AI 自动接待 · 人工随时接管';
    st.subOp = local < 1 ? local : local > 11 ? (12 - local) : 1;
  }

  // ── CH04 网页共享  48–60 ───────────────────────────────────────────────────
  if (t >= 48 && t < 60) {
    inWipe(48, '04  网页共享');
    st.screen = 'webshare';
    const local = t - 48;
    st.webOnline = local > 2;
    st.whaleX = 940; st.whaleY = 530;
    st.whalePx = 5;
    // spotlight freeze on "在线" badge at t≈54
    if (t > 53.5 && t < 56) {
      st.spotlight = 'share_status';
      st.spotOp = t < 54 ? (t - 53.5) / 0.5 : t > 55 ? (56 - t) : 0.9;
    }
    // whale rides URL bar
    if (local > 7) {
      st.whaleX = 940 + 300 * ((local - 7) / 3);
      st.whaleEyes = 'happy'; st.whaleArms = 'wave';
    }
    st.cam = local < 2 ? lerpc([960, 540, 1.2], [960, 480, 1.4], local / 2) : [960, 480, 1.4];
    st.sub = t < 54 ? '把手机服务共享给浏览器' : '端点在线 · 任何设备可访问';
    st.subOp = local < 1 ? local : local > 10 ? (11 - local) : 1;
  }

  // ── CH05 知识库  60–72 ────────────────────────────────────────────────────
  if (t >= 60 && t < 72) {
    inWipe(60, '05  知识库');
    st.screen = 'knowledge';
    const local = t - 60;
    const row = Math.min(4, Math.floor(local * 0.5));
    st.highlightRow = row;
    const listTop = 320, rowH = 56;
    st.whaleX = 220; st.whaleY = listTop + row * rowH;
    st.whalePx = 4;
    st.whaleFlip = false;
    st.whaleEyes = local > 7 ? 'happy' : 'r';
    if (local > 7) st.whaleArms = 'up';
    st.whaleTail = Math.sin(t * 6) > 0 ? 1 : -1;
    st.cam = [960, 440, 1.3];
    st.sub = t < 68 ? '本机知识库 · 长期记忆' : '按语义检索 · 资料引用';
    st.subOp = local < 1 ? local : local > 10 ? (11 - local) : 1;
  }

  // ── CH06 微应用  72–85 ────────────────────────────────────────────────────
  if (t >= 72 && t < 85) {
    inWipe(72, '06  微应用');
    st.screen = 'microapp';
    const local = t - 72;
    st.appProgress = local < 2 ? 0 : local < 7 ? (local - 2) / 5 : 1;
    st.appDone = local > 7.5;
    // whale with pencil writes requirement
    if (local < 4) {
      st.whaleX = 940; st.whaleY = 460;
      st.whaleEyes = 'n'; st.whalePencil = true;
    } else if (local < 8) {
      // whale rides progress bar
      const p = (local - 4) / 4;
      st.whaleX = 770 + p * 310;
      st.whaleY = 530;
      st.whaleEyes = 'happy'; st.whaleTail = p > 0.5 ? 1 : -1;
    } else {
      // whale on app icon
      st.whaleX = 870; st.whaleY = 530;
      st.whaleArms = 'up'; st.whaleEyes = 'happy';
    }
    st.whalePx = 5;
    st.cam = local < 1 ? lerpc([960, 540, 1.2], [960, 480, 1.4], local) : [960, 480, 1.4];
    st.sub = local < 7 ? '描述需求 · 自动生成 Android 应用' : '即刻安装 · 完整功能';
    st.subOp = local < 1 ? local : local > 12 ? (13 - local) : 1;
  }

  // ── OUTRO  85–90 ─────────────────────────────────────────────────────────
  if (t >= 85) {
    st.screen = 'outro';
    const local = t - 85;
    const p = clamp(local / 4);
    st.outroScale = eo(p);
    st.outroOp = p;
    // whale waves below logo
    st.whaleX = 960; st.whaleY = 700;
    st.whaleArms = 'wave'; st.whaleEyes = 'happy';
    st.whaleTail = Math.sin(t * 4) > 0 ? 1 : -1;
    st.whalePx = 8;
    st.cam = lerpc([960, 500, 1.2], [960, 540, 1.0], local / 5);
    st.sub = '你的 AI · 在你的手上';
    st.subOp = p;
    if (t > 89) st.fade = clamp((t - 89) / 0.6);
  }

  return st;
}

// Camera at time t (for motion blur calculation)
export function camAt(t) {
  const f = frame(Math.max(0, t));
  return f.cam;
}
