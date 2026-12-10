const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('native', {
  fetchText: (url) => ipcRenderer.invoke('fetch-text', url),
  checkStreams: (streams) => ipcRenderer.invoke('check-streams', streams),
  loadEpg: (urls, channels) => ipcRenderer.invoke('load-epg', urls, channels),
  setStreamHeaders: (list) => ipcRenderer.send('set-stream-headers', list),
  toggleFullscreen: () => ipcRenderer.send('toggle-fullscreen'),
  setFullscreen: (v) => ipcRenderer.send('set-fullscreen', v),
  isFullscreen: () => ipcRenderer.invoke('is-fullscreen'),
  version: () => ipcRenderer.invoke('app-version'),
  quit: () => ipcRenderer.send('quit'),
  checkUpdate: () => ipcRenderer.send('update-check'),
  installUpdate: () => ipcRenderer.send('update-install'),
  onUpdate: (fn) => ipcRenderer.on('update', (_e, d) => fn(d)),
  onCheckProgress: (fn) => ipcRenderer.on('check-progress', (_e, d) => fn(d)),
});
