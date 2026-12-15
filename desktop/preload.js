// Safe bridge between the app window and the main process (no Node access in the page).
const { contextBridge, ipcRenderer } = require('electron');

const call = (channel) => (...args) => ipcRenderer.invoke(channel, ...args);

contextBridge.exposeInMainWorld('desktop', {
  isDesktop: true,
  version: ipcRenderer.sendSync('app:version'),
  getFocus: call('focus:get'),
  setFocus: call('focus:set'),
  setPin: call('pin:set'),
  clearPin: call('pin:clear'),
  verifyPin: call('pin:verify'),
  notify: call('notify'),
  quit: call('app:quit'),
  resetAll: call('app:resetAll'),
  setLanguage: call('app:setLanguage'),
  setLabels: call('app:labels'),
  getUpdate: call('update:get'),
  checkUpdate: call('update:check'),
  installUpdate: call('update:install'),
  onUpdate: (cb) => ipcRenderer.on('update-status', (_e, u) => cb(u)),
  getClaudeLink: call('claude:get'),
  setClaudeLink: call('claude:set'),
  loginClaude: call('claude:login'),
  onClaudeUsed: (cb) => ipcRenderer.on('claude-used', (_e, t) => cb(t)),
  onClaudeCall: (cb) => ipcRenderer.on('claude-call', (_e, m) => cb(m.id, m.name, m.args)),
  claudeReply: (id, r) => ipcRenderer.send('claude-reply', id, r),
  onQuitRequest: (cb) => ipcRenderer.on('quit-request', () => cb()),
  onFocusChanged: (cb) => ipcRenderer.on('focus-changed', () => cb()),
  onLimitReached: (cb) => ipcRenderer.on('limit-reached', (_e, limitMin) => cb(limitMin)),
});
