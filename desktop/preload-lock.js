// Bridge for Focus Guard's full-screen break screen.
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('lockApi', {
  getState: () => ipcRenderer.invoke('lock:getState'),
  verifyPin: (pin) => ipcRenderer.invoke('lock:verifyPin', pin),
  endBreak: () => ipcRenderer.invoke('lock:endBreak'),
  unlock15: () => ipcRenderer.invoke('lock:unlock15'),
  onState: (cb) => ipcRenderer.on('lock-state', (_e, s) => cb(s)),
});
