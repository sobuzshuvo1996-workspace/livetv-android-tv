// Amar Live TV desktop – data layer (playlists, categories, settings)
'use strict';

const DEFAULT_PLAYLISTS = 'https://iptv-org.github.io/iptv/countries/bd.m3u https://iptv-org.github.io/iptv/countries/in.m3u';
const DEFAULT_EPG = ['https://epgshare01.online/epgshare01/epg_ripper_BD1.xml.gz', 'https://epgshare01.online/epgshare01/epg_ripper_IN1.xml.gz'];

const CATS = [
  { id: 'ALL', en: 'All channels', bn: 'সব চ্যানেল' },
  { id: 'FAVORITES', en: '★ Favorites', bn: '★ প্রিয়', special: true },
  { id: 'BANGLADESHI', en: 'Bangladeshi', bn: 'বাংলাদেশি' },
  { id: 'INDIAN', en: 'Indian', bn: 'ভারতীয়' },
  { id: 'SPORTS', en: 'Sports', bn: 'খেলা' },
  { id: 'NEWS', en: 'News', bn: 'সংবাদ' },
  { id: 'MOVIES', en: 'Movies', bn: 'মুভি' },
  { id: 'DRAMA_BD', en: 'Drama · Bangladeshi', bn: 'নাটক · বাংলাদেশি' },
  { id: 'DRAMA_IN', en: 'Drama · Indian', bn: 'নাটক · ভারতীয়' },
  { id: 'DRAMA_PK', en: 'Drama · Pakistani', bn: 'নাটক · পাকিস্তানি' },
  { id: 'ENTERTAINMENT', en: 'Entertainment', bn: 'বিনোদন' },
  { id: 'RECENT', en: 'Recent', bn: 'সাম্প্রতিক', special: true },
];

// ---------- settings ----------
const Prefs = {
  key: 'amarlivetv.prefs',
  defaults: {
    playlists: DEFAULT_PLAYLISTS, extra: '', epgExtra: '', bangla: false, quality: 'AUTO', aspect: 'FIT',
    hideOffline: true, autoSkip: true, resumeLast: true, preview: true, watermark: true, intro: true, introSound: true,
    evenVolume: true, nightMode: false, epg: true, volume: 1, favorites: [], recent: [], hidden: [], last: null,
  },
  data: {},
  load() { try { this.data = Object.assign({}, this.defaults, JSON.parse(localStorage.getItem(this.key) || '{}')); } catch { this.data = Object.assign({}, this.defaults); } },
  save() { localStorage.setItem(this.key, JSON.stringify(this.data)); },
  get(k) { return this.data[k]; },
  set(k, v) { this.data[k] = v; this.save(); },
};
Prefs.load();

const tr = (en, bn) => (Prefs.get('bangla') ? bn : en);
const catTitle = (id) => { const c = CATS.find(x => x.id === id); return c ? tr(c.en, c.bn) : id; };

// ---------- helpers ----------
const normName = (s) => (s || '').toLowerCase().replace(/\(.*?\)|\[.*?\]/g, '').replace(/[^a-z0-9ঀ-৿]/g, '');
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const pad3 = (n) => String(n).padStart(3, '0');
const hm = (ms) => new Date(ms).toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' });
function hueOf(s) { let h = 0; for (const ch of s || '') h = (h * 31 + ch.charCodeAt(0)) | 0; return Math.abs(h) % 360; }

// ---------- categories ----------
function words(list) { return new RegExp('(^|[^a-z0-9])(' + list.map(w => w.replace(/[.*+?^${}()|[\]\\&]/g, '\\$&')).join('|') + ')($|[^a-z0-9])'); }
const RX = {
  bd: words(['bangladesh', 'bangladeshi', 'bd', 'btv', 'btv world', 'btv news', 'sangsad', 'channel i', 'channel 9', 'channel 24', 'ntv', 'rtv', 'atn bangla', 'atn news', 'atn', 'ekattor', 'somoy', 'jamuna', 'independent', 'dbc', 'maasranga', 'deepto', 'duronto', 'gazi', 'gtv', 'nagorik', 'boishakhi', 'desh tv', 'mohona', 'bijoy', 'asian tv', 'sa tv', 'ekushey', 'etv', 'my tv', 'news24', 'bangla tv', 'bangla vision', 'banglavision', 'global tv', 'ananda tv', 'deshi', 't sports', 'nexus']),
  wb: words(['jalsha', 'star jalsha', 'zee bangla', 'colors bangla', 'sony aath', 'kolkata', 'abp ananda', 'news18 bangla', 'akash aath', 'sun bangla', 'enterr10 bangla', 'r plus', 'calcutta']),
  in: words(['india', 'indian', 'hindi', 'star plus', 'star bharat', 'star gold', 'star sports', 'zee', 'colors', 'sony', 'set', 'sab', 'aaj tak', 'ndtv', 'abp', 'republic', 'dd', 'doordarshan', 'tamil', 'telugu', 'kannada', 'malayalam', 'marathi', 'punjabi', 'gujarati', 'bhojpuri', 'sun tv', 'times now', 'india today', 'news18', 'zee news', 'b4u', 'and tv', 'zing', 'mtv india']),
  sports: words(['sport', 'sports', 'cricket', 'football', 'soccer', 't sports', 'ten', 'ten sports', 'ptv sports', 'willow', 'espn', 'bein', 'eurosport', 'fifa', 'nba', 'wwe', 'f1', 'golf', 'tennis', 'olympic', 'star sports', 'sony ten', 'sony six', 'a sports', 'fox sports', 'sky sports', 'dazn', 'racing']),
  news: words(['news', 'khobor', 'somoy', 'jamuna', 'ekattor', 'independent', 'dbc', 'atn news', 'news24', 'channel 24', 'aaj tak', 'ndtv', 'cnn', 'bbc', 'al jazeera', 'aljazeera', 'sky news', 'republic', 'abp', 'times now', 'india today', 'dw', 'france 24', 'euronews', 'cnbc', 'bloomberg', 'weather', 'sangsad', 'btv news']),
  movies: words(['movie', 'movies', 'cinema', 'cinemas', 'film', 'films', 'hbo', 'star movies', 'zee cinema', 'zee studio', 'sony pix', 'movies ok', 'mgm']),
  drama: words(['drama', 'dramas', 'natok', 'natak', 'serial', 'serials', 'tv serial', 'নাটক']),
  pk: words(['hum tv', 'hum sitaray', 'ary digital', 'ary zindagi', 'ary', 'geo entertainment', 'geo tv', 'har pal geo', 'express entertainment', 'express tv', 'tv one', 'pakistan', 'pakistani', 'urdu', 'ptv home', 'ptv']),
  ent: words(['entertainment', 'movie', 'movies', 'cinema', 'film', 'music', 'kids', 'cartoon', 'animation', 'drama', 'general', 'lifestyle', 'comedy', 'series', 'family', 'religious', 'documentary', 'culture', 'travel', 'cooking', 'classic']),
};
function categorize(name, group, country, tvgId, hint) {
  const n = name.toLowerCase(), g = group.toLowerCase(), text = n + ' | ' + g;
  const c = new Set(country.toLowerCase().split(/[,; ]/).map(s => s.trim()).filter(Boolean));
  const m = /\.([a-z]{2})(@|$)/.exec(tvgId.toLowerCase()); if (m) c.add(m[1]);
  if (!c.size && hint) c.add(hint);
  const r = new Set(['ALL']);
  if (c.has('bd')) r.add('BANGLADESHI');
  else if (c.has('in') || RX.wb.test(text)) r.add('INDIAN');
  else if (RX.bd.test(text)) r.add('BANGLADESHI');
  else if (RX.in.test(text)) r.add('INDIAN');
  if (RX.sports.test(text)) r.add('SPORTS');
  if (RX.news.test(text)) r.add('NEWS');
  if (RX.movies.test(text)) r.add('MOVIES');
  if (RX.drama.test(text) || g.includes('drama')) {
    if (c.has('pk') || RX.pk.test(text)) r.add('DRAMA_PK');
    else if (c.has('bd') || RX.bd.test(text)) r.add('DRAMA_BD');
    else if (c.has('in') || RX.wb.test(text) || RX.in.test(text)) r.add('DRAMA_IN');
  }
  if (RX.ent.test(g) || (!r.has('SPORTS') && !r.has('NEWS'))) r.add('ENTERTAINMENT');
  return r;
}
const primaryCat = (ch) => ['SPORTS', 'NEWS', 'MOVIES', 'DRAMA_BD', 'DRAMA_IN', 'DRAMA_PK', 'BANGLADESHI', 'INDIAN', 'ENTERTAINMENT'].find(x => ch.cats.has(x)) || 'ENTERTAINMENT';
const catText = (ch) => [...ch.cats].filter(x => x !== 'ALL').map(catTitle).join(' · ');

// ---------- playlist parsing ----------
function parsePlaylist(text) {
  const t = text.replace(/^﻿/, '').trim();
  const raws = [], epg = [];
  if (t.startsWith('[') || t.startsWith('{')) {
    try {
      let arr = JSON.parse(t); if (!Array.isArray(arr)) arr = arr.channels || arr.items || [];
      arr.forEach((o, i) => { const url = o.url || o.stream || o.link; if (url) raws.push({ name: o.name || 'Channel ' + (i + 1), url, logo: o.logo || null, group: o.group || o.category || '', country: o.country || '', tvgId: o.id || '', ua: o.userAgent || null, ref: o.referrer || null }); });
    } catch {}
    return { raws, epg };
  }
  const attrRe = /([A-Za-z0-9_-]+)="([^"]*)"/g;
  let cur = null, ua = null, ref = null, grp = null;
  for (const raw of t.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line) continue;
    if (/^#EXTM3U/i.test(line)) {
      let m; while ((m = attrRe.exec(line))) { const k = m[1].toLowerCase(); if (k === 'x-tvg-url' || k === 'url-tvg') m[2].split(',').map(s => s.trim()).filter(s => s.startsWith('http')).forEach(s => epg.push(s)); }
    } else if (/^#EXTINF/i.test(line)) {
      const a = {}; let m; while ((m = attrRe.exec(line))) a[m[1].toLowerCase()] = m[2];
      const lq = line.lastIndexOf('"'); const ci = lq >= 0 ? line.indexOf(',', lq) : line.indexOf(',');
      cur = { name: (ci >= 0 ? line.slice(ci + 1).trim() : '') || a['tvg-name'] || '', logo: a['tvg-logo'] || null, group: a['group-title'] || '', country: a['tvg-country'] || '', tvgId: a['tvg-id'] || '' };
      if (a['http-user-agent'] || a['user-agent']) ua = a['http-user-agent'] || a['user-agent'];
      if (a['http-referrer']) ref = a['http-referrer'];
    } else if (/^#EXTGRP:/i.test(line)) { grp = line.split(':').slice(1).join(':').trim();
    } else if (/^#EXTVLCOPT:/i.test(line)) {
      const opt = line.slice(11).trim(); const k = opt.split('=')[0].toLowerCase(); const v = opt.slice(opt.indexOf('=') + 1).trim();
      if (k === 'http-user-agent') ua = v; if (k === 'http-referrer' || k === 'http-referer') ref = v;
    } else if (!line.startsWith('#')) {
      let url = line;
      if (url.includes('|')) { const [u, opts] = url.split('|', 2); url = u; opts.split('&').forEach(kv => { const k = kv.split('=')[0].toLowerCase(), v = kv.slice(kv.indexOf('=') + 1); if (k === 'user-agent') ua = v; if (k === 'referer' || k === 'referrer') ref = v; }); }
      if (/^(https?|rtmp|rtsp):\/\//i.test(url)) {
        const c = cur || { name: '', logo: null, group: '', country: '', tvgId: '' };
        raws.push({ name: c.name || url.split('?')[0].replace(/\/$/, '').split('/').pop(), url, logo: c.logo, group: c.group || grp || '', country: c.country, tvgId: c.tvgId, ua, ref });
      }
      cur = null; ua = null; ref = null; grp = null;
    }
  }
  return { raws, epg };
}

let LOGOS = null;
async function loadLogos() {
  if (LOGOS) return LOGOS;
  // XHR, not fetch(): fetch() does not accept file:// URLs inside Electron.
  try {
    LOGOS = await new Promise((res, rej) => {
      const x = new XMLHttpRequest();
      x.open('GET', '../assets/logos.json');
      x.onload = () => { try { res(JSON.parse(x.responseText)); } catch (e) { rej(e); } };
      x.onerror = rej;
      x.send();
    });
  } catch { LOGOS = {}; }
  return LOGOS;
}
function fallbackLogo(tvgId, name) {
  if (!LOGOS) return null;
  if (tvgId) { const l = LOGOS['#' + tvgId.toLowerCase().split('@')[0]]; if (l) return l; }
  const n = normName(name);
  return LOGOS[n] || LOGOS[n.replace(/hd$/, '')] || LOGOS[n + 'tv'] || LOGOS[n.replace(/tv$/, '')] || null;
}

/** Merge all playlists: same name -> one channel with backup links. */
// "Somoy TV HD", "Somoy" and "Somoy (720p)" all give "somoy": one channel.
const QUALITY_WORDS = /\b(hd|fhd|uhd|sd|4k|hevc|h264|h265|backup|alt|tv)\b/g;
const channelNameKey = (s) => (s || '').toLowerCase().replace(/\(.*?\)|\[.*?\]/g, ' ').replace(QUALITY_WORDS, ' ').replace(/[^a-z0-9ঀ-৿]/g, '');

function buildChannels(sources) {
  const groups = new Map(), seen = new Set(), epg = new Set(), idToKey = new Map();
  for (const { url, text } of sources) {
    const hm = /countries\/([a-z]{2})\.m3u/i.exec(url || ''); const hint = hm ? hm[1].toLowerCase() : null;
    const p = parsePlaylist(text);
    p.epg.forEach(e => epg.add(e));
    for (const r of p.raws) {
      if (seen.has(r.url)) continue; seen.add(r.url);
      // Same tvg-id = same channel even when the name differs.
      const id = (r.tvgId || '').toLowerCase().split('@')[0].trim();
      const key = (id && idToKey.get(id)) || channelNameKey(r.name) || r.url;
      if (id && !idToKey.has(id)) idToKey.set(id, key);
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push({ r, hint });
    }
  }
  const channels = []; let n = 0;
  for (const list of groups.values()) {
    const f = list[0].r;
    const tvgId = (list.find(x => x.r.tvgId) || { r: { tvgId: '' } }).r.tvgId;
    const name = f.name.replace(/\s*\((\d{3,4}p|\d{3,4}i)\)/g, '').trim();
    channels.push({
      id: f.url, number: ++n, name, norm: normName(name), tvgId, group: f.group,
      logo: (list.find(x => x.r.logo) || { r: {} }).r.logo || fallbackLogo(tvgId, f.name),
      cats: categorize(f.name, list.map(x => x.r.group).join(';'), f.country, f.tvgId, list[0].hint),
      streams: list.map(x => ({ url: x.r.url, ua: x.r.ua, referrer: x.r.ref })),
    });
  }
  return { channels, epg: [...epg] };
}

function nowNext(list, t = Date.now()) {
  if (!list || !list.length) return [null, null];
  const i = list.findIndex(p => t >= p.start && t < p.stop);
  if (i >= 0) return [list[i], list[i + 1] || null];
  return [null, list.find(p => p.start > t) || null];
}
