// Focus Guard for computers: pure rules (unit-tested), used by the Electron main process.
//
// A computer has no per-app usage API, so the desktop Focus Guard works on *computer time*:
//  - break reminders after long continuous use (idle for 2+ minutes resets the counter), and
//  - an optional daily computer-time limit.
// When one triggers, a full-screen break screen covers every display until the break ends,
// the day ends, or a parent enters the PIN.

const IDLE_RESET_SEC = 120;   // away from the keyboard this long = a natural break
const MAX_TICK_SEC = 15;      // never count more than this per tick (sleep/hibernate gaps)

function localDay(ms) {
  const d = new Date(ms);
  const p = (x) => String(x).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** A fresh tracker state. */
function initialState(now) {
  return { lastTick: now, day: localDay(now), history: {}, continuousSec: 0, breakEndsAt: null, unlockedUntil: 0 };
}

/**
 * Advances usage counters by one tick.
 * @param state   tracker state (not modified; a new object is returned)
 * @param now     current time in ms
 * @param idleSec seconds since the last keyboard/mouse input
 */
function track(state, now, idleSec) {
  const s = { ...state, history: { ...state.history } };
  const elapsed = Math.max(0, Math.min((now - s.lastTick) / 1000, MAX_TICK_SEC));
  s.lastTick = now;
  s.day = localDay(now);
  if (idleSec >= IDLE_RESET_SEC) {
    s.continuousSec = 0;
    return s;
  }
  s.history[s.day] = (s.history[s.day] || 0) + elapsed;
  s.continuousSec += elapsed;
  // Keep 14 days of history.
  const keys = Object.keys(s.history).sort();
  while (keys.length > 14) delete s.history[keys.shift()];
  return s;
}

/**
 * What Focus Guard should do now.
 * @returns {{type:'none'}|{type:'startBreak'}|{type:'break',endsAt:number}|{type:'limit',limitMin:number}}
 */
function evaluate(state, settings, now) {
  if (!settings || !settings.enabled) return { type: 'none' };
  if ((state.unlockedUntil || 0) > now) return { type: 'none' };
  if (state.breakEndsAt && state.breakEndsAt > now) return { type: 'break', endsAt: state.breakEndsAt };
  const usedMin = (state.history[localDay(now)] || 0) / 60;
  if (settings.dailyLimitMin > 0 && usedMin >= settings.dailyLimitMin) return { type: 'limit', limitMin: settings.dailyLimitMin };
  if (settings.breakEnabled && settings.breakEveryMin > 0 && state.continuousSec >= settings.breakEveryMin * 60) {
    return { type: 'startBreak' };
  }
  return { type: 'none' };
}

/** Minutes of computer time left today, or null when there is no daily limit. */
function minutesLeft(state, settings, now) {
  if (!settings || !(settings.dailyLimitMin > 0)) return null;
  const used = (state.history[localDay(now)] || 0) / 60;
  return Math.max(0, Math.floor(settings.dailyLimitMin - used));
}

const DEFAULT_FOCUS = {
  enabled: false,
  breakEnabled: true,
  breakEveryMin: 45,
  breakLengthMin: 10,
  dailyLimitMin: 0,      // 0 = off
  startWithWindows: true,
};

module.exports = { IDLE_RESET_SEC, localDay, initialState, track, evaluate, minutesLeft, DEFAULT_FOCUS };
