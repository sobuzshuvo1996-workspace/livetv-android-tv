// Amar Live TV desktop – playback engine
// HLS (hls.js), DASH (dash.js) and raw MPEG-TS (mpegts.js) with backup-link failover.
'use strict';

function kindOf(url) {
  const u = url.split('?')[0].toLowerCase();
  if (u.endsWith('.mpd')) return 'dash';
  if (u.includes('.m3u')) return 'hls';
  if (u.endsWith('.ts')) return 'ts';
  return 'auto';
}

class Player {
  constructor(el) {
    this.v = el;
    this.hls = null; this.dash = null; this.mts = null;
    this.ch = null; this.idx = 0; this.gen = 0; this.kind = '';
    this.timer = null; this.onFail = null;
    this.escalated = false; this.recovered = false;
    this.handlers = {};
    el.playsInline = true;
    el.addEventListener('playing', () => { this.clearTimer(); this.emit('playing'); });
    el.addEventListener('waiting', () => { this.emit('buffering'); this.armTimer(12000); });
    el.addEventListener('error', () => this.failCurrent('media'));
  }

  on(ev, fn) { (this.handlers[ev] ||= []).push(fn); return this; }
  emit(ev, d) { for (const fn of this.handlers[ev] || []) { try { fn(d); } catch (e) { console.error(e); } } }

  armTimer(ms) { clearTimeout(this.timer); this.timer = setTimeout(() => this.failCurrent('timeout'), ms); }
  clearTimer() { clearTimeout(this.timer); this.timer = null; }
  failCurrent(why) { if (this.onFail) this.onFail(why); }

  stop() {
    this.gen++;
    this.clearTimer();
    this.teardown();
    this.ch = null;
  }

  teardown() {
    this.onFail = null;
    if (this.hls) { try { this.hls.destroy(); } catch {} this.hls = null; }
    if (this.dash) { try { this.dash.reset(); } catch {} this.dash = null; }
    if (this.mts) {
      try { this.mts.pause(); this.mts.unload(); this.mts.detachMediaElement(); this.mts.destroy(); } catch {}
      this.mts = null;
    }
    this.v.removeAttribute('src');
    this.v.load();
  }

  /** Play a channel. ch.streams is ordered: first = preferred, rest = backups. */
  load(ch) {
    this.stop();
    this.ch = ch;
    this.idx = 0;
    if (window.native && window.native.setStreamHeaders) {
      window.native.setStreamHeaders(ch.streams.map(s => ({ url: s.url, ua: s.ua, referrer: s.referrer })));
    }
    this.tryStream();
  }

  tryStream() {
    const s = this.ch && this.ch.streams[this.idx];
    if (!s) { this.clearTimer(); this.emit('dead', this.ch); return; }
    const my = ++this.gen;
    this.kind = kindOf(s.url);
    this.escalated = false;
    this.recovered = false;
    this.emit('connecting', { idx: this.idx, total: this.ch.streams.length });

    const fail = () => {
      if (my !== this.gen) return;
      if (this.kind === 'auto' && !this.escalated) {
        // Unknown container: retry once as raw MPEG-TS before giving up on this link.
        this.escalated = true;
        this.armTimer(15000);
        this.attach(s.url, 'ts', fail);
        return;
      }
      this.idx++;
      this.tryStream();
    };

    this.armTimer(15000);
    this.attach(s.url, this.kind, fail);
  }

  attach(url, kind, fail) {
    this.teardown();
    this.onFail = fail;
    const v = this.v;

    if (kind === 'dash' && window.dashjs) {
      this.dash = dashjs.MediaPlayer().create();
      this.dash.on(dashjs.MediaPlayer.events.ERROR, () => this.failCurrent('dash'));
      this.dash.initialize(v, url, true);
      return;
    }

    if (kind === 'ts' && window.mpegts && mpegts.isSupported()) {
      this.mts = mpegts.createPlayer({ type: 'mse', isLive: true, url }, {
        enableWorker: true,
        liveBufferLatencyChasing: true,
        liveBufferLatencyMaxLatency: 6,
        liveBufferLatencyMinRemain: 1.2,
      });
      this.mts.on(mpegts.Events.ERROR, () => this.failCurrent('ts'));
      this.mts.attachMediaElement(v);
      this.mts.load();
      const p = this.mts.play();
      if (p && p.catch) p.catch(() => {});
      return;
    }

    if ((kind === 'hls' || kind === 'auto') && window.Hls && Hls.isSupported()) {
      const h = new Hls({
        enableWorker: true,
        maxBufferLength: 30,
        maxMaxBufferLength: 60,
        backBufferLength: 60,
        liveSyncDurationCount: 3,
        liveMaxLatencyDurationCount: 12,
        manifestLoadingTimeOut: 12000,
        manifestLoadingMaxRetry: 1,
        levelLoadingTimeOut: 12000,
        fragLoadingTimeOut: 15000,
        fragLoadingMaxRetry: 2,
      });
      this.hls = h;
      h.on(Hls.Events.ERROR, (_e, d) => {
        if (!d.fatal) return;
        if (d.type === Hls.ErrorTypes.MEDIA_ERROR && !this.recovered) { this.recovered = true; h.recoverMediaError(); return; }
        this.failCurrent('hls');
      });
      h.on(Hls.Events.MANIFEST_PARSED, () => { this.applyQuality(); v.play().catch(() => {}); });
      h.loadSource(url);
      h.attachMedia(v);
      return;
    }

    // Native fallback (Chromium can play some progressive streams directly).
    v.src = url;
    v.play().catch(() => {});
  }

  applyQuality() {
    if (!this.hls) return;
    const q = Prefs.get('quality');
    if (q === 'AUTO') { this.hls.autoLevelCapping = -1; return; }
    const max = parseInt(q, 10);
    let best = -1, bh = 0;
    this.hls.levels.forEach((l, i) => { if (l.height && l.height <= max && l.height > bh) { best = i; bh = l.height; } });
    this.hls.autoLevelCapping = best;
  }

  pause() { this.v.pause(); }
  resume() { const p = this.v.play(); if (p && p.catch) p.catch(() => {}); }
  togglePause() { if (this.v.paused) this.resume(); else this.pause(); return this.v.paused; }

  /** Move within the buffered window (works for HLS/TS live buffers). */
  seekBy(sec) {
    const v = this.v;
    if (!v.buffered || !v.buffered.length) return false;
    const a = v.buffered.start(0), b = v.buffered.end(v.buffered.length - 1);
    v.currentTime = Math.min(Math.max(v.currentTime + sec, a + 0.25), Math.max(a, b - 2));
    return true;
  }

  goLive() {
    const v = this.v;
    if (!v.buffered || !v.buffered.length) return;
    v.currentTime = Math.max(0, v.buffered.end(v.buffered.length - 1) - 1);
    this.resume();
  }

  info() { return { w: this.v.videoWidth, h: this.v.videoHeight, kind: this.kind }; }
}

/** Even volume: a gentle compressor so ads and channels sound at a similar loudness. */
const EvenAudio = {
  ctx: null, comp: null, gain: null,
  init(el) {
    if (this.ctx) return;
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    try {
      this.ctx = new AC();
      const src = this.ctx.createMediaElementSource(el);
      this.comp = this.ctx.createDynamicsCompressor();
      this.gain = this.ctx.createGain();
      src.connect(this.comp);
      this.comp.connect(this.gain);
      this.gain.connect(this.ctx.destination);
      this.set(Prefs.get('evenVolume'));
    } catch { this.ctx = null; }
  },
  set(on) {
    if (!this.comp) return;
    const c = this.comp;
    c.knee.value = 20;
    c.attack.value = 0.005;
    c.release.value = 0.25;
    c.threshold.value = on ? -26 : 0;
    c.ratio.value = on ? 5 : 1;
    this.gain.gain.value = on ? 1.1 : 1;
  },
  resume() { if (this.ctx && this.ctx.state === 'suspended') this.ctx.resume(); },
};
