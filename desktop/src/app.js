// Amar Live TV desktop – UI, remote-style keyboard/mouse navigation and state
'use strict';

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
const N = window.native;
const clamp = (v, a, b) => Math.min(Math.max(v, a), Math.max(a, b));
const debounce = (fn, ms) => { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; };
const throttle = (fn, ms) => { let last = 0; return (...a) => { const n = Date.now(); if (n - last >= ms) { last = n; fn(...a); } }; };

const S = {
  screen: 'intro',
  channels: [], byId: new Map(), epg: {}, dead: new Set(), epgUrls: [],
  list: [], cur: null, curIdx: 0, lastDir: 1, skipCount: 0, playCat: 'ALL', heroCh: null,
  focus: { z: 'list', i: 0 }, body: 'list', cat: 'ALL', query: '', setIdx: 0,
  zapDigits: '', zapTimer: null, bannerTimer: null, ctrlTimer: null, toastTimer: null,
  drawerOpen: false, drawerCat: 'ALL', drawerList: [], drawerFocus: 0, mgCat: 'ALL', mgIdx: 0,
  sleepMin: 0, sleepAt: 0, lastActivity: Date.now(), manualCheck: false, updateReady: false,
  latency: new Map(),
};

// ---------- players ----------
const mainVideo = $('#video');
$('#videoHost').appendChild(mainVideo);
const Main = new Player(mainVideo);

const previewVideo = document.createElement('video');
previewVideo.muted = true;
previewVideo.autoplay = true;
$('#heroVideoHost').appendChild(previewVideo);
const Preview = new Player(previewVideo);

// ---------- small helpers ----------
const setStatus = (t) => { $('#status').textContent = t; };
// Working links first, then the fastest to answer; dead links last.
const orderedStreams = (ch) => ({
  ...ch,
  streams: [...ch.streams].sort((a, b) =>
    (S.dead.has(a.url) ? 1 : 0) - (S.dead.has(b.url) ? 1 : 0) ||
    (S.latency.get(a.url) ?? Infinity) - (S.latency.get(b.url) ?? Infinity)),
});
const isOff = (c) => c.streams.every(s => S.dead.has(s.url));
const favList = () => Prefs.get('favorites').map(id => S.byId.get(id)).filter(Boolean);
const recentList = () => Prefs.get('recent').map(id => S.byId.get(id)).filter(Boolean);

function visible(catId) {
  let arr;
  if (catId === 'FAVORITES') arr = favList();
  else if (catId === 'RECENT') arr = recentList();
  else arr = S.channels.filter(c => c.cats.has(catId));
  const hidden = new Set(Prefs.get('hidden'));
  return arr.filter(c => !hidden.has(c.id) && !(Prefs.get('hideOffline') && isOff(c)));
}

function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.classList.remove('hidden');
  clearTimeout(S.toastTimer);
  S.toastTimer = setTimeout(() => t.classList.add('hidden'), 2600);
}

function splash(on, text) {
  const s = $('#splash');
  s.classList.toggle('hidden', !on);
  if (text) $('.splash-text', s).textContent = text;
}

function applyTheme() { document.body.style.filter = Prefs.get('nightMode') ? 'brightness(.8)' : ''; }
function applyWatermark() { $('#watermark').classList.toggle('hidden', !Prefs.get('watermark')); }
function applyAspect() {
  const a = Prefs.get('aspect');
  mainVideo.classList.toggle('fill', a === 'FILL');
  mainVideo.classList.toggle('zoom', a === 'ZOOM');
}

// ---------- screens ----------
function showScreen(name) {
  const prev = S.screen;
  if (prev === 'player' && name !== 'player') Main.stop();
  if (prev === 'home' && name !== 'home') { clearTimeout(previewT); Preview.stop(); $('#heroVideoHost').classList.remove('on'); }
  S.screen = name;
  ['home', 'player', 'settings', 'manage'].forEach(id => $('#' + id).classList.toggle('hidden', id !== name));
  if (name === 'settings') renderSettings();
  if (name === 'manage') renderManage();
}

// ---------- show / hide channels ----------
function manageList() {
  const all = S.channels.filter(c => S.mgCat === 'ALL' || c.cats.has(S.mgCat));
  return all;
}

function renderManage() {
  const hidden = new Set(Prefs.get('hidden'));
  const chips = CATS.filter(c => !c.special).map(c =>
    `<button class="pill${c.id === S.mgCat ? ' sel' : ''}" data-mgcat="${c.id}">${esc(tr(c.en, c.bn))}</button>`).join('');
  const list = manageList();
  S.mgIdx = clamp(S.mgIdx, 0, Math.max(0, list.length - 1));
  const rows = list.map((c, i) => {
    const off = hidden.has(c.id);
    return `<div class="item${i === S.mgIdx ? ' f' : ''}" data-mgid="${esc(c.id)}" data-idx="${i}">
      <span class="b-name">${esc(c.name)}</span>
      <span class="stext">${off ? '🚫 ' + esc(tr('Hidden', 'লুকানো')) : '👁 ' + esc(tr('Shown', 'দেখানো'))}</span></div>`;
  }).join('');
  $('#manage').innerHTML = `
    <div class="s-head">${esc(tr('Show / hide channels', 'চ্যানেল দেখা / লুকানো'))}</div>
    <div class="chips">${chips}</div>
    <div class="s-hint">${esc(tr('Enter or click a channel to hide or show it. Esc goes back.', 'চ্যানেলে Enter বা ক্লিক করে লুকান/দেখান। Esc দিয়ে ফিরে যান।'))}</div>
    <div class="mg-list">${rows || `<div class="row-title">${esc(tr('No channels in this group', 'এই গ্রুপে কোনো চ্যানেল নেই'))}</div>`}</div>
    <div class="btns"><button class="btn" data-mgback="1">← ${esc(tr('Back', 'ফিরে যান'))}</button></div>`;
  const el = $('#manage .mg-list .item.f');
  if (el) el.scrollIntoView({ block: 'nearest' });
}

function manageToggle(id) {
  const hidden = new Set(Prefs.get('hidden'));
  if (hidden.has(id)) hidden.delete(id); else hidden.add(id);
  Prefs.set('hidden', [...hidden]);
  renderManage();
}

function manageKey(e) {
  const k = e.key;
  const list = manageList();
  const ids = CATS.filter(c => !c.special).map(c => c.id);
  if (k === 'ArrowDown') S.mgIdx = Math.min(S.mgIdx + 1, Math.max(0, list.length - 1));
  else if (k === 'ArrowUp') S.mgIdx = Math.max(S.mgIdx - 1, 0);
  else if (k === 'ArrowRight' || k === 'ArrowLeft') {
    const i = (ids.indexOf(S.mgCat) + (k === 'ArrowRight' ? 1 : -1) + ids.length) % ids.length;
    S.mgCat = ids[i]; S.mgIdx = 0;
  } else if (k === 'Enter') { const ch = list[S.mgIdx]; if (ch) manageToggle(ch.id); return e.preventDefault(); }
  else if (k === 'Escape' || k === 'Backspace') { showScreen('settings'); return e.preventDefault(); }
  else return;
  e.preventDefault();
  renderManage();
}

function runIntro() {
  return new Promise(resolve => {
    const el = $('#intro');
    if (!Prefs.get('intro')) { el.classList.add('hidden'); resolve(); return; }
    if (Prefs.get('introSound')) {
      try { const a = new Audio('../assets/intro_sound.ogg'); a.volume = 0.7; a.play().catch(() => {}); } catch {}
    }
    let timer;
    const done = () => {
      clearTimeout(timer);
      document.removeEventListener('keydown', done, true);
      el.removeEventListener('click', done);
      el.classList.add('hidden');
      resolve();
    };
    document.addEventListener('keydown', done, true);
    el.addEventListener('click', done);
    setTimeout(() => el.classList.add('hit'), 2400);
    timer = setTimeout(done, 4300);
  });
}

// ---------- data loading ----------
async function loadAll() {
  setStatus(tr('Loading channels…', 'চ্যানেল লোড হচ্ছে…'));
  await loadLogos();
  const urls = `${Prefs.get('playlists')} ${Prefs.get('extra')}`.split(/\s+/).filter(u => /^https?:\/\//i.test(u));
  const got = await Promise.all([...new Set(urls)].map(async url => {
    const r = await N.fetchText(url);
    return r && r.ok ? { url, text: r.text } : null;
  }));
  const sources = got.filter(Boolean);
  if (!sources.length) {
    S.channels = []; S.byId = new Map();
    setStatus(tr('Could not load playlists — check the internet', 'প্লেলিস্ট লোড হয়নি — ইন্টারনেট দেখুন'));
    return false;
  }
  const built = buildChannels(sources);
  S.channels = built.channels;
  S.byId = new Map(S.channels.map(c => [c.id, c]));
  const extraEpg = Prefs.get('epgExtra').split(/\s+/).filter(u => /^https?:\/\//i.test(u));
  S.epgUrls = [...new Set([...built.epg, ...DEFAULT_EPG, ...extraEpg])];
  setStatus(`${S.channels.length} ${tr('channels', 'টি চ্যানেল')}`);
  return true;
}

async function checkHealth() {
  if (!S.channels.length) return;
  const seen = new Map();
  S.channels.forEach(c => c.streams.forEach(s => { if (!seen.has(s.url)) seen.set(s.url, s); }));
  const all = [...seen.values()];
  N.setStreamHeaders(all);
  setStatus(tr('Checking links…', 'লিংক যাচাই হচ্ছে…'));
  try {
    const res = (await N.checkStreams(all)) || {};
    S.dead = new Set(res.dead || []);
    S.latency = new Map(Object.entries(res.latency || {}));
  } catch {}
  setStatus(`${S.channels.length} ${tr('channels', 'টি চ্যানেল')} · ${S.dead.size} ${tr('links offline', 'লিংক বন্ধ')}`);
  renderHome();
}

async function loadEpg() {
  if (!S.channels.length) return;
  try {
    const out = await N.loadEpg(S.epgUrls, S.channels.map(c => ({ id: c.id, tvgId: c.tvgId, norm: c.norm })));
    S.epg = out || {};
    renderHome();
    if (S.heroCh) renderHero(S.heroCh);
    if (S.screen === 'player') showBanner(2500);
  } catch {}
}

// ---------- home ----------
// Three zones: the top bar, the category rail (left) and the channel list (middle).
// The right-hand preview follows whichever channel has focus.
const TOP_IDS = ['search', 'btnLang', 'btnRefresh'];
const itemsOf = (z) => z === 'top' ? TOP_IDS.map(id => document.getElementById(id))
  : z === 'menu' ? $$('#menu .mi') : z === 'rail' ? $$('#rail .cat') : $$('#list .ch');
const currentEl = () => itemsOf(S.focus.z)[S.focus.i] || null;
const catIndex = () => Math.max(0, CATS.findIndex(c => c.id === S.cat));

function markFocus(el) {
  $$('.f').forEach(x => x.classList.remove('f'));
  if (el) { el.classList.add('f'); el.scrollIntoView({ block: 'nearest', inline: 'nearest' }); }
}

// Call with no arguments to keep the current focus (used after a re-render).
function focusHome(z, i, quiet) {
  if (!z) { z = S.focus.z; i = S.focus.i; }
  let els = itemsOf(z);
  if (!els.length) { z = 'top'; i = 0; els = itemsOf(z); }
  i = clamp(i ?? 0, 0, els.length - 1);
  S.focus = { z, i };
  if (z !== 'top') S.body = z;
  const el = els[i];
  markFocus(el);
  if (el && el.classList.contains('ch')) {
    const ch = S.byId.get(el.dataset.id);
    renderHero(ch);
    if (!quiet) schedulePreview(ch);
  }
}

function homeMove(dr, dc) {
  const { z, i } = S.focus;
  if (z === 'top') {
    if (dc) return focusHome('top', clamp(i + dc, 0, TOP_IDS.length - 1));
    if (dr > 0) return focusHome('list', 0);
    return;
  }
  if (z === 'menu') {
    if (dc > 0) return focusHome('rail', catIndex());
    if (dr) return focusHome('menu', i + dr);
    return;
  }
  if (z === 'rail') {
    if (dc < 0) return focusHome('menu', 0);
    if (dc > 0) return focusHome('list', 0);
    return focusHome('rail', i + dr);
  }
  if (dc < 0) return focusHome('rail', catIndex());
  if (dc) return;
  if (dr < 0 && i === 0) return focusHome('top', 0);
  focusHome('list', i + dr);
}

function focusEl(el) {
  for (const z of ['top', 'rail', 'list']) {
    const i = itemsOf(z).indexOf(el);
    if (i >= 0) return focusHome(z, i);
  }
}

function focusCardById(id) {
  const find = () => $$('#list .ch').find(c => c.dataset.id === id);
  let el = find();
  if (!el) { S.cat = 'ALL'; renderHome(); el = find(); }
  if (el) focusEl(el); else focusHome('list', 0);
}

function pickCat(id) {
  S.cat = id;
  renderHome();
  focusHome('list', 0, true);
}

let previewT = null;
function schedulePreview(ch) {
  clearTimeout(previewT);
  $('#heroVideoHost').classList.remove('on');
  if (!ch || !Prefs.get('preview')) { Preview.stop(); return; }
  previewT = setTimeout(() => Preview.load(orderedStreams(ch)), 650);
}

function renderHero(ch) {
  S.heroCh = ch || null;
  const hi = $('#heroInfo'), logo = $('#heroLogo');
  if (!ch) { hi.innerHTML = ''; return; }
  const [now, next] = nowNext(S.epg[ch.id]);
  if (ch.logo) { logo.src = ch.logo; logo.style.display = ''; } else { logo.style.display = 'none'; }
  const fmt = (t) => new Date(t).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', hour12: false });
  const frac = now ? clamp((Date.now() - now.start) / Math.max(1, now.stop - now.start), 0, 1) : 0;
  const fav = Prefs.get('favorites').includes(ch.id);
  hi.innerHTML = `
    <div class="h-label">${esc(tr('Now Playing', 'এখন চলছে'))}</div>
    <div class="h-now">${esc(now ? now.title : ch.name)}</div>
    <div class="h-desc">${esc(now && now.desc ? now.desc : (now ? '' : tr('Live now', 'এখন লাইভ')))}</div>
    ${now ? `<div class="h-bar"><i style="width:${(frac * 100).toFixed(1)}%"></i></div><div class="h-time">${esc(fmt(now.start) + ' – ' + fmt(now.stop))}</div>` : ''}
    ${next ? `<div class="h-next">${esc(tr('Next: ', 'এরপর: ') + next.title)}</div>` : ''}
    <div class="h-actions">
      <button class="h-watch" data-act="watch">▶ ${esc(tr('Watch', 'দেখুন'))}</button>
      <button class="h-fav${fav ? ' on' : ''}" data-act="fav" title="${esc(tr('Favourite', 'ফেভারিট'))}">★</button>
    </div>`;
}

function rowHTML(c, cat) {
  const [now] = nowNext(S.epg[c.id]);
  const badges = [/4K/i.test(c.name) && '4K', /\bHD\b/i.test(c.name) && 'HD', now && 'EPG'].filter(Boolean)
    .map(b => `<span class="badge">${b}</span>`).join('');
  const off = isOff(c);
  const fav = Prefs.get('favorites').includes(c.id);
  const logo = c.logo
    ? `<img src="${esc(c.logo)}" alt="" onerror="this.remove()">`
    : `<span class="initial" style="background:hsl(${hueOf(c.name)} 45% 28%)">${esc(c.name.slice(0, 1).toUpperCase())}</span>`;
  return `<div class="ch${off ? ' off' : ''}" data-id="${esc(c.id)}" data-cat="${esc(cat)}">
    <div class="ch-logo">${logo}</div>
    <div class="ch-text">
      <div class="ch-name">${esc(c.name)}</div>
      <div class="ch-badges">${badges}</div>
      <div class="ch-now">${esc(now ? now.title : catText(c).split(' · ')[0])}</div>
    </div>
    ${fav ? '<span class="c-star">★</span>' : ''}
  </div>`;
}

const MENU = [
  { act: 'home', en: 'Home', bn: 'হোম', cat: 'ALL', icon: '⌂' },
  { act: 'fav', en: 'Favorites', bn: 'প্রিয়', cat: 'FAVORITES', icon: '★' },
  { act: 'movies', en: 'Movies', bn: 'মুভি', cat: 'MOVIES', icon: '▶' },
  { act: 'search', en: 'Search', bn: 'খুঁজুন', icon: '⌕' },
  { act: 'settings', en: 'Settings', bn: 'সেটিংস', icon: '⚙' },
];
function renderMenu() {
  $('#menuLabel').textContent = tr('MENU', 'মেনু');
  $('#menuItems').innerHTML = MENU.map(m => `<button class="mi${m.cat && m.cat === S.cat && !S.query ? ' sel' : ''}" data-act="${m.act}"><span class="mi-bar"></span><span class="mi-ic">${m.icon}</span><span>${esc(tr(m.en, m.bn))}</span></button>`).join('');
}
function menuAct(act) {
  if (act === 'home') { $('#search').value = ''; S.query = ''; return pickCat('ALL'); }
  if (act === 'fav') { $('#search').value = ''; S.query = ''; return pickCat('FAVORITES'); }
  if (act === 'movies') { $('#search').value = ''; S.query = ''; return pickCat('MOVIES'); }
  if (act === 'search') return topAct('search');
  if (act === 'settings') showScreen('settings');
}

function renderHome() {
  const q = S.query.trim().toLowerCase();
  $('#rail').innerHTML = `<div class="rail-label">${esc(tr('Categories', 'ক্যাটাগরি'))}</div>` + CATS.map(c =>
    `<button class="cat${!q && c.id === S.cat ? ' sel' : ''}" data-cat="${c.id}"><span>${esc(tr(c.en, c.bn))}</span><b>${visible(c.id).length}</b></button>`).join('');
  let list, cat;
  if (q) {
    const key = normName(q);
    list = S.channels.filter(c => c.name.toLowerCase().includes(q) || (key && c.norm.includes(key)));
    cat = 'SEARCH';
  } else {
    list = visible(S.cat);
    cat = S.cat;
  }
  $('#list').innerHTML = list.length
    ? list.slice(0, 800).map(c => rowHTML(c, cat)).join('')
    : `<div class="empty">${esc(S.channels.length ? tr('Nothing here', 'এখানে কিছু নেই') : tr('No channels yet — add a playlist in Settings', 'এখনও চ্যানেল নেই — সেটিংসে প্লেলিস্ট যোগ করুন'))}</div>`;
  const catObj = CATS.find(c => c.id === cat);
  const title = q ? tr('Search results', 'খোঁজার ফল') : (catObj ? tr(catObj.en, catObj.bn) : '');
  $('#listTitle').textContent = `${title}  ·  ${list.length}`;
  renderMenu();
  focusHome(null, null, true);
}

function renderAll() {
  applyTheme();
  $('#btnLang').textContent = Prefs.get('bangla') ? 'EN' : 'বাংলা';
  $('#search').placeholder = tr('Search channels', 'চ্যানেল খুঁজুন');
  renderHome();
  renderHero(S.heroCh);
  if (S.screen === 'settings') renderSettings();
  if (S.drawerOpen) renderDrawer();
}

function topAct(id) {
  if (id === 'search') { $('#search').focus(); return; }
  if (id === 'btnLang') { Prefs.set('bangla', !Prefs.get('bangla')); renderAll(); return; }
  if (id === 'btnRefresh') {
    loadAll().then(ok => { if (ok) { renderAll(); checkHealth(); loadEpg(); } else renderAll(); });
    return;
  }
  if (id === 'btnSettings') showScreen('settings');
}

function activateFocus() {
  const el = currentEl();
  if (!el) return;
  if (el.classList.contains('ch')) play(S.byId.get(el.dataset.id), el.dataset.cat);
  else if (el.classList.contains('cat')) pickCat(el.dataset.cat);
  else if (el.classList.contains('mi')) menuAct(el.dataset.act);
  else topAct(el.id);
}

function homeKey(e) {
  const k = e.key;
  if (k === 'ArrowUp') homeMove(-1, 0);
  else if (k === 'ArrowDown') homeMove(1, 0);
  else if (k === 'ArrowLeft') homeMove(0, -1);
  else if (k === 'ArrowRight') homeMove(0, 1);
  else if (k === 'Enter') activateFocus();
  else if (k === '/') topAct('search');
  else if (k === 'f' || k === 'F' || k === 's' || k === 'S') {
    const el = currentEl();
    if (el && el.classList.contains('ch')) toggleFav(S.byId.get(el.dataset.id));
  } else return;
  e.preventDefault();
}

// ---------- player ----------
function play(ch, cat) {
  if (!ch) return;
  if (cat !== undefined) cat = CATS.some(c => c.id === cat) ? cat : 'ALL';
  if (cat !== undefined || !S.list.includes(ch)) {
    S.playCat = cat || 'ALL';
    S.list = visible(S.playCat);
    if (!S.list.includes(ch)) S.list.unshift(ch);
  }
  S.skipCount = 0;
  if (S.screen !== 'player') showScreen('player');
  EvenAudio.init(mainVideo);
  EvenAudio.resume();
  applyAspect();
  tune(ch);
  toggleControls(false);
}

function tune(ch) {
  S.cur = ch;
  S.curIdx = S.list.indexOf(ch);
  Main.load(orderedStreams(ch));
  rememberRecent(ch);
  Prefs.set('last', ch.id);
  showBanner();
  if (!$('#controls').classList.contains('hidden')) renderControls();
}

function zap(dir) {
  if (!S.list.length) return;
  S.lastDir = dir;
  S.curIdx = (S.curIdx + dir + S.list.length) % S.list.length;
  tune(S.list[S.curIdx]);
}

function digit(d) {
  S.zapDigits = (S.zapDigits + d).slice(-4);
  const el = $('#zap');
  el.textContent = S.zapDigits;
  el.classList.remove('hidden');
  clearTimeout(S.zapTimer);
  S.zapTimer = setTimeout(() => {
    const n = parseInt(S.zapDigits, 10);
    S.zapDigits = '';
    el.classList.add('hidden');
    const ch = S.channels.find(c => c.number === n);
    if (!ch) return;
    if (!S.list.includes(ch)) { S.list = visible('ALL'); if (!S.list.includes(ch)) S.list.unshift(ch); }
    tune(ch);
  }, 1100);
}

function showBanner(ms = 3500) {
  const ch = S.cur;
  if (!ch) return;
  const b = $('#banner');
  const [now, next] = nowNext(S.epg[ch.id]);
  const fmt = (t) => new Date(t).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', hour12: false });
  const time = now ? `${fmt(now.start)} – ${fmt(now.stop)}` : '';
  const n = S.list.length;
  const prev = n > 1 ? S.list[(S.curIdx - 1 + n) % n] : null;
  const nxt = n > 1 ? S.list[(S.curIdx + 1) % n] : null;
  const fav = Prefs.get('favorites').includes(ch.id);
  b.innerHTML = `
    <div class="bn-top">
      <span class="live-chip">${esc(tr('LIVE', 'লাইভ'))}</span>
      <span class="bn-num">${esc(String(ch.number || '').padStart(3, '0'))}</span>
      <span class="bn-clock">${esc(fmt(Date.now()))}</span>
    </div>
    <div class="bn-name">${esc(ch.name)}</div>
    <div class="bn-prog">${esc(now ? now.title : tr('No programme info', 'অনুষ্ঠানের তথ্য নেই'))}</div>
    ${time ? `<div class="bn-time">${esc(time)}</div>` : ''}
    ${next ? `<div class="bn-next">${esc(tr('Next: ', 'এরপর: ') + next.title)}</div>` : ''}
    <div class="bn-row">
      <div class="bn-side">${prev ? '◀ ' + esc(prev.name) : ''}</div>
      <div class="bn-ctrl">
        <button class="bn-btn" data-act="prev">◀◀</button>
        <button class="bn-btn big" data-act="pause">${mainVideo.paused ? '▶' : '❚❚'}</button>
        <button class="bn-btn" data-act="next">▶▶</button>
      </div>
      <div class="bn-side bn-r">
        <button class="bn-btn${fav ? ' gold' : ''}" data-act="fav">★</button>
        <button class="bn-btn" data-act="options">⚙</button>
      </div>
    </div>
    <div class="bn-row"><div class="bn-side">${nxt ? esc(nxt.name) + ' ▶' : ''}</div></div>
    <div class="bn-hint">${esc(tr('← → channel  ·  ↑ ↓ channel list  ·  Space pause', '← → চ্যানেল  ·  ↑ ↓ চ্যানেল তালিকা  ·  স্পেস বিরতি'))}</div>`;
  b.classList.remove('hidden');
  clearTimeout(S.bannerTimer);
  S.bannerTimer = setTimeout(() => b.classList.add('hidden'), ms);
}

function setPStatus(text) {
  const p = $('#pStatus');
  p.textContent = text;
  p.classList.toggle('hidden', !text);
}

function onDead(ch) {
  ch.streams.forEach(s => S.dead.add(s.url));
  if (ch !== S.cur) return;
  if (Prefs.get('autoSkip') && S.skipCount < S.list.length) {
    S.skipCount++;
    toast(tr('Channel offline — skipping', 'চ্যানেল বন্ধ — এড়িয়ে যাচ্ছি'));
    zap(S.lastDir || 1);
  } else {
    setPStatus(tr('This channel is offline right now', 'এই চ্যানেলটি এখন বন্ধ'));
  }
}

function togglePause() {
  const paused = Main.togglePause();
  toast(paused ? tr('Paused', 'বিরতি') : tr('Playing', 'চলছে'));
  if (!$('#controls').classList.contains('hidden')) renderControls();
}

function toggleMute() {
  mainVideo.muted = !mainVideo.muted;
  toast(mainVideo.muted ? tr('Muted', 'মিউট') : tr('Sound on', 'সাউন্ড চালু'));
  if (!$('#controls').classList.contains('hidden')) renderControls();
}

function cycleAspect() {
  const list = ['FIT', 'FILL', 'ZOOM'];
  Prefs.set('aspect', list[(list.indexOf(Prefs.get('aspect')) + 1) % list.length]);
  applyAspect();
  toast(`${tr('Picture size', 'ছবির আকার')}: ${Prefs.get('aspect')}`);
  if (!$('#controls').classList.contains('hidden')) renderControls();
}

function toggleFav(ch) {
  if (!ch) return;
  const f = Prefs.get('favorites').slice();
  const i = f.indexOf(ch.id);
  if (i >= 0) f.splice(i, 1); else f.unshift(ch.id);
  Prefs.set('favorites', f);
  toast(i >= 0 ? tr('Removed from favorites', 'প্রিয় থেকে সরানো হয়েছে') : tr('Added to favorites ★', 'প্রিয়তে যোগ হয়েছে ★'));
  if (S.screen === 'home') renderHome();
  if (S.screen === 'player' && !$('#controls').classList.contains('hidden')) renderControls();
}

function rememberRecent(ch) {
  const r = [ch.id, ...Prefs.get('recent').filter(x => x !== ch.id)].slice(0, 40);
  Prefs.set('recent', r);
}

function goHome() {
  closeDrawer();
  toggleInfo(false);
  showScreen('home');
  renderHome();
  if (S.cur) focusCardById(S.cur.id);
}

function toggleControls(force) {
  const c = $('#controls');
  const show = force === undefined ? c.classList.contains('hidden') : force;
  c.classList.toggle('hidden', !show);
  clearTimeout(S.ctrlTimer);
  if (show) {
    renderControls();
    S.ctrlTimer = setTimeout(() => c.classList.add('hidden'), 4500);
  }
}

function renderControls() {
  const fav = S.cur && Prefs.get('favorites').includes(S.cur.id);
  const paused = Main.v.paused;
  $('#controls').innerHTML = `<div class="btns">
    <button class="btn" data-act="prev">⏮ ${esc(tr('Prev', 'আগের'))}</button>
    <button class="btn" data-act="pause">${paused ? '▶ ' + esc(tr('Play', 'চালু')) : '⏸ ' + esc(tr('Pause', 'বিরতি'))}</button>
    <button class="btn" data-act="rew">⏪ 10s</button>
    <button class="btn" data-act="live">● ${esc(tr('Live', 'লাইভ'))}</button>
    <button class="btn" data-act="next">⏭ ${esc(tr('Next', 'পরে'))}</button>
    <button class="btn${fav ? ' sel' : ''}" data-act="fav">★ ${esc(tr('Favorite', 'প্রিয়'))}</button>
    <button class="btn" data-act="aspect">▢ ${esc(Prefs.get('aspect'))}</button>
    <button class="btn" data-act="mute">${mainVideo.muted ? '🔇' : '🔊'}</button>
    <button class="btn" data-act="channels">☰ ${esc(tr('Channels', 'চ্যানেল'))}</button>
    <button class="btn" data-act="home">⌂ ${esc(tr('Home', 'হোম'))}</button>
  </div>`;
}

function playerAct(act) {
  switch (act) {
    case 'prev': zap(-1); break;
    case 'next': zap(1); break;
    case 'pause': togglePause(); break;
    case 'rew': Main.seekBy(-10); break;
    case 'live': Main.goLive(); toast(tr('Live', 'লাইভ')); break;
    case 'fav': toggleFav(S.cur); break;
    case 'aspect': cycleAspect(); break;
    case 'mute': toggleMute(); break;
    case 'channels': openDrawer(); return;
    case 'home': goHome(); return;
  }
  toggleControls(true);
}

function toggleInfo(force) {
  const p = $('#info');
  const show = force === undefined ? p.classList.contains('hidden') : force;
  if (!show) { p.classList.add('hidden'); return; }
  const ch = S.cur;
  if (!ch) return;
  const [now] = nowNext(S.epg[ch.id]);
  const i = Main.info();
  const upcoming = (S.epg[ch.id] || []).filter(x => x.start > Date.now()).slice(0, 4);
  p.innerHTML = `
    <div class="s-head">${esc(ch.name)}</div>
    <div class="il">
      <div><b>${esc(tr('Channel', 'চ্যানেল'))}</b> ${ch.number} · ${esc(catText(ch))}</div>
      <div><b>${esc(tr('Now', 'এখন'))}</b> ${esc(now ? now.title : '—')} ${now ? `<small>${hm(now.start)}–${hm(now.stop)}</small>` : ''}</div>
      ${upcoming.map(x => `<div><b>${hm(x.start)}</b> ${esc(x.title)}</div>`).join('')}
      <div><b>${esc(tr('Stream', 'স্ট্রিম'))}</b> ${ch.streams.length} ${esc(tr('link(s)', 'লিংক'))} · ${esc(i.kind || '')} · ${i.w || 0}×${i.h || 0}</div>
      <div><b>${esc(tr('Keys', 'কী'))}</b> ← → ${esc(tr('channel', 'চ্যানেল'))} · ↑ ${esc(tr('list', 'তালিকা'))} · Space ${esc(tr('pause', 'বিরতি'))} · R ${esc(tr('rewind', 'রিওয়াইন্ড'))} · G ${esc(tr('live', 'লাইভ'))} · S ${esc(tr('favorite', 'প্রিয়'))} · A ${esc(tr('aspect', 'আকার'))} · M ${esc(tr('mute', 'মিউট'))} · F ${esc(tr('fullscreen', 'ফুলস্ক্রিন'))} · Esc ${esc(tr('back', 'ফিরে যান'))}</div>
    </div>`;
  p.classList.remove('hidden');
}

// ---------- channel drawer ----------
function openDrawer() {
  S.drawerOpen = true;
  S.drawerCat = S.playCat || 'ALL';
  S.drawerList = visible(S.drawerCat);
  S.drawerFocus = Math.max(0, S.drawerList.indexOf(S.cur));
  renderDrawer();
  $('#drawer').classList.remove('hidden');
}

function closeDrawer() {
  S.drawerOpen = false;
  $('#drawer').classList.add('hidden');
}

function renderDrawer() {
  const d = $('#drawer');
  const cats = CATS.map(c => `<button class="pill${c.id === S.drawerCat ? ' sel' : ''}" data-cat="${c.id}">${esc(tr(c.en, c.bn))}</button>`).join('');
  const total = S.drawerList.length;
  const start = clamp(S.drawerFocus - 60, 0, Math.max(0, total - 120));
  const items = S.drawerList.slice(start, start + 120).map((c, i) => {
    const idx = start + i;
    const [now] = nowNext(S.epg[c.id]);
    return `<div class="item${idx === S.drawerFocus ? ' f' : ''}" data-idx="${idx}">
      <span class="n">${c.number}</span><span class="b-name">${esc(c.name)}</span><span class="b-sub">${esc(now ? now.title : '')}</span>
    </div>`;
  }).join('');
  d.innerHTML = `<div class="s-head">${esc(tr('Channels', 'চ্যানেল'))} <small>${total}</small></div>
    <div class="cats">${cats}</div><div class="chs">${items || `<div class="s-hint">${esc(tr('No channels in this group', 'এই গ্রুপে চ্যানেল নেই'))}</div>`}</div>`;
  const f = d.querySelector('.item.f');
  if (f) f.scrollIntoView({ block: 'nearest' });
}

function drawerKey(e) {
  const k = e.key;
  const ids = CATS.map(c => c.id);
  if (k === 'ArrowDown') S.drawerFocus = Math.min(S.drawerFocus + 1, Math.max(0, S.drawerList.length - 1));
  else if (k === 'ArrowUp') S.drawerFocus = Math.max(S.drawerFocus - 1, 0);
  else if (k === 'ArrowLeft' || k === 'ArrowRight') {
    const i = (ids.indexOf(S.drawerCat) + (k === 'ArrowRight' ? 1 : -1) + ids.length) % ids.length;
    S.drawerCat = ids[i];
    S.drawerList = visible(S.drawerCat);
    S.drawerFocus = 0;
  } else if (k === 'Enter') {
    const ch = S.drawerList[S.drawerFocus];
    closeDrawer();
    if (ch) play(ch, S.drawerCat);
    return e.preventDefault();
  } else if (k === 'Escape' || k === 'Backspace') {
    closeDrawer();
    return e.preventDefault();
  } else return;
  e.preventDefault();
  renderDrawer();
}

// ---------- settings ----------
function settingsFocus(i) {
  const items = $$('#settings [data-act], #settings .s-in');
  if (!items.length) return;
  S.setIdx = clamp(i, 0, items.length - 1);
  items.forEach(x => x.classList.remove('f'));
  const el = items[S.setIdx];
  el.classList.add('f');
  el.scrollIntoView({ block: 'nearest' });
}

function renderSettings() {
  const P = Prefs;
  const on = v => (v ? tr('On', 'চালু') : tr('Off', 'বন্ধ'));
  const row = (act, label, val) => `<div class="item" data-act="${act}"><span class="b-name">${esc(label)}</span><span class="stext">${esc(val)}</span></div>`;
  const field = (id, label, val) => `<div class="s-hint">${esc(label)}</div><input class="s-in" id="${id}" value="${esc(val)}" spellcheck="false" autocomplete="off">`;
  $('#settings').innerHTML = `
    <div class="s-head">${esc(tr('Settings', 'সেটিংস'))}</div>
    <div class="s-sec">${esc(tr('Playback', 'প্লেব্যাক'))}</div>
    ${row('quality', tr('Quality', 'কোয়ালিটি'), P.get('quality') === 'AUTO' ? 'Auto' : P.get('quality') + 'p')}
    ${row('aspect', tr('Picture size', 'ছবির আকার'), P.get('aspect'))}
    ${row('evenVolume', tr('Even volume', 'সমান ভলিউম'), on(P.get('evenVolume')))}
    ${row('sleep', tr('Sleep timer', 'স্লিপ টাইমার'), S.sleepMin ? S.sleepMin + ' min' : tr('Off', 'বন্ধ'))}
    ${row('watermark', tr('Logo watermark', 'লোগো ওয়াটারমার্ক'), on(P.get('watermark')))}
    <div class="s-sec">${esc(tr('Channels', 'চ্যানেল'))}</div>
    ${row('manage', tr('Show / hide channels', 'চ্যানেল দেখা / লুকানো'), (P.get('hidden') || []).length + ' ' + tr('hidden', 'লুকানো'))}
    ${row('hideOffline', tr('Hide offline channels', 'অফলাইন চ্যানেল লুকান'), on(P.get('hideOffline')))}
    ${row('autoSkip', tr('Skip dead channels automatically', 'অচল চ্যানেল নিজে এড়িয়ে যান'), on(P.get('autoSkip')))}
    ${row('resumeLast', tr('Resume last channel on start', 'শুরুতে শেষ চ্যানেল'), on(P.get('resumeLast')))}
    ${row('preview', tr('Hover preview on home', 'হোমে হোভার প্রিভিউ'), on(P.get('preview')))}
    <div class="s-sec">${esc(tr('Look & feel', 'লুক ও ফিল'))}</div>
    ${row('lang', tr('Language', 'ভাষা'), P.get('bangla') ? 'বাংলা' : 'English')}
    ${row('nightMode', tr('Night mode', 'নাইট মোড'), on(P.get('nightMode')))}
    ${row('intro', tr('Opening animation', 'ওপেনিং অ্যানিমেশন'), on(P.get('intro')))}
    ${row('introSound', tr('Opening sound', 'ওপেনিং সাউন্ড'), on(P.get('introSound')))}
    <div class="s-sec">${esc(tr('Sources', 'সোর্স'))}</div>
    ${field('inPlaylists', tr('Playlist links (space separated)', 'প্লেলিস্ট লিংক (স্পেস দিয়ে)'), P.get('playlists'))}
    ${field('inExtra', tr('Your ISP or extra M3U link', 'আপনার ISP বা অতিরিক্ত M3U লিংক'), P.get('extra'))}
    ${field('inEpg', tr('Extra TV guide (XMLTV) links', 'অতিরিক্ত টিভি গাইড (XMLTV) লিংক'), P.get('epgExtra'))}
    <div class="btns">
      <button class="btn" data-act="reload">⟳ ${esc(tr('Reload channels', 'চ্যানেল রিলোড'))}</button>
      <button class="btn" data-act="recheck">✓ ${esc(tr('Re-check links', 'লিংক যাচাই'))}</button>
      <button class="btn" data-act="update">⬆ ${esc(tr('Check for update', 'আপডেট দেখুন'))}</button>
      <button class="btn" data-act="back">← ${esc(tr('Back', 'ফিরে যান'))}</button>
      <button class="btn" data-act="quit">⏻ ${esc(tr('Exit', 'বন্ধ করুন'))}</button>
    </div>`;
  settingsFocus(S.setIdx);
}

function settingsAct(act) {
  const P = Prefs;
  const cycle = (k, list) => P.set(k, list[(list.indexOf(P.get(k)) + 1) % list.length]);
  const flip = k => P.set(k, !P.get(k));
  switch (act) {
    case 'quality': cycle('quality', ['AUTO', '1080', '720', '480', '360']); Main.applyQuality(); break;
    case 'aspect': cycle('aspect', ['FIT', 'FILL', 'ZOOM']); applyAspect(); break;
    case 'evenVolume': flip('evenVolume'); EvenAudio.set(P.get('evenVolume')); break;
    case 'sleep': {
      const steps = [0, 15, 30, 60, 90];
      S.sleepMin = steps[(steps.indexOf(S.sleepMin) + 1) % steps.length];
      S.sleepAt = S.sleepMin ? Date.now() + S.sleepMin * 60e3 : 0;
      break;
    }
    case 'watermark': flip('watermark'); applyWatermark(); break;
    case 'hideOffline': case 'autoSkip': case 'resumeLast': case 'introSound': flip(act); break;
    case 'preview': flip('preview'); if (!P.get('preview')) Preview.stop(); break;
    case 'intro': flip('intro'); break;
    case 'nightMode': flip('nightMode'); applyTheme(); break;
    case 'lang': flip('bangla'); renderAll(); return;
    case 'reload':
      toast(tr('Reloading channels…', 'চ্যানেল রিলোড হচ্ছে…'));
      loadAll().then(ok => { if (ok) { renderAll(); checkHealth(); loadEpg(); } });
      break;
    case 'recheck': checkHealth(); break;
    case 'update':
      S.manualCheck = true;
      N.checkUpdate();
      toast(tr('Checking for updates…', 'আপডেট দেখা হচ্ছে…'));
      break;
    case 'manage': showScreen('manage'); return;
    case 'back': showScreen('home'); focusHome(); return;
    case 'quit': N.quit(); return;
    default: return;
  }
  renderSettings();
}

function settingsKey(e) {
  const k = e.key;
  if (k === 'ArrowDown') settingsFocus(S.setIdx + 1);
  else if (k === 'ArrowUp') settingsFocus(S.setIdx - 1);
  else if (k === 'Enter') {
    const el = $$('#settings [data-act], #settings .s-in')[S.setIdx];
    if (!el) return;
    if (el.classList.contains('s-in')) el.focus(); else settingsAct(el.dataset.act);
  } else if (k === 'Escape' || k === 'Backspace') { settingsAct('back'); }
  else return;
  e.preventDefault();
}

// ---------- input ----------
function onKey(e) {
  S.lastActivity = Date.now();
  $('#screensaver').classList.add('hidden');
  EvenAudio.resume();

  if (e.target && e.target.tagName === 'INPUT') {
    const k = e.key;
    if (S.screen === 'settings' && (k === 'ArrowDown' || k === 'ArrowUp')) {
      e.target.blur();
      settingsFocus(S.setIdx + (k === 'ArrowDown' ? 1 : -1));
      e.preventDefault();
      return;
    }
    if (k === 'Escape' || k === 'Enter') {
      e.target.blur();
      if (k === 'Enter') e.preventDefault();
      if (S.screen === 'home') focusHome(null, null, true);
      else if (S.screen === 'settings') settingsFocus(S.setIdx);
    }
    return;
  }

  if ((e.key === 'u' || e.key === 'U') && S.updateReady) { N.installUpdate(); return; }
  if (S.screen === 'home') homeKey(e);
  else if (S.screen === 'player') playerKey(e);
  else if (S.screen === 'settings') settingsKey(e);
  else if (S.screen === 'manage') manageKey(e);
}

function playerKey(e) {
  if (S.drawerOpen) { drawerKey(e); return; }
  const k = e.key;
  const infoOpen = !$('#info').classList.contains('hidden');
  const ctrlOpen = !$('#controls').classList.contains('hidden');
  switch (k) {
    case 'ArrowLeft': zap(-1); break;
    case 'ArrowRight': zap(1); break;
    case 'ArrowUp': case 'ArrowDown': openDrawer(); break;
    case 'Enter': toggleControls(); break;
    case ' ': togglePause(); break;
    case 'Escape': case 'Backspace':
      if (infoOpen) toggleInfo(false);
      else if (ctrlOpen) toggleControls(false);
      else goHome();
      break;
    case 'i': case 'I': toggleInfo(); break;
    case 'm': case 'M': toggleMute(); break;
    case 'f': case 'F': N.toggleFullscreen(); break;
    case 'a': case 'A': cycleAspect(); break;
    case 'r': case 'R': case 'MediaRewind': Main.seekBy(-10); break;
    case 'g': case 'G': case 'MediaFastForward': Main.goLive(); break;
    case 'n': case 'N': case 'MediaTrackNext': zap(1); break;
    case 'p': case 'P': case 'MediaTrackPrevious': zap(-1); break;
    case 's': case 'S': toggleFav(S.cur); break;
    case 'MediaPlayPause': togglePause(); break;
    default:
      if (/^[0-9]$/.test(k)) { digit(k); break; }
      return;
  }
  e.preventDefault();
}

function bindInput() {
  document.addEventListener('keydown', onKey, true);

  $('#listHead').addEventListener('click', e => {
    const b = e.target.closest('button, input');
    if (b) topAct(b.id);
  });
  $('#menu').addEventListener('click', e => {
    const b = e.target.closest('.mi');
    if (b) menuAct(b.dataset.act);
  });
  $('#heroInfo').addEventListener('click', e => {
    const b = e.target.closest('button');
    if (!b || !S.heroCh) return;
    if (b.dataset.act === 'watch') play(S.heroCh, S.cat);
    else if (b.dataset.act === 'fav') toggleFav(S.heroCh);
  });
  $('#banner').addEventListener('click', e => {
    const b = e.target.closest('[data-act]');
    if (!b) return;
    if (b.dataset.act === 'options') { toggleControls(true); return; }
    playerAct(b.dataset.act);
    showBanner();
  });
  $('#search').addEventListener('input', debounce(() => {
    S.query = $('#search').value;
    renderHome();
  }, 180));

  $('#list').addEventListener('click', e => {
    const row = e.target.closest('.ch');
    if (!row) return;
    focusEl(row);
    play(S.byId.get(row.dataset.id), row.dataset.cat);
  });
  $('#list').addEventListener('mousemove', e => {
    const row = e.target.closest('.ch');
    if (row && !row.classList.contains('f')) focusEl(row);
  });
  $('#rail').addEventListener('click', e => {
    const b = e.target.closest('.cat');
    if (b) pickCat(b.dataset.cat);
  });

  $('#controls').addEventListener('click', e => {
    const b = e.target.closest('[data-act]');
    if (b) playerAct(b.dataset.act);
  });
  $('#drawer').addEventListener('click', e => {
    const cat = e.target.closest('[data-cat]');
    if (cat) {
      S.drawerCat = cat.dataset.cat;
      S.drawerList = visible(S.drawerCat);
      S.drawerFocus = 0;
      renderDrawer();
      return;
    }
    const it = e.target.closest('[data-idx]');
    if (it) {
      const ch = S.drawerList[+it.dataset.idx];
      closeDrawer();
      play(ch, S.drawerCat);
    }
  });

  const pv = $('#player');
  pv.addEventListener('click', e => { if (!e.target.closest('#drawer, #controls')) toggleControls(); });
  pv.addEventListener('dblclick', e => { if (!e.target.closest('#drawer, #controls')) N.toggleFullscreen(); });
  pv.addEventListener('mousemove', throttle(() => { if (S.screen === 'player' && !S.drawerOpen) toggleControls(true); }, 900));
  let wheelAt = 0;
  pv.addEventListener('wheel', e => {
    if (S.drawerOpen || e.target.closest('#drawer')) return;
    const now = Date.now();
    if (now - wheelAt < 350) return;
    wheelAt = now;
    zap(e.deltaY > 0 ? 1 : -1);
  }, { passive: true });

  $('#settings').addEventListener('click', e => {
    const el = e.target.closest('[data-act]');
    if (el) settingsAct(el.dataset.act);
  });
  $('#manage').addEventListener('click', e => {
    const cat = e.target.closest('[data-mgcat]');
    if (cat) { S.mgCat = cat.dataset.mgcat; S.mgIdx = 0; renderManage(); return; }
    if (e.target.closest('[data-mgback]')) { showScreen('settings'); return; }
    const row = e.target.closest('[data-mgid]');
    if (row) { S.mgIdx = Number(row.dataset.idx) || 0; manageToggle(row.dataset.mgid); }
  });
  $('#settings').addEventListener('change', e => {
    const map = { inPlaylists: 'playlists', inExtra: 'extra', inEpg: 'epgExtra' };
    const key = map[e.target.id];
    if (!key) return;
    Prefs.set(key, e.target.value.trim());
    toast(tr('Saved. Press "Reload channels" to apply.', 'সেভ হয়েছে। প্রয়োগ করতে "চ্যানেল রিলোড" চাপুন।'));
  });

  $('#heroLogo').addEventListener('error', e => { e.target.style.display = 'none'; });
}

function tick() {
  const d = new Date();
  $('#clock').textContent = d.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
  $('.ss-clock').textContent = d.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  $('.ss-date').textContent = d.toLocaleDateString(Prefs.get('bangla') ? 'bn-BD' : 'en-US', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
  if (S.sleepAt && Date.now() >= S.sleepAt) {
    S.sleepAt = 0; S.sleepMin = 0;
    Main.pause();
    toast(tr('Sleep timer: playback paused', 'স্লিপ টাইমার: প্লেব্যাক বিরতি'));
  }
  if (S.screen === 'home' && Date.now() - S.lastActivity > 5 * 60e3) $('#screensaver').classList.remove('hidden');
}

// ---------- boot ----------
async function boot() {
  Main.on('connecting', ({ idx, total }) => setPStatus(tr('Connecting…', 'সংযুক্ত হচ্ছে…') + (idx ? ` · ${tr('backup', 'বিকল্প')} ${idx + 1}/${total}` : '')));
  Main.on('buffering', () => setPStatus(tr('Buffering…', 'বাফারিং…')));
  Main.on('playing', () => { setPStatus(''); S.skipCount = 0; });
  Main.on('dead', ch => onDead(ch));
  Preview.on('dead', () => {});
  Preview.on('playing', () => $('#heroVideoHost').classList.add('on'));

  if (N) {
    N.onUpdate(d => {
      if (!d) return;
      if (d.state === 'available') toast(tr('New version downloading…', 'নতুন ভার্সন ডাউনলোড হচ্ছে…'));
      if (d.state === 'downloaded') { S.updateReady = true; toast(tr('Update ready — press U to restart', 'আপডেট প্রস্তুত — U চাপুন')); }
      if (d.state === 'none' && S.manualCheck) { S.manualCheck = false; toast(tr('You are up to date', 'আপনি সর্বশেষ ভার্সনে আছেন')); }
    });
    N.onCheckProgress(d => setStatus(`${tr('Checking links', 'লিংক যাচাই')} ${d.done}/${d.total}`));
  }

  bindInput();
  tick();
  setInterval(tick, 1000);
  applyWatermark();
  applyTheme();

  const loading = loadAll();
  await runIntro();
  showScreen('home');
  splash(true, tr('Loading channels…', 'চ্যানেল লোড হচ্ছে…'));
  const ok = await loading;
  splash(false);
  renderAll();
  if (ok) {
    checkHealth();
    loadEpg();
    const last = Prefs.get('resumeLast') && S.byId.get(Prefs.get('last'));
    if (last) focusCardById(last.id);
  }
}

boot();
