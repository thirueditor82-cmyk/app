const test = require('node:test');
const assert = require('node:assert/strict');
const r = require('../src/shared/focusRules.js');

const on = { ...r.DEFAULT_FOCUS, enabled: true, breakEveryMin: 45, breakLengthMin: 10 };
const T0 = new Date(2026, 11, 13, 10, 0, 0).getTime();

function useFor(state, seconds, idle = 0, step = 5) {
  let s = state; let now = s.lastTick;
  for (let i = 0; i < seconds / step; i++) { now += step * 1000; s = r.track(s, now, idle); }
  return s;
}

test('active use adds to today and to continuous time', () => {
  const s = useFor(r.initialState(T0), 600);
  assert.equal(Math.round(s.history[r.localDay(T0)]), 600);
  assert.equal(Math.round(s.continuousSec), 600);
});

test('being idle for 2 minutes resets continuous use but adds nothing', () => {
  let s = useFor(r.initialState(T0), 600);
  s = useFor(s, 60, 130);
  assert.equal(s.continuousSec, 0);
  assert.equal(Math.round(s.history[r.localDay(T0)]), 600);
});

test('a sleep gap counts at most one tick', () => {
  const s = r.track(r.initialState(T0), T0 + 3_600_000, 0);
  assert.ok(s.continuousSec <= 15);
});

test('break starts after the set minutes of continuous use', () => {
  let s = useFor(r.initialState(T0), 44 * 60);
  assert.equal(r.evaluate(s, on, s.lastTick).type, 'none');
  s = useFor(s, 60);
  assert.equal(r.evaluate(s, on, s.lastTick).type, 'startBreak');
  assert.equal(r.evaluate(s, { ...on, breakEnabled: false }, s.lastTick).type, 'none');
  assert.equal(r.evaluate(s, { ...on, enabled: false }, s.lastTick).type, 'none');
});

test('an active break is reported until it ends', () => {
  const s = { ...r.initialState(T0), breakEndsAt: T0 + 60_000 };
  assert.deepEqual(r.evaluate(s, on, T0), { type: 'break', endsAt: T0 + 60_000 });
  assert.equal(r.evaluate(s, on, T0 + 61_000).type, 'none');
});

test('daily limit locks, and a parent unlock pauses it', () => {
  const settings = { ...on, breakEnabled: false, dailyLimitMin: 60 };
  let s = useFor(r.initialState(T0), 59 * 60);
  assert.equal(r.minutesLeft(s, settings, s.lastTick), 1);
  s = useFor(s, 60);
  assert.deepEqual(r.evaluate(s, settings, s.lastTick), { type: 'limit', limitMin: 60 });
  s = { ...s, unlockedUntil: s.lastTick + 15 * 60_000 };
  assert.equal(r.evaluate(s, settings, s.lastTick).type, 'none');
  assert.equal(r.minutesLeft(s, { ...settings, dailyLimitMin: 0 }, s.lastTick), null);
});

test('history keeps 14 days', () => {
  let s = r.initialState(T0);
  for (let d = 0; d < 20; d++) { s = { ...s, lastTick: T0 + d * 86_400_000 }; s = useFor(s, 10); }
  assert.equal(Object.keys(s.history).length, 14);
});
