// ui.js — DSHX Android interface, fully redrawn in HTML/CSS/SVG
// Phone frame: 390×780 screen, centered at world (960, 540)
// All labels match the real DSHX app as documented in README.md

const PW = 390, PH = 780;    // phone screen size
const PX = 960 - PW/2, PY = 540 - PH/2;  // screen top-left in world coords (765, 150)

// ── Desktop wallpaper (background behind phone) ──────────────────────────────
export function desk() {
  return `<div style="position:absolute;left:0;top:0;width:1920px;height:1080px;
    background:linear-gradient(135deg,#0d1b2a 0%,#1a3049 50%,#0d1b2a 100%);overflow:hidden">
    <div style="position:absolute;left:200px;top:120px;width:400px;height:400px;border-radius:50%;
      background:rgba(53,120,246,.07);filter:blur(60px)"></div>
    <div style="position:absolute;right:180px;bottom:100px;width:500px;height:500px;border-radius:50%;
      background:rgba(53,120,246,.05);filter:blur(80px)"></div>
  </div>`;
}

// ── Phone frame ───────────────────────────────────────────────────────────────
// Returns the phone body with clip region; content goes inside
function phone(content, { glow = 0 } = {}) {
  const BW = PW + 16, BH = PH + 24;  // phone body (adds bezel)
  const bx = PX - 8, by = PY - 12;
  const glowCSS = glow > 0
    ? `box-shadow:0 0 ${60*glow}px ${20*glow}px rgba(53,120,246,${.4*glow}),0 20px 60px rgba(0,0,0,.7)`
    : 'box-shadow:0 20px 60px rgba(0,0,0,.7)';
  return `<div style="position:absolute;left:${bx}px;top:${by}px;width:${BW}px;height:${BH}px;
      background:#0a0f1a;border-radius:36px;${glowCSS}">
    <!-- speaker -->
    <div style="position:absolute;left:50%;top:10px;transform:translateX(-50%);
      width:48px;height:4px;border-radius:2px;background:#222a3a"></div>
    <!-- screen -->
    <div style="position:absolute;left:8px;top:12px;width:${PW}px;height:${PH}px;
      border-radius:28px;overflow:hidden;background:#fff">
      ${statusBar()}
      <div style="position:absolute;left:0;top:32px;width:${PW}px;height:${PH-32}px;overflow:hidden">
        ${content}
      </div>
    </div>
  </div>`;
}

function statusBar(dark = false) {
  const c = dark ? 'rgba(255,255,255,.7)' : 'rgba(0,0,0,.55)';
  const bg = dark ? 'rgba(0,0,0,.2)' : 'rgba(255,255,255,.95)';
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:32px;
    background:${bg};display:flex;align-items:center;justify-content:space-between;
    padding:0 16px;z-index:10">
    <span style="font:600 12px Inter,sans-serif;color:${c}">9:41</span>
    <div style="display:flex;gap:5px;align-items:center">
      ${icon_signal(c)}${icon_wifi(c)}${icon_bat(c)}
    </div>
  </div>`;
}

// ── Bottom navigation bar ─────────────────────────────────────────────────────
function bottomNav(active = 'dialog') {
  const tabs = [
    { id:'workbench', icon:'⚡', label:'工作台' },
    { id:'dialog',    icon:'💬', label:'对话' },
    { id:'assist',    icon:'📚', label:'助手' },
    { id:'chat',      icon:'↔',  label:'聊天' },
  ];
  return `<div style="position:absolute;bottom:0;left:0;width:${PW}px;height:52px;
    background:#fff;border-top:1px solid #e8ecf0;display:flex">
    ${tabs.map(t => `<div data-a="nav_${t.id}" style="flex:1;display:flex;flex-direction:column;
      align-items:center;justify-content:center;gap:2px;cursor:pointer">
      <span style="font-size:18px;line-height:1;opacity:${active===t.id?1:.45}">${t.icon}</span>
      <span style="font:${active===t.id?'600':'400'} 10px Inter,sans-serif;
        color:${active===t.id?'#3578F6':'#8899aa'}">${t.label}</span>
    </div>`).join('')}
  </div>`;
}

// ── Screen 0: DSHX logo title (intro) ────────────────────────────────────────
export function screenTitle() {
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;
    background:linear-gradient(160deg,#0d1b2a,#1a3253);display:flex;flex-direction:column;
    align-items:center;justify-content:center;gap:24px">
    <!-- DSHX logo -->
    <div style="width:80px;height:80px;border-radius:20px;background:#3578F6;
      display:flex;align-items:center;justify-content:center">
      ${whaleSvg(44)}
    </div>
    <div data-a="title_dshx" style="font:800 36px Inter,sans-serif;color:#fff;letter-spacing:-1px">DSHX</div>
    <div style="font:400 14px NotoSC,sans-serif;color:rgba(255,255,255,.55)">基于 DeepSeek 的开源 Android 助手</div>
  </div>`;
}

// ── Screen 1: Chat dialog ─────────────────────────────────────────────────────
export function screenChat({ typing = 0, bubbles = 1, reply = 0 } = {}) {
  const msgHeight = PH - 32 - 52 - 60;  // content minus nav and input
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <!-- app bar -->
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px;gap:12px">
      <div style="width:32px;height:32px;border-radius:50%;background:#3578F6;
        display:flex;align-items:center;justify-content:center">${whaleSvg(18,'#fff')}</div>
      <div>
        <div style="font:600 14px Inter,sans-serif;color:#1a2635">DeepSeek Chat</div>
        <div style="font:400 11px Inter,sans-serif;color:#3578F6">deepseek-chat</div>
      </div>
    </div>
    <!-- messages -->
    <div style="height:${msgHeight}px;overflow:hidden;padding:12px 12px 0">
      ${bubbles >= 1 ? userBubble('帮我整理一下今天的日程安排') : ''}
      ${reply > 0 ? aiBubble('好的！以下是您今天的日程安排…', reply) : ''}
    </div>
    <!-- input box -->
    <div data-a="chat_input" style="position:absolute;bottom:52px;left:0;width:${PW}px;
      background:#fff;border-top:1px solid #e8ecf0;padding:10px 12px;
      display:flex;align-items:center;gap:8px">
      <div style="flex:1;height:36px;border-radius:18px;background:#f0f4f8;
        padding:0 14px;display:flex;align-items:center;">
        <span style="font:400 13px Inter,sans-serif;color:#8899aa">
          ${typing > 0 ? '发送消息…' : '发送消息…'}
        </span>
      </div>
      <div data-a="chat_send" style="width:36px;height:36px;border-radius:50%;
        background:${typing>0?'#3578F6':'#e0e8f0'};display:flex;align-items:center;justify-content:center">
        <span style="color:#fff;font-size:14px">▲</span>
      </div>
    </div>
    ${bottomNav('dialog')}
  </div>`;
}

// Message bubble flying upward
export function msgBubble(progress = 0) {
  if (progress <= 0 || progress >= 1) return '';
  const y = PY + 32 + (PH - 32 - 52 - 90) * (1 - progress) + 90;
  const op = progress < .2 ? progress / .2 : progress > .8 ? (1 - progress) / .2 : 1;
  return `<div style="position:absolute;left:${PX+16}px;top:${y}px;
    max-width:280px;padding:9px 14px;border-radius:18px 18px 18px 4px;
    background:#3578F6;opacity:${op}">
    <span style="font:400 13px NotoSC,sans-serif;color:#fff">帮我整理一下今天的日程安排</span>
  </div>`;
}

// ── Screen 2: Phone control ───────────────────────────────────────────────────
export function screenPhoneControl({ highlight = -1, speed = 0 } = {}) {
  const items = [
    { label:'查找应用',     sub:'查找设备上的可见应用', a:'ctrl_0' },
    { label:'读取控件',     sub:'读取当前页面控件树',  a:'ctrl_1' },
    { label:'点击',         sub:'在指定位置执行点击',  a:'ctrl_2' },
    { label:'滑动',         sub:'上下左右滑动页面',    a:'ctrl_3' },
    { label:'截图识别',     sub:'截屏并识别内容',      a:'ctrl_4' },
  ];
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px">
      <span style="font:600 16px Inter,sans-serif;color:#1a2635">手机操作</span>
      ${speed>0?`<div style="margin-left:auto;padding:3px 8px;border-radius:6px;background:#3578F6;
        font:600 11px Inter,sans-serif;color:#fff;animation:blink .6s infinite">▶▶ 4×</div>`:''}
    </div>
    <div style="padding:8px 0">
      ${items.map((it, i) => `<div data-a="${it.a}" style="padding:14px 16px;
        background:${highlight===i?'rgba(53,120,246,.08)':'#fff'};
        border-left:3px solid ${highlight===i?'#3578F6':'transparent'};
        margin-bottom:1px;border-bottom:1px solid #f0f4f8">
        <div style="font:600 14px Inter,sans-serif;color:${highlight===i?'#3578F6':'#1a2635'}">${it.label}</div>
        <div style="font:400 11px NotoSC,sans-serif;color:#8899aa;margin-top:2px">${it.sub}</div>
      </div>`).join('')}
    </div>
    ${bottomNav('workbench')}
  </div>`;
}

// ── Screen 3: Tunnel chat (shown as split screen in world) ────────────────────
export function screenTunnel({ device = 'A', msgs = 1, ai = false } = {}) {
  const isA = device === 'A';
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px;gap:10px">
      <div style="width:8px;height:8px;border-radius:50%;background:${isA?'#2FBF71':'#3578F6'}"></div>
      <div style="font:600 14px Inter,sans-serif;color:#1a2635">
        ${isA ? '我的端点 — 在线' : '访客对话'}
      </div>
      <div style="margin-left:auto;font:400 11px Inter,sans-serif;color:#2FBF71">直连 12ms</div>
    </div>
    <div style="padding:12px;display:flex;flex-direction:column;gap:8px">
      ${msgs >= 1 ? (isA
        ? `<div style="align-self:flex-end;padding:9px 14px;border-radius:18px 18px 4px 18px;background:#3578F6;max-width:260px">
            <span style="font:400 13px NotoSC,sans-serif;color:#fff">你好，请问有什么可以帮你？</span></div>`
        : `<div style="align-self:flex-start;padding:9px 14px;border-radius:18px 18px 18px 4px;background:#fff;border:1px solid #e8ecf0;max-width:260px">
            <span style="font:400 13px NotoSC,sans-serif;color:#1a2635">你好，能帮我查一下路线吗？</span></div>`) : ''}
      ${msgs >= 2 ? (isA
        ? `<div style="align-self:flex-start;padding:9px 14px;border-radius:18px 18px 18px 4px;background:#fff;border:1px solid #e8ecf0;max-width:260px">
            <span style="font:400 13px NotoSC,sans-serif;color:#1a2635">能帮我查一下路线吗？</span></div>`
        : `<div style="align-self:flex-end;padding:9px 14px;border-radius:18px 18px 4px 18px;background:#3578F6;max-width:260px">
            <span style="font:400 13px NotoSC,sans-serif;color:#fff">${ai?'[AI接待] 请稍等，我来帮你查询…':'好的，请说出你的起点和终点。'}</span></div>`) : ''}
    </div>
    ${bottomNav('chat')}
  </div>`;
}

// ── Screen 4: Web share ───────────────────────────────────────────────────────
export function screenWebShare({ online = false, spotlight = 0 } = {}) {
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px">
      <span style="font:600 16px Inter,sans-serif;color:#1a2635">网页共享</span>
    </div>
    <div style="padding:16px;display:flex;flex-direction:column;gap:14px">
      <div style="background:#fff;border-radius:12px;padding:14px;box-shadow:0 1px 4px rgba(0,0,0,.06)">
        <div style="font:600 12px Inter,sans-serif;color:#8899aa;margin-bottom:6px">服务地址</div>
        <div style="font:400 13px JetBrains,monospace;color:#1a2635;background:#f0f4f8;
          padding:8px 10px;border-radius:8px">http://127.0.0.1:8080/</div>
      </div>
      <div style="background:#fff;border-radius:12px;padding:14px;box-shadow:0 1px 4px rgba(0,0,0,.06)">
        <div style="display:flex;align-items:center;justify-content:space-between">
          <span style="font:600 14px Inter,sans-serif;color:#1a2635">启用共享</span>
          <div style="width:40px;height:22px;border-radius:11px;background:${online?'#3578F6':'#c8d8e8'};
            position:relative">
            <div style="position:absolute;top:3px;left:${online?'21px':'3px'};
              width:16px;height:16px;border-radius:50%;background:#fff;transition:left .2s"></div>
          </div>
        </div>
      </div>
      <!-- status badge -->
      <div data-a="share_status" style="display:flex;align-items:center;gap:8px;padding:12px 14px;
        background:${online?'rgba(47,191,113,.1)':'#fff'};border-radius:12px;
        border:1px solid ${online?'rgba(47,191,113,.3)':'#e8ecf0'}">
        <div style="width:8px;height:8px;border-radius:50%;background:${online?'#2FBF71':'#c8d8e8'}"></div>
        <span style="font:600 13px Inter,sans-serif;color:${online?'#2FBF71':'#8899aa'}">
          ${online ? '在线' : '离线'}
        </span>
      </div>
    </div>
    ${bottomNav('workbench')}
  </div>`;
}

// ── Screen 5: Knowledge base ──────────────────────────────────────────────────
export function screenKnowledge({ highlight = -1 } = {}) {
  const items = [
    '项目架构说明.md', '常见问题解答.md', '团队协作规范.md',
    '技术路线规划.md', '用户调研报告.md',
  ];
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px;gap:8px">
      <span style="font:600 16px Inter,sans-serif;color:#1a2635">知识库</span>
      <div style="margin-left:auto;padding:4px 10px;border-radius:12px;background:#f0f4f8;
        font:400 12px Inter,sans-serif;color:#8899aa">5 份资料</div>
    </div>
    <div style="padding:8px 0">
      ${items.map((name, i) => `<div data-a="kb_${i}" style="padding:12px 16px;
        background:${highlight===i?'rgba(53,120,246,.08)':'#fff'};
        border-left:3px solid ${highlight===i?'#3578F6':'transparent'};
        margin-bottom:1px;border-bottom:1px solid #f0f4f8;display:flex;align-items:center;gap:10px">
        <span style="font-size:16px">📄</span>
        <div>
          <div style="font:${highlight===i?'600':'400'} 13px NotoSC,sans-serif;
            color:${highlight===i?'#3578F6':'#1a2635'}">${name}</div>
          <div style="font:400 10px Inter,sans-serif;color:#aabbcc;margin-top:1px">Markdown · 刚刚更新</div>
        </div>
      </div>`).join('')}
    </div>
    ${bottomNav('assist')}
  </div>`;
}

// ── Screen 6: Micro-app generation ───────────────────────────────────────────
export function screenMicroApp({ progress = 0, done = false } = {}) {
  return `<div style="position:absolute;left:0;top:0;width:${PW}px;height:${PH-32}px;background:#f7f9fc">
    <div style="height:52px;background:#fff;border-bottom:1px solid #e8ecf0;
      display:flex;align-items:center;padding:0 16px">
      <span style="font:600 16px Inter,sans-serif;color:#1a2635">微应用</span>
    </div>
    <div style="padding:16px;display:flex;flex-direction:column;gap:14px">
      <div style="background:#fff;border-radius:12px;padding:14px;box-shadow:0 1px 4px rgba(0,0,0,.06)">
        <div style="font:600 12px Inter,sans-serif;color:#8899aa;margin-bottom:6px">需求描述</div>
        <div style="font:400 13px NotoSC,sans-serif;color:#1a2635;line-height:1.5">
          做一个简单的待办事项应用，支持添加、完成和删除任务。
        </div>
      </div>
      ${progress > 0 ? `
      <div>
        <div style="display:flex;justify-content:space-between;margin-bottom:6px">
          <span style="font:600 12px Inter,sans-serif;color:#1a2635">生成进度</span>
          <span style="font:600 12px Inter,sans-serif;color:#3578F6">${Math.round(progress*100)}%</span>
        </div>
        <div data-a="app_progress" style="height:6px;border-radius:3px;background:#e8ecf0">
          <div style="height:6px;border-radius:3px;background:linear-gradient(90deg,#3578F6,#5ba6ff);
            width:${progress*100}%;transition:width .3s"></div>
        </div>
      </div>` : ''}
      ${done ? `
      <div data-a="app_icon" style="display:flex;align-items:center;gap:14px;padding:16px;
        background:#fff;border-radius:12px;box-shadow:0 1px 4px rgba(0,0,0,.06)">
        <div style="width:48px;height:48px;border-radius:12px;background:linear-gradient(135deg,#3578F6,#60a0ff);
          display:flex;align-items:center;justify-content:center;font-size:24px">✅</div>
        <div>
          <div style="font:700 14px Inter,sans-serif;color:#1a2635">待办应用</div>
          <div style="font:400 11px NotoSC,sans-serif;color:#2FBF71;margin-top:2px">已生成 · 可安装</div>
        </div>
      </div>` : ''}
    </div>
    ${bottomNav('dialog')}
  </div>`;
}

// ── Outro world: DSHX logo large ─────────────────────────────────────────────
export function outroBg(scale = 1, op = 1) {
  const s = 160 * scale;
  return `<div style="position:absolute;left:${960-s/2}px;top:${540-s/2-30}px;
    width:${s}px;height:${s}px;border-radius:${s*.22}px;background:#3578F6;opacity:${op};
    display:flex;align-items:center;justify-content:center">
    ${whaleSvg(s*.55)}
  </div>
  <div style="position:absolute;left:0;top:${540+s/2-10}px;width:1920px;text-align:center;opacity:${op}">
    <span style="font:800 72px/1 Inter,sans-serif;color:#fff;letter-spacing:-2px">DSHX</span>
  </div>`;
}

// ── Helpers ───────────────────────────────────────────────────────────────────
function whaleSvg(size, fill = '#fff') {
  // simplified whale silhouette from the SVG logo, inline SVG
  const s = size;
  return `<svg width="${s}" height="${s}" viewBox="0 0 48 48" fill="none">
    <path fill="${fill}" d="M24 8C15 8 8 15 8 24s7 16 16 16 16-7 16-16S33 8 24 8z" opacity=".9"/>
    <path fill="${fill}" d="M32 20c-1 0-2 .4-2.5 1.2l-3 4.8-3-4.8C23 20.4 22 20 21 20c-2 0-3.5 1.6-3 3.5l2 7c.4 1.4 1.7 2.5 3 2.5h2l1-3.5 1 3.5h2c1.3 0 2.6-1.1 3-2.5l2-7c.5-1.9-1-3.5-3-3.5z"/>
    <circle cx="20" cy="22" r="2" fill="#1a2635"/>
    <circle cx="28" cy="22" r="2" fill="#1a2635"/>
  </svg>`;
}

function userBubble(text) {
  return `<div style="display:flex;justify-content:flex-end;margin-bottom:8px">
    <div style="max-width:260px;padding:9px 14px;border-radius:18px 18px 4px 18px;background:#3578F6">
      <span style="font:400 13px NotoSC,sans-serif;color:#fff">${text}</span>
    </div>
  </div>`;
}

function aiBubble(text, prog = 1) {
  const shown = prog < 1 ? text.slice(0, Math.floor(text.length * prog)) + '▌' : text;
  return `<div style="display:flex;justify-content:flex-start;margin-bottom:8px">
    <div style="width:28px;height:28px;border-radius:50%;background:#3578F6;margin-right:8px;flex-shrink:0;
      display:flex;align-items:center;justify-content:center">${whaleSvg(16)}</div>
    <div style="max-width:260px;padding:9px 14px;border-radius:18px 18px 18px 4px;background:#fff;border:1px solid #e8ecf0">
      <span style="font:400 13px NotoSC,sans-serif;color:#1a2635">${shown}</span>
    </div>
  </div>`;
}

// SVG icons for status bar
const icon_signal = c => `<svg width="16" height="12" viewBox="0 0 16 12"><rect x="0" y="8" width="3" height="4" rx="1" fill="${c}"/><rect x="4" y="5" width="3" height="7" rx="1" fill="${c}"/><rect x="8" y="2" width="3" height="10" rx="1" fill="${c}"/><rect x="12" y="0" width="3" height="12" rx="1" fill="${c}"/></svg>`;
const icon_wifi  = c => `<svg width="14" height="12" viewBox="0 0 14 12"><path d="M7 10.5a1 1 0 100-2 1 1 0 000 2z" fill="${c}"/><path d="M4 8.5C4.8 7.6 5.8 7 7 7s2.2.6 3 1.5" stroke="${c}" stroke-width="1.3" fill="none" stroke-linecap="round"/><path d="M1.5 6C3 4.3 4.9 3.3 7 3.3s4 1 5.5 2.7" stroke="${c}" stroke-width="1.3" fill="none" stroke-linecap="round"/></svg>`;
const icon_bat   = c => `<svg width="20" height="12" viewBox="0 0 20 12"><rect x="0" y="1" width="17" height="10" rx="2" stroke="${c}" stroke-width="1.2" fill="none"/><path d="M17.5 4v4" stroke="${c}" stroke-width="1.5" stroke-linecap="round"/><rect x="1.5" y="2.5" width="12" height="7" rx="1" fill="${c}"/></svg>`;

// ── Main phone assembly ───────────────────────────────────────────────────────
export function phoneFrame(screenHtml, opts = {}) {
  return desk() + phone(screenHtml, opts);
}
