// Study Buddy for Windows: Electron main process.
// - one app window (hidden to the tray while Focus Guard is on, so it keeps working)
// - Focus Guard: measures computer time with the system idle timer and shows a full-screen
//   break / daily-limit screen on every display (rules in src/shared/focusRules.js)
// - parent PIN, stored only as a salted hash on this computer
// Nothing here sends data anywhere: usage is counted and kept in the user's profile folder.
const { app, BrowserWindow, Tray, Menu, ipcMain, powerMonitor, screen, Notification, nativeImage, shell } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const crypto = require('node:crypto');
const rules = require('./src/shared/focusRules.js');
const { autoUpdater } = require('electron-updater');

const RENDERER = path.join(__dirname, 'dist', 'renderer');
const ICON = path.join(__dirname, 'assets', 'icon.png');
const TICK_MS = 5000;

if (!app.requestSingleInstanceLock()) { app.quit(); process.exit(0); }
app.setAppUserModelId('com.studybuddy.desktop');

// ---------------------------------------------------------------- saved data (userData/focus.json)
const dataFile = () => path.join(app.getPath('userData'), 'focus.json');
let data = null;
function loadData() {
  try { data = JSON.parse(fs.readFileSync(dataFile(), 'utf8')); } catch { data = {}; }
  data.settings = { ...rules.DEFAULT_FOCUS, ...(data.settings || {}) };
  data.tracker = { ...rules.initialState(Date.now()), ...(data.tracker || {}), lastTick: Date.now() };
  data.lang ??= 'en';
}
let saveTimer = null;
function saveData(now = false) {
  clearTimeout(saveTimer);
  const write = () => { try { fs.writeFileSync(dataFile(), JSON.stringify(data)); } catch (e) { console.error('save failed', e); } };
  if (now) write(); else saveTimer = setTimeout(write, 2000);
}

// ---------------------------------------------------------------- parent PIN
function hashPin(pin, salt) { return crypto.pbkdf2Sync(String(pin), salt, 120_000, 32, 'sha256').toString('hex'); }
const hasPin = () => !!data.pinHash;
let wrongTries = 0; let blockedUntil = 0;
function verifyPin(pin) {
  if (!hasPin()) return true;
  if (Date.now() < blockedUntil) return false;
  const ok = crypto.timingSafeEqual(Buffer.from(hashPin(pin, data.pinSalt), 'hex'), Buffer.from(data.pinHash, 'hex'));
  if (ok) wrongTries = 0;
  else if (++wrongTries >= 5) { wrongTries = 0; blockedUntil = Date.now() + 30_000; } // slow down guessing
  return ok;
}

// ---------------------------------------------------------------- main window + tray
let win = null; let tray = null; let quitting = false; let toldAboutTray = false;
let labels = { open: 'Open Study Buddy', quit: 'Quit', stillRunning: 'Study Buddy is still running in the tray so Focus Guard keeps working.', title: 'Study Buddy' };

function createWindow(show = true) {
  win = new BrowserWindow({
    width: 1200, height: 800, minWidth: 820, minHeight: 560, show: false,
    title: 'Study Buddy', icon: ICON, backgroundColor: '#FAF9F5', autoHideMenuBar: true,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, nodeIntegration: false, spellcheck: true, devTools: !app.isPackaged },
  });
  win.loadFile(path.join(RENDERER, 'index.html'));
  if (show) win.once('ready-to-show', () => win.show());
  // Links in Buddy's answers open in the normal browser.
  win.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('file:')) { e.preventDefault(); if (/^https?:/.test(url)) shell.openExternal(url); } });
  win.on('close', (e) => {
    if (quitting || !data.settings.enabled) return;
    // While Focus Guard is on, closing the window keeps the app in the tray.
    e.preventDefault();
    win.hide();
    if (!toldAboutTray) { toldAboutTray = true; notify(labels.title, labels.stillRunning); }
  });
  win.on('closed', () => { win = null; });
  win.on('session-end', sessionEnding);
}

function showWindow() {
  if (!win) createWindow(true);
  else { if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
}

function createTray() {
  const img = nativeImage.createFromPath(ICON).resize({ width: 16, height: 16 });
  tray = new Tray(img);
  tray.on('click', showWindow);
  updateTray();
}
function updateTray() {
  if (!tray) return;
  tray.setToolTip(labels.title);
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: labels.open, click: showWindow },
    { type: 'separator' },
    { label: labels.quit, click: requestQuit },
  ]));
}

/** Quitting while Focus Guard is on needs the parent PIN, which the app window asks for. */
function requestQuit() {
  if (!data.settings.enabled || !hasPin()) { doQuit(); return; }
  showWindow();
  const send = () => win.webContents.send('quit-request');
  if (win.webContents.isLoading()) win.webContents.once('did-finish-load', send); else send();
}
function doQuit() { quitting = true; saveData(true); closeLocks(); app.quit(); }

function notify(title, body) {
  if (Notification.isSupported()) new Notification({ title, body, icon: ICON }).show();
}

function applyLoginItem() {
  if (process.platform !== 'win32' && process.platform !== 'darwin') return;
  app.setLoginItemSettings({ openAtLogin: !!(data.settings.enabled && data.settings.startWithWindows), args: ['--hidden'] });
}

// ---------------------------------------------------------------- Focus Guard
let locks = []; let lockState = null;

function focusSnapshot() {
  const now = Date.now();
  return {
    settings: data.settings, hasPin: hasPin(),
    todaySec: Math.round(data.tracker.history[rules.localDay(now)] || 0),
    minutesLeft: rules.minutesLeft(data.tracker, data.settings, now),
    history: data.tracker.history,
  };
}
const focusChanged = () => { if (win && !win.isDestroyed()) win.webContents.send('focus-changed'); };

function nextMidnight(now) { const d = new Date(now); d.setHours(24, 0, 0, 0); return d.getTime(); }

function tick() {
  const now = Date.now();
  let idle = powerMonitor.getSystemIdleTime();
  if (powerMonitor.getSystemIdleState(rules.IDLE_RESET_SEC) === 'locked') idle = Math.max(idle, rules.IDLE_RESET_SEC);
  if (lockState) {
    // Time on the break screen is not computer use.
    data.tracker = { ...data.tracker, lastTick: now, continuousSec: 0 };
  } else {
    const before = rules.localDay(data.tracker.lastTick);
    data.tracker = rules.track(data.tracker, now, idle);
    if (before !== rules.localDay(now)) focusChanged();
  }
  let action = rules.evaluate(data.tracker, data.settings, now);
  if (action.type === 'startBreak') {
    data.tracker = { ...data.tracker, breakEndsAt: now + data.settings.breakLengthMin * 60_000, continuousSec: 0 };
    action = { type: 'break', endsAt: data.tracker.breakEndsAt };
  }
  if (action.type === 'break') {
    showLocks({ kind: 'break', endsAt: action.endsAt, usedMin: data.settings.breakEveryMin });
  } else if (action.type === 'limit') {
    showLocks({ kind: 'limit', endsAt: nextMidnight(now), limitMin: action.limitMin });
  } else if (lockState) {
    closeLocks();
    focusChanged();
  }
  saveData();
}

function lockPayload() { return { ...lockState, lang: data.lang, hasPin: hasPin() }; }

function showLocks(state) {
  const changed = !lockState || lockState.kind !== state.kind || lockState.endsAt !== state.endsAt;
  lockState = state;
  const displays = screen.getAllDisplays();
  if (locks.length !== displays.length || locks.some((w) => w.isDestroyed())) { closeLocks(); lockState = state; }
  if (!locks.length) {
    locks = displays.map((d) => {
      const w = new BrowserWindow({
        x: d.bounds.x, y: d.bounds.y, width: d.bounds.width, height: d.bounds.height,
        frame: false, fullscreen: true, alwaysOnTop: true, skipTaskbar: true, resizable: false, movable: false,
        minimizable: false, maximizable: false, closable: false, focusable: true, show: false, backgroundColor: '#E8F0EC',
        webPreferences: { preload: path.join(__dirname, 'preload-lock.js'), contextIsolation: true, sandbox: true, nodeIntegration: false, devTools: false },
      });
      w.setAlwaysOnTop(true, 'screen-saver');
      w.setVisibleOnAllWorkspaces(true);
      w.on('close', (e) => { if (lockState) e.preventDefault(); });
      w.loadFile(path.join(RENDERER, 'lock.html'));
      w.once('ready-to-show', () => { w.show(); w.focus(); });
      return w;
    });
    focusChanged();
  } else {
    // Keep the screens on top if something tried to cover or minimise them.
    for (const w of locks) {
      if (!w.isVisible() || w.isMinimized()) w.show();
      w.setAlwaysOnTop(true, 'screen-saver');
      w.moveTop();
    }
    if (!locks.some((w) => w.isFocused())) locks[0].focus();
    if (changed) for (const w of locks) w.webContents.send('lock-state', lockPayload());
  }
}

function closeLocks() {
  lockState = null;
  for (const w of locks) if (!w.isDestroyed()) { w.setClosable(true); w.destroy(); }
  locks = [];
}

// ---------------------------------------------------------------- automatic updates
// The installed app checks the "desktop-latest" GitHub release (latest.yml) and downloads new
// versions in the background; they install when the app restarts. The portable .exe can't update itself.
const canUpdate = () => app.isPackaged && !process.env.PORTABLE_EXECUTABLE_DIR && process.platform === 'win32';
let update = { status: canUpdate() ? 'idle' : 'unavailable', version: null };
function setUpdate(next) {
  update = { ...update, ...next };
  if (win && !win.isDestroyed()) win.webContents.send('update-status', update);
}
function setupUpdates() {
  if (!canUpdate()) return;
  autoUpdater.autoDownload = true;
  autoUpdater.autoInstallOnAppQuit = true;
  autoUpdater.on('checking-for-update', () => { if (update.status !== 'ready') setUpdate({ status: 'checking' }); });
  autoUpdater.on('update-available', (i) => setUpdate({ status: 'downloading', version: i.version }));
  autoUpdater.on('update-not-available', () => { if (update.status !== 'ready') setUpdate({ status: 'current' }); });
  autoUpdater.on('update-downloaded', (i) => setUpdate({ status: 'ready', version: i.version }));
  autoUpdater.on('error', (e) => { console.error('update failed', e); if (update.status !== 'ready') setUpdate({ status: 'error' }); });
  const check = () => autoUpdater.checkForUpdates().catch(() => {});
  setTimeout(check, 10_000);
  setInterval(check, 4 * 3600_000);
}

// ---------------------------------------------------------------- IPC
function handle(channel, fn) { ipcMain.handle(channel, (_e, ...args) => fn(...args)); }
handle('focus:get', () => focusSnapshot());
handle('focus:set', (partial) => {
  const allowed = Object.keys(rules.DEFAULT_FOCUS);
  for (const k of Object.keys(partial || {})) if (allowed.includes(k)) data.settings[k] = partial[k];
  if (!data.settings.enabled) { data.tracker = { ...data.tracker, breakEndsAt: null, continuousSec: 0 }; closeLocks(); }
  saveData(true); applyLoginItem(); focusChanged();
  return data.settings;
});
handle('pin:set', (pin) => {
  if (!/^\d{4}$/.test(String(pin))) throw new Error('PIN must be 4 digits');
  data.pinSalt = crypto.randomBytes(16).toString('hex');
  data.pinHash = hashPin(pin, data.pinSalt);
  saveData(true);
});
handle('pin:clear', () => { delete data.pinHash; delete data.pinSalt; saveData(true); });
handle('pin:verify', (pin) => verifyPin(pin));
handle('notify', (title, body) => notify(String(title), String(body)));
handle('app:quit', () => doQuit());
handle('app:resetAll', () => {
  data = {}; fs.rmSync(dataFile(), { force: true }); loadData(); closeLocks(); applyLoginItem(); saveData(true);
});
handle('app:setLanguage', (tag) => { data.lang = String(tag); saveData(); });
handle('app:labels', (l) => { labels = { ...labels, ...l }; updateTray(); });
handle('update:get', () => update);
handle('update:check', () => { if (canUpdate()) autoUpdater.checkForUpdates().catch(() => {}); return update; });
handle('update:install', () => {
  if (update.status !== 'ready') return;
  quitting = true; saveData(true); closeLocks();
  autoUpdater.quitAndInstall(true, true); // silent install, then start Study Buddy again
});
ipcMain.on('app:version', (e) => { e.returnValue = app.getVersion(); });

handle('lock:getState', () => lockPayload());
handle('lock:verifyPin', (pin) => verifyPin(pin));
handle('lock:endBreak', () => {
  data.tracker = { ...data.tracker, breakEndsAt: null, continuousSec: 0 };
  closeLocks(); saveData(true); focusChanged();
});
handle('lock:unlock15', () => {
  data.tracker = { ...data.tracker, unlockedUntil: Date.now() + 15 * 60_000, breakEndsAt: null };
  closeLocks(); saveData(true); focusChanged();
});

// ---------------------------------------------------------------- start
app.on('second-instance', showWindow);
app.on('window-all-closed', () => { if (!data.settings.enabled) doQuit(); });
app.on('before-quit', () => { quitting = true; saveData(true); });
powerMonitor.on('resume', () => { data.tracker = { ...data.tracker, lastTick: Date.now() }; });
/** Windows is shutting down or logging off: never block it. */
function sessionEnding() { quitting = true; saveData(true); closeLocks(); }

app.whenReady().then(() => {
  loadData();
  Menu.setApplicationMenu(null);
  const hidden = process.argv.includes('--hidden');
  createWindow(!hidden);
  createTray();
  applyLoginItem();
  setupUpdates();
  const redoLocks = () => { if (lockState) { const st = lockState; closeLocks(); showLocks(st); } };
  screen.on('display-added', redoLocks);
  screen.on('display-removed', redoLocks);
  setInterval(tick, TICK_MS);
  tick();
});
