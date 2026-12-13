// Study Buddy as a Claude custom connector: the tools and what they do.
// Reads come from the account's latest backup (the same JSON as desktop/src/shared/backup.mjs and
// cloud/BackupSnapshot.kt). Changes become inbox items that the Study Buddy app applies when it
// is next opened. Chats with Buddy are never shown to Claude.

// deno-lint-ignore-file no-explicit-any
export type Snapshot = any;
export type InboxItem = { action: string; args: Record<string, unknown>; created_at?: string };
export type ToolResult = { text: string; inbox?: InboxItem };

const DATE = /^\d{4}-\d{2}-\d{2}$/;
const str = (v: unknown) => (typeof v === 'string' ? v.trim() : '');
const isRealDate = (s: string) => DATE.test(s) && !Number.isNaN(Date.parse(s + 'T00:00:00Z')) && new Date(s + 'T00:00:00Z').toISOString().startsWith(s);
const daysBetween = (from: string, to: string) => Math.round((Date.parse(to + 'T00:00:00Z') - Date.parse(from + 'T00:00:00Z')) / 86_400_000);
const cardsLabel = (n: number) => `${n} card${n === 1 ? '' : 's'}`;
const LATER = 'Saved. It will appear in Study Buddy the next time the app is opened while online.';

export const INSTRUCTIONS = 'Study Buddy is a study app for a school student. Use get_study_overview first. ' +
  'Information comes from the student\'s last Study Buddy backup, so it may be a little out of date. ' +
  'Changes you make (exams, flashcards, finished tasks, a new timetable) are added when the student next opens Study Buddy. ' +
  'Write in simple, encouraging language suitable for the student.';

const date = { type: 'string', pattern: '^\\d{4}-\\d{2}-\\d{2}$' };
export const TOOLS = [
  { name: 'get_study_overview', readOnly: true, inputSchema: { type: 'object', properties: {} },
    description: 'Get the student\'s study overview from Study Buddy: name, class/level, language, daily goal, quizzes done, flashcard progress, upcoming exams and today\'s plan. Use this first when asked how studying is going.' },
  { name: 'list_exams', readOnly: true, inputSchema: { type: 'object', properties: {} }, description: 'List the exams saved in Study Buddy\'s planner.' },
  { name: 'get_timetable', readOnly: true, description: 'Get the study timetable from today for the next N days (default 7).',
    inputSchema: { type: 'object', properties: { days: { type: 'integer', minimum: 1, maximum: 60 } } } },
  { name: 'list_flashcard_decks', readOnly: true, inputSchema: { type: 'object', properties: {} }, description: 'List flashcard decks with how many cards are known.' },
  { name: 'get_flashcard_deck', readOnly: true, description: 'Get all cards of one flashcard deck, by its number from list_flashcard_decks or its title.',
    inputSchema: { type: 'object', properties: { deck: { type: 'string', description: 'Deck number (1, 2, ...) or title' } }, required: ['deck'] } },
  { name: 'add_exam', readOnly: false, description: 'Add an exam to Study Buddy\'s planner. Afterwards call make_timetable to update the study plan.',
    inputSchema: { type: 'object', properties: { subject: { type: 'string', minLength: 1, maxLength: 60, description: 'Subject or exam name, e.g. "Maths"' }, date: { ...date, description: 'Exam date as YYYY-MM-DD (today or later)' } }, required: ['subject', 'date'] } },
  { name: 'remove_exam', readOnly: false, description: 'Remove an exam from Study Buddy\'s planner by subject (and optionally date).',
    inputSchema: { type: 'object', properties: { subject: { type: 'string', minLength: 1, maxLength: 60 }, date }, required: ['subject'] } },
  { name: 'make_timetable', readOnly: false, description: 'Rebuild the day-by-day study timetable from the saved exams (replaces the current timetable).',
    inputSchema: { type: 'object', properties: { minutes_per_day: { type: 'integer', minimum: 15, maximum: 600, description: 'Free study time per day' } } } },
  { name: 'mark_task_done', readOnly: false, description: 'Tick (or untick) a timetable task as done.',
    inputSchema: { type: 'object', properties: { date, subject: { type: 'string', minLength: 1 }, done: { type: 'boolean' } }, required: ['date', 'subject'] } },
  { name: 'create_flashcard_deck', readOnly: false, description: 'Create a flashcard deck in Study Buddy (Study Tools → Flashcards). Keep fronts short and backs to one or two simple sentences, in the student\'s language.',
    inputSchema: { type: 'object', properties: { title: { type: 'string', minLength: 1, maxLength: 60 },
      cards: { type: 'array', minItems: 1, maxItems: 100, items: { type: 'object', properties: { front: { type: 'string', minLength: 1, maxLength: 300 }, back: { type: 'string', minLength: 1, maxLength: 600 } }, required: ['front', 'back'] } } },
    required: ['title', 'cards'] } },
];

export function toolList() {
  return TOOLS.map((t) => ({
    name: t.name, description: t.description, inputSchema: t.inputSchema,
    annotations: { readOnlyHint: t.readOnly, destructiveHint: t.name === 'remove_exam' || t.name === 'make_timetable', openWorldHint: false },
  }));
}

/** A tool error the student can understand (shown to Claude as isError). */
export class ToolError extends Error {}

function pendingNote(pending: InboxItem[]): string {
  if (!pending.length) return '';
  const lines = pending.map((p) => {
    const a = p.args as any;
    switch (p.action) {
      case 'add_exam': return `add exam ${a.subject} on ${a.date}`;
      case 'remove_exam': return `remove exam ${a.subject}${a.date ? ' on ' + a.date : ''}`;
      case 'make_timetable': return 'rebuild the timetable';
      case 'mark_task_done': return `${a.done === false ? 'untick' : 'tick'} ${a.subject} on ${a.date}`;
      case 'create_flashcard_deck': return `new flashcard deck "${a.title}" (${cardsLabel(a.cards?.length ?? 0)})`;
      default: return p.action;
    }
  });
  return `\n\nWaiting to be added when Study Buddy is next opened:\n- ${lines.join('\n- ')}`;
}

const NO_BACKUP = 'There is no Study Buddy backup yet, so there is nothing to read. Ask the student to open Study Buddy → Settings → Account & backup → Back up now.';

/**
 * Runs one tool. `snap` is the latest backup (or null), `pending` the inbox, `today` = YYYY-MM-DD.
 * Write tools return the inbox item to store.
 */
export function runTool(name: string, args: Record<string, any>, snap: Snapshot | null, pending: InboxItem[], today: string): ToolResult {
  args = args && typeof args === 'object' ? args : {};
  const asOf = snap?.savedAt ? `(From the backup of ${String(snap.savedAt).slice(0, 16).replace('T', ' ')} UTC.)\n\n` : '';
  const exams = (snap?.exams ?? []) as { subject: string; date: string }[];
  const plan = (snap?.plan ?? []) as { date: string; subject: string; task: string; minutes: number; done: boolean }[];
  const decks = (snap?.decks ?? []) as { title: string; cards: { front: string; back: string; known: boolean }[] }[];

  switch (name) {
    case 'get_study_overview': {
      if (!snap) return { text: NO_BACKUP + pendingNote(pending) };
      const upcoming = exams.filter((e) => e.date >= today).map((e) => `${e.subject} on ${e.date} (in ${daysBetween(today, e.date)} days)`);
      const todays = plan.filter((p) => p.date === today).map((p) => `${p.done ? '✓' : '○'} ${p.subject}: ${p.task} (${p.minutes} min)`);
      const cards = decks.reduce((n, d) => n + d.cards.length, 0);
      const known = decks.reduce((n, d) => n + d.cards.filter((c) => c.known).length, 0);
      const done = plan.filter((p) => p.done).length;
      return { text: asOf + [
        `Name: ${snap.profile?.name || 'not set'}`,
        `Class/level: ${snap.profile?.level || 'not set'}`,
        `App language: ${snap.settings?.language || 'en'}`,
        `Daily study goal: ${snap.settings?.dailyGoalMin ?? 60} minutes`,
        `Quizzes done: ${snap.quizzesDone ?? 0}`,
        `Flashcards: ${decks.length} decks, ${known} of ${cards} cards known`,
        `Timetable: ${done} of ${plan.length} tasks done`,
        `Upcoming exams: ${upcoming.length ? upcoming.join('; ') : 'none'}`,
        `Today's plan (${today}): ${todays.length ? '\n  ' + todays.join('\n  ') : 'nothing planned'}`,
      ].join('\n') + pendingNote(pending) };
    }
    case 'list_exams':
      if (!snap) return { text: NO_BACKUP + pendingNote(pending) };
      return { text: asOf + (exams.length ? exams.map((e) => `- ${e.subject}: ${e.date}${e.date < today ? ' (past)' : ''}`).join('\n') : 'No exams saved.') + pendingNote(pending) };
    case 'get_timetable': {
      if (!snap) return { text: NO_BACKUP + pendingNote(pending) };
      const days = Math.min(60, Math.max(1, Number(args.days) || 7));
      const items = plan.filter((p) => p.date >= today && daysBetween(today, p.date) < days);
      if (!items.length) return { text: asOf + 'No timetable tasks in that time. Add exams, then use make_timetable.' + pendingNote(pending) };
      const byDay = new Map<string, string[]>();
      for (const p of items) byDay.set(p.date, [...(byDay.get(p.date) ?? []), `${p.done ? '✓' : '○'} ${p.subject}: ${p.task} (${p.minutes} min)`]);
      return { text: asOf + [...byDay].map(([d, l]) => `${d}\n  ${l.join('\n  ')}`).join('\n') + pendingNote(pending) };
    }
    case 'list_flashcard_decks':
      if (!snap) return { text: NO_BACKUP + pendingNote(pending) };
      return { text: asOf + (decks.length ? decks.map((d, i) => `${i + 1}. ${d.title}: ${d.cards.filter((c) => c.known).length}/${d.cards.length} known`).join('\n') : 'No flashcard decks yet.') + pendingNote(pending) };
    case 'get_flashcard_deck': {
      if (!snap) return { text: NO_BACKUP };
      const key = str(args.deck);
      const n = Number(key);
      const deck = Number.isInteger(n) && n >= 1 ? decks[n - 1] : decks.find((d) => d.title.toLowerCase() === key.toLowerCase());
      if (!deck) throw new ToolError('No deck with that number or title. Use list_flashcard_decks.');
      return { text: asOf + `${deck.title}\n` + deck.cards.map((c, i) => `${i + 1}. ${c.front} → ${c.back}${c.known ? ' (known)' : ''}`).join('\n') };
    }
    case 'add_exam': {
      const subject = str(args.subject).slice(0, 60);
      const d = str(args.date);
      if (!subject) throw new ToolError('Give the subject.');
      if (!isRealDate(d)) throw new ToolError('Give the date as YYYY-MM-DD.');
      if (daysBetween(today, d) < -1) throw new ToolError('That date is in the past.');
      return { text: `Exam ${subject} on ${d}: ${LATER} Call make_timetable to update the plan.`, inbox: { action: 'add_exam', args: { subject, date: d } } };
    }
    case 'remove_exam': {
      const subject = str(args.subject).slice(0, 60);
      const d = str(args.date);
      if (!subject) throw new ToolError('Give the subject.');
      if (d && !isRealDate(d)) throw new ToolError('Give the date as YYYY-MM-DD.');
      return { text: `Removing ${subject}${d ? ' on ' + d : ''}: ${LATER}`, inbox: { action: 'remove_exam', args: d ? { subject, date: d } : { subject } } };
    }
    case 'make_timetable': {
      const m = args.minutes_per_day === undefined ? undefined : Math.round(Number(args.minutes_per_day));
      if (m !== undefined && !(m >= 15 && m <= 600)) throw new ToolError('minutes_per_day must be between 15 and 600.');
      return { text: `New timetable${m ? ` with ${m} minutes a day` : ''}: ${LATER}`, inbox: { action: 'make_timetable', args: m ? { minutes_per_day: m } : {} } };
    }
    case 'mark_task_done': {
      const d = str(args.date); const subject = str(args.subject).slice(0, 60);
      if (!isRealDate(d) || !subject) throw new ToolError('Give the date (YYYY-MM-DD) and subject.');
      const done = args.done !== false;
      return { text: `${done ? 'Ticked' : 'Unticked'} ${subject} on ${d}: ${LATER}`, inbox: { action: 'mark_task_done', args: { date: d, subject, done } } };
    }
    case 'create_flashcard_deck': {
      const title = str(args.title).slice(0, 60);
      const cards = (Array.isArray(args.cards) ? args.cards : [])
        .map((c: any) => ({ front: str(c?.front).slice(0, 300), back: str(c?.back).slice(0, 600) }))
        .filter((c: any) => c.front && c.back).slice(0, 100);
      if (!title || !cards.length) throw new ToolError('Give a title and at least one card with a front and back.');
      return { text: `Deck "${title}" with ${cardsLabel(cards.length)}: ${LATER}`, inbox: { action: 'create_flashcard_deck', args: { title, cards } } };
    }
    default:
      throw new ToolError(`Unknown tool ${name}.`);
  }
}

/** Accepts a protocol version the client asked for, or answers with ours. */
export function protocolVersion(asked: unknown): string {
  const known = ['2025-11-25', '2025-06-18', '2025-03-26', '2024-11-05'];
  return typeof asked === 'string' && known.includes(asked) ? asked : '2025-06-18';
}
