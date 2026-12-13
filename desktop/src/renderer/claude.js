// Answers requests from Claude (through the Study Buddy extension for Claude Desktop).
// Only active while "Connect Claude" is on in Settings. Claude can read study progress and add
// study items; it has no way to change Focus Guard, limits or the parent PIN.
import * as store from './store.js';
import { generatePlan, todayIso, isoFromDay, dayNumber, streak } from '../shared/logic.mjs';
import { taskFor } from './tools.js';
import { desktop } from './bridge.js';
import { render } from './app.js';

const ISO = /^\d{4}-\d{2}-\d{2}$/;
const mins = (sec) => Math.round((sec || 0) / 60);
const text = (v, max) => String(v ?? '').trim().slice(0, max);

function refresh() {
  // Show Claude's changes if the learner is looking at a page they affect.
  if (/^#\/(tool\/(planner|flashcards)|reports)/.test(location.hash)) render();
}

const handlers = {
  async get_study_overview() {
    const d = store.get();
    const focus = await desktop.getFocus();
    const today = todayIso();
    const last7 = Array.from({ length: 7 }, (_, i) => isoFromDay(dayNumber(today) - 6 + i));
    const studied = new Set(Object.entries(d.studySeconds).filter(([, s]) => s >= 60).map(([k]) => k));
    return {
      learner: { name: d.profile.name, level: d.profile.level, language: d.language },
      today,
      dailyGoalMinutes: d.dailyGoalMin,
      studyMinutesToday: mins(d.studySeconds[today]),
      studyMinutesLast7Days: Object.fromEntries(last7.map((k) => [k, mins(d.studySeconds[k])])),
      studyStreakDays: streak(studied, today),
      quizzesDone: d.quizzesDone,
      flashcards: { decks: d.decks.length, cards: d.decks.reduce((n, x) => n + x.cards.length, 0), known: d.decks.reduce((n, x) => n + x.cards.filter((c) => c.known).length, 0) },
      upcomingExams: d.exams.filter((e) => e.date >= today),
      todaysPlan: d.plan.filter((p) => p.date === today).map(({ subject, task, minutes, done }) => ({ subject, task, minutes, done })),
      pomodoroSessionsToday: d.pomodoro.sessionsByDay[today] || 0,
      focusGuard: { on: focus.settings.enabled, computerMinutesToday: mins(focus.todaySec), minutesLeftToday: focus.minutesLeft },
    };
  },

  list_exams() {
    return { exams: store.get().exams };
  },

  add_exam({ subject, date }) {
    const s = text(subject, 60);
    if (!s) throw new Error('subject is required');
    if (!ISO.test(String(date)) || Number.isNaN(Date.parse(date))) throw new Error('date must be YYYY-MM-DD');
    if (date < todayIso()) throw new Error('the exam date is in the past');
    store.update((d) => { d.exams.push({ subject: s, date }); d.exams.sort((a, b) => a.date.localeCompare(b.date)); });
    refresh();
    return { added: { subject: s, date }, exams: store.get().exams, tip: 'Call make_timetable to update the study plan.' };
  },

  remove_exam({ subject, date }) {
    const before = store.get().exams.length;
    store.update((d) => { d.exams = d.exams.filter((e) => !(e.subject.toLowerCase() === String(subject).toLowerCase() && (!date || e.date === date))); });
    refresh();
    return { removed: before - store.get().exams.length, exams: store.get().exams };
  },

  make_timetable({ minutes_per_day } = {}) {
    const d = store.get();
    const per = minutes_per_day ? Math.max(15, Math.min(600, Math.round(Number(minutes_per_day) / 15) * 15)) : d.planMinutes;
    const plan = generatePlan(d.exams, todayIso(), per, taskFor).map((p) => ({ ...p, done: false }));
    store.update((x) => { x.planMinutes = per; x.plan = plan; });
    refresh();
    return { minutesPerDay: per, days: new Set(plan.map((p) => p.date)).size, plan: plan.slice(0, 40) };
  },

  get_timetable({ days = 7 } = {}) {
    const today = todayIso();
    const until = isoFromDay(dayNumber(today) + Math.max(1, Math.min(60, Number(days) || 7)) - 1);
    return { plan: store.get().plan.filter((p) => p.date >= today && p.date <= until) };
  },

  mark_task_done({ date, subject, done = true }) {
    let n = 0;
    store.update((d) => { d.plan.forEach((p) => { if (p.date === date && p.subject.toLowerCase() === String(subject).toLowerCase()) { p.done = !!done; n++; } }); });
    refresh();
    return { updated: n };
  },

  list_flashcard_decks() {
    return { decks: store.get().decks.map((x) => ({ id: x.id, title: x.title, cards: x.cards.length, known: x.cards.filter((c) => c.known).length })) };
  },

  get_flashcard_deck({ deck_id }) {
    const deck = store.get().decks.find((x) => x.id === deck_id);
    if (!deck) throw new Error('no deck with that id; call list_flashcard_decks');
    return deck;
  },

  create_flashcard_deck({ title, cards }) {
    const list = (Array.isArray(cards) ? cards : [])
      .map((c) => ({ front: text(c?.front, 300), back: text(c?.back, 600), known: false }))
      .filter((c) => c.front && c.back)
      .slice(0, 100);
    if (!list.length) throw new Error('cards must contain at least one {front, back}');
    const id = store.newId();
    const deckTitle = text(title, 60) || 'Flashcards from Claude';
    store.update((d) => { d.decks.unshift({ id, title: deckTitle, cards: list }); });
    refresh();
    return { id, title: deckTitle, cards: list.length, note: 'The deck is now in Study Buddy → Study Tools → Flashcards.' };
  },
};

export async function handleClaudeCall(name, args) {
  const fn = handlers[name];
  if (!fn) throw new Error(`unknown tool ${name}`);
  return fn(args || {});
}

export function startClaudeLink() {
  desktop.onClaudeCall?.(async (id, name, args) => {
    try { desktop.claudeReply(id, { ok: true, result: await handleClaudeCall(name, args) }); }
    catch (e) { desktop.claudeReply(id, { ok: false, error: String(e?.message || e) }); }
  });
}
