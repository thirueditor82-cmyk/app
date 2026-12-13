// Local data, kept on this computer only (localStorage inside the app's own profile folder).
import { todayIso } from '../shared/logic.mjs';

const KEY = 'studybuddy.v1';

const DEFAULTS = {
  onboarded: false,
  profile: { name: '', level: '' },
  language: 'en',
  theme: 'system',          // light | dark | system
  dailyGoalMin: 60,
  conversations: [],        // [{id, title, updatedAt, messages:[{user, text, attachment?}]}]
  decks: [],                // [{id, title, cards:[{front, back, known}]}]
  exams: [],                // [{subject, date}]
  planMinutes: 120,
  plan: [],                 // [{date, subject, task, minutes, done}]
  studySeconds: {},         // {"2026-12-13": seconds with Study Buddy open and in front}
  quizzesDone: 0,
  pomodoro: { studyMin: 25, breakMin: 5, sessionsByDay: {} },
};

let data = load();
const listeners = new Set();

function load() {
  try {
    const saved = JSON.parse(localStorage.getItem(KEY) || '{}');
    return { ...structuredClone(DEFAULTS), ...saved, profile: { ...DEFAULTS.profile, ...(saved.profile || {}) } };
  } catch {
    return structuredClone(DEFAULTS);
  }
}

export const get = () => data;

/** Changes data with `fn(draft)` and saves it. */
export function update(fn) {
  fn(data);
  localStorage.setItem(KEY, JSON.stringify(data));
  listeners.forEach((l) => l(data));
}

export function subscribe(fn) { listeners.add(fn); return () => listeners.delete(fn); }

export function resetAll() {
  localStorage.removeItem(KEY);
  data = structuredClone(DEFAULTS);
  listeners.forEach((l) => l(data));
}

export const newId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);

/** Adds study time for today (called while the window is visible and focused). */
export function addStudySeconds(sec) {
  update((d) => { const k = todayIso(); d.studySeconds[k] = (d.studySeconds[k] || 0) + sec; });
}
