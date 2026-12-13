// The cloud backup format, shared with the Android app (same JSON on both, so a backup made on a
// phone can be restored on a computer and the other way round).
//
// What goes in: profile, settings, chats, flashcards, exams, the study plan and the quiz count.
// What never goes in: app/computer-usage data, Focus Guard settings, study time, the PIN and
// file attachments ("Never upload usage data").

export const BACKUP_VERSION = 1;
const MAX_TEXT = 60_000;

const str = (v, max = MAX_TEXT) => (typeof v === 'string' ? v.slice(0, max) : '');
const int = (v, min, max, dflt) => (Number.isFinite(Number(v)) ? Math.min(max, Math.max(min, Math.round(Number(v)))) : dflt);
const arr = (v) => (Array.isArray(v) ? v : []);
const isDate = (v) => typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v);

/** Local data → backup JSON. */
export function makeSnapshot(d, app = 'windows') {
  return {
    version: BACKUP_VERSION,
    app,
    savedAt: new Date().toISOString(),
    profile: { name: str(d.profile?.name, 40), level: str(d.profile?.level, 40) },
    settings: { language: str(d.language, 8), theme: str(d.theme, 8), dailyGoalMin: int(d.dailyGoalMin, 5, 600, 60) },
    conversations: arr(d.conversations).map((c) => ({
      title: str(c.title, 200),
      updatedAt: int(c.updatedAt, 0, 1e14, Date.now()),
      messages: arr(c.messages).filter((m) => m && m.text).map((m) => ({ user: !!m.user, text: str(m.text) })),
    })).filter((c) => c.messages.length),
    decks: arr(d.decks).map((k) => ({
      title: str(k.title, 200),
      cards: arr(k.cards).map((c) => ({ front: str(c.front, 2000), back: str(c.back, 4000), known: !!c.known })),
    })),
    exams: arr(d.exams).filter((e) => e && isDate(e.date)).map((e) => ({ subject: str(e.subject, 100), date: e.date })),
    plan: arr(d.plan).filter((p) => p && isDate(p.date)).map((p) => ({
      date: p.date, subject: str(p.subject, 100), task: str(p.task, 500), minutes: int(p.minutes, 1, 1440, 30), done: !!p.done,
    })),
    quizzesDone: int(d.quizzesDone, 0, 1e9, 0),
  };
}

/**
 * Backup JSON → changes local data in place. Replaces chats, decks, exams and plan; keeps
 * everything that is never backed up (usage, study time, Focus Guard, PIN). Throws on a bad file.
 */
export function applySnapshot(d, snap, newId) {
  if (!snap || typeof snap !== 'object' || snap.version !== BACKUP_VERSION) throw new Error('bad_backup');
  const clean = makeSnapshot({
    profile: snap.profile, language: snap.settings?.language, theme: snap.settings?.theme,
    dailyGoalMin: snap.settings?.dailyGoalMin, conversations: snap.conversations, decks: snap.decks,
    exams: snap.exams, plan: snap.plan, quizzesDone: snap.quizzesDone,
  });
  if (clean.profile.name) d.profile = { ...d.profile, ...clean.profile };
  if (['en', 'es', 'hi', 'ta'].includes(clean.settings.language)) d.language = clean.settings.language;
  if (['light', 'dark', 'system'].includes(clean.settings.theme)) d.theme = clean.settings.theme;
  d.dailyGoalMin = clean.settings.dailyGoalMin;
  d.conversations = clean.conversations.map((c) => ({ id: newId(), ...c }));
  d.decks = clean.decks.map((k) => ({ id: newId(), ...k }));
  d.exams = clean.exams;
  d.plan = clean.plan;
  d.quizzesDone = Math.max(d.quizzesDone || 0, clean.quizzesDone);
  return d;
}
