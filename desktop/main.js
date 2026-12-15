// Amar Live TV – desktop (Windows) – main process
// Designed & developed by Sobuz Islam Shuvo
const { app, BrowserWindow, ipcMain, session, shell, Menu } = require('electron');
const path = require('path');
const zlib = require('zlib');

app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
let win;
// host -> { ua, referrer } for the channel being played
const hostHeaders = new Map();

function createWindow() {
  Menu.setApplicationMenu(null);
  win = new BrowserWindow({
    width: 1360, height: 800, minWidth: 900, minHeight: 560,
    backgroundColor: '#05110b',
    title: 'Amar Live TV',
    icon: path.join(__dirname, 'assets', 'icon.png'),
    autoHideMenuBar: true,
    show: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      webSecurity: false, // streams come from many servers without CORS headers
      backgroundThrottling: false,
    },
  });
  win.loadFile(path.join(__dirname, 'src', 'index.html'));
  win.once('ready-to-show', () => { win.maximize(); win.show(); });
  // never navigate away from the app; open external links in the browser
  win.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('file://')) { e.preventDefault(); shell.openExternal(url); } });
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
}

function setupHeaders() {
  session.defaultSession.webRequest.onBeforeSendHeaders({ urls: ['http://*/*', 'https://*/*'] }, (d, cb) => {
    try {
      const h = hostHeaders.get(new URL(d.url).host);
      const headers = d.requestHeaders;
      headers['User-Agent'] = (h && h.ua) || UA;
      if (h && h.referrer) { headers['Referer'] = h.referrer; headers['Origin'] = h.referrer.replace(/\/$/, ''); }
      else { delete headers['Origin']; }
      cb({ requestHeaders: headers });
    } catch { cb({ requestHeaders: d.requestHeaders }); }
  });
  session.defaultSession.webRequest.onHeadersReceived((d, cb) => {
    const h = d.responseHeaders || {};
    for (const k of Object.keys(h)) if (k.toLowerCase().startsWith('access-control-')) delete h[k];
    h['Access-Control-Allow-Origin'] = ['*'];
    h['Access-Control-Allow-Headers'] = ['*'];
    cb({ responseHeaders: h });
  });
}

async function fetchBuffer(url, { headers = {}, timeout = 20000 } = {}) {
  const ac = new AbortController();
  const t = setTimeout(() => ac.abort(), timeout);
  try {
    const r = await fetch(url, { headers: { 'User-Agent': UA, ...headers }, signal: ac.signal, redirect: 'follow' });
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return Buffer.from(await r.arrayBuffer());
  } finally { clearTimeout(t); }
}

async function fetchText(url, opts) {
  let b = await fetchBuffer(url, opts);
  if (b[0] === 0x1f && b[1] === 0x8b) b = zlib.gunzipSync(b);
  return b.toString('utf8');
}

// ---- is a stream alive? ----
async function probe(s) {
  if (!/^https?:/i.test(s.url)) return true;
  const ac = new AbortController();
  const t = setTimeout(() => ac.abort(), 8000);
  try {
    const headers = { 'User-Agent': s.ua || UA };
    if (s.referrer) headers['Referer'] = s.referrer;
    const r = await fetch(s.url, { headers, signal: ac.signal, redirect: 'follow' });
    if (!r.ok) return false;
    const type = (r.headers.get('content-type') || '').toLowerCase();
    const isPl = type.includes('mpegurl') || /\.m3u8/i.test(s.url);
    if (!isPl) { try { r.body && r.body.cancel(); } catch {} return true; }
    const reader = r.body.getReader();
    let text = '';
    while (text.length < 4096) {
      const { value, done } = await reader.read();
      if (done) break;
      text += Buffer.from(value).toString('utf8');
    }
    try { reader.cancel(); } catch {}
    return text.includes('#EXT');
  } catch (e) {
    return e && e.name === 'AbortError' ? null : false;
  } finally { clearTimeout(t); }
}

async function checkStreams(streams) {
  const dead = [];
  const latency = {};
  let i = 0, done = 0;
  const total = streams.length;
  async function worker() {
    while (i < streams.length) {
      const s = streams[i++];
      const t0 = Date.now();
      let ok = await probe(s);
      if (ok === null) ok = await probe(s);
      if (ok) latency[s.url] = Date.now() - t0;
      else dead.push(s.url);
      done++;
      if (done % 10 === 0 || done === total) win && win.webContents.send('check-progress', { done, total });
    }
  }
  await Promise.all(Array.from({ length: 24 }, worker));
  return { dead, latency };
}

// ---- XMLTV guide ----
function xmlDecode(s) {
  return s.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&amp;/g, '&');
}
function xmltvTime(s) {
  const m = /^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})\s*([+-]\d{4})?/.exec((s || '').trim());
  if (!m) return 0;
  const tz = m[7] || '+0000';
  const iso = `${m[1]}-${m[2]}-${m[3]}T${m[4]}:${m[5]}:${m[6]}${tz.slice(0, 3)}:${tz.slice(3)}`;
  return Date.parse(iso) || 0;
}
const norm = (s) => (s || '').toLowerCase().replace(/\(.*?\)|\[.*?\]/g, '').replace(/[^a-z0-9ঀ-৿]/g, '');

async function loadEpg(urls, channels) {
  const byTvg = new Map(), byName = new Map();
  for (const c of channels) {
    if (c.tvgId) byTvg.set(c.tvgId.toLowerCase().split('@')[0], c.id);
    if (!byName.has(c.norm)) byName.set(c.norm, c.id);
  }
  const now = Date.now(), from = now - 2 * 3600e3, to = now + 14 * 3600e3;
  const out = {};
  for (const url of [...new Set(urls)]) {
    let xml;
    try { xml = await fetchText(url, { timeout: 60000 }); } catch { continue; }
    const idMap = new Map();
    const chRe = /<channel\s+id="([^"]+)"[^>]*>([\s\S]*?)<\/channel>/g;
    let m;
    while ((m = chRe.exec(xml))) {
      const id = m[1];
      const low = id.toLowerCase().split('@')[0];
      let target = byTvg.get(low) || byName.get(norm(low.replace(/\.[a-z]{2}$/, '')));
      if (!target) {
        const dn = /<display-name[^>]*>([\s\S]*?)<\/display-name>/g; let d;
        while (!target && (d = dn.exec(m[2]))) target = byName.get(norm(xmlDecode(d[1])));
      }
      if (target) idMap.set(id, target);
    }
    const prRe = /<programme\s+([^>]*)>([\s\S]*?)<\/programme>/g;
    while ((m = prRe.exec(xml))) {
      const attrs = m[1];
      const cid = (/channel="([^"]+)"/.exec(attrs) || [])[1];
      const target = idMap.get(cid) || byTvg.get((cid || '').toLowerCase().split('@')[0]);
      if (!target) continue;
      const start = xmltvTime((/start="([^"]+)"/.exec(attrs) || [])[1]);
      const stop = xmltvTime((/stop="([^"]+)"/.exec(attrs) || [])[1]);
      if (!(stop > from && start < to && stop > start)) continue;
      const title = xmlDecode(((/<title[^>]*>([\s\S]*?)<\/title>/.exec(m[2]) || [])[1] || '').trim());
      if (!title) continue;
      const desc = xmlDecode(((/<desc[^>]*>([\s\S]*?)<\/desc>/.exec(m[2]) || [])[1] || '').trim()).slice(0, 300);
      (out[target] = out[target] || []).push({ start, stop, title, desc });
    }
  }
  for (const k of Object.keys(out)) {
    const seen = new Set();
    out[k] = out[k].filter(p => !seen.has(p.start) && seen.add(p.start)).sort((a, b) => a.start - b.start);
  }
  return out;
}

// ---- IPC ----
ipcMain.handle('fetch-text', async (_e, url) => { try { return { ok: true, text: await fetchText(url) }; } catch (e) { return { ok: false, error: String(e.message || e) }; } });
ipcMain.handle('check-streams', async (_e, streams) => checkStreams(streams));
ipcMain.handle('load-epg', async (_e, urls, channels) => { try { return await loadEpg(urls, channels); } catch { return {}; } });
ipcMain.on('set-stream-headers', (_e, list) => {
  hostHeaders.clear();
  for (const s of list || []) {
    try { if (s.ua || s.referrer) hostHeaders.set(new URL(s.url).host, { ua: s.ua, referrer: s.referrer }); } catch {}
  }
});
ipcMain.on('toggle-fullscreen', () => win && win.setFullScreen(!win.isFullScreen()));
ipcMain.on('set-fullscreen', (_e, v) => win && win.setFullScreen(!!v));
ipcMain.handle('is-fullscreen', () => !!(win && win.isFullScreen()));
ipcMain.handle('app-version', () => app.getVersion());
ipcMain.on('quit', () => app.quit());

// ---- updates (GitHub Releases) ----
let updater = null;
function setupUpdater() {
  try {
    updater = require('electron-updater').autoUpdater;
    updater.autoDownload = true;
    updater.on('update-available', (i) => win && win.webContents.send('update', { state: 'available', version: i.version }));
    updater.on('download-progress', (p) => win && win.webContents.send('update', { state: 'downloading', percent: Math.round(p.percent) }));
    updater.on('update-downloaded', (i) => win && win.webContents.send('update', { state: 'ready', version: i.version }));
    updater.on('update-not-available', () => win && win.webContents.send('update', { state: 'none' }));
    updater.on('error', () => win && win.webContents.send('update', { state: 'error' }));
    if (app.isPackaged) setTimeout(() => updater.checkForUpdates().catch(() => {}), 8000);
  } catch { updater = null; }
}
ipcMain.on('update-check', () => { if (updater && app.isPackaged) updater.checkForUpdates().catch(() => {}); else win && win.webContents.send('update', { state: 'none' }); });
ipcMain.on('update-install', () => { if (updater) updater.quitAndInstall(); });

if (!app.requestSingleInstanceLock()) app.quit();
else {
  app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
  app.whenReady().then(() => { setupHeaders(); createWindow(); setupUpdater(); });
  app.on('window-all-closed', () => app.quit());
}
