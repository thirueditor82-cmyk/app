// Talks to the Electron main process (Focus Guard, parent PIN, notifications, tray).
// In a normal browser (used for testing the UI) a small stand-in keeps everything working.
const fallback = (() => {
  const KEY = 'studybuddy.dev-focus';
  const read = () => JSON.parse(localStorage.getItem(KEY) || '{}');
  const write = (v) => localStorage.setItem(KEY, JSON.stringify(v));
  const defaults = { enabled: false, breakEnabled: true, breakEveryMin: 45, breakLengthMin: 10, dailyLimitMin: 0, startWithWindows: true };
  return {
    isDesktop: false,
    async getFocus() {
      const s = read();
      return { settings: { ...defaults, ...(s.settings || {}) }, hasPin: !!s.pin, todaySec: 0, minutesLeft: null, history: {} };
    },
    async setFocus(partial) { const s = read(); s.settings = { ...defaults, ...(s.settings || {}), ...partial }; write(s); return s.settings; },
    async setPin(pin) { const s = read(); s.pin = pin; write(s); },
    async clearPin() { const s = read(); delete s.pin; write(s); },
    async verifyPin(pin) { const s = read(); return !s.pin || s.pin === pin; },
    async notify(title, body) { try { new Notification(title, { body }); } catch { /* no permission */ } },
    async quit() {},
    async resetAll() { localStorage.removeItem(KEY); },
    async setLanguage() {},
    async getUpdate() { return { status: 'unavailable' }; },
    async checkUpdate() { return { status: 'unavailable' }; },
    async installUpdate() {},
    onUpdate() {},
    onQuitRequest() {},
    onFocusChanged() {},
  };
})();

export const desktop = window.desktop ?? fallback;
