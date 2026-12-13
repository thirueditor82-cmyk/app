import { assert, assertEquals, assertThrows } from 'jsr:@std/assert@1';
import { protocolVersion, runTool, toolList, ToolError } from './logic.ts';

const snap = {
  version: 1, app: 'android', savedAt: '2026-12-13T09:30:00.000Z',
  profile: { name: 'Asha', level: 'Class 8' }, settings: { language: 'ta', theme: 'dark', dailyGoalMin: 90 },
  conversations: [{ title: 'Secret chat', updatedAt: 1, messages: [{ user: true, text: 'my private question' }] }],
  decks: [{ title: 'Cells', cards: [{ front: 'Nucleus', back: 'Control centre', known: true }, { front: 'Wall', back: 'Plants', known: false }] }],
  exams: [{ subject: 'Maths', date: '2026-12-20' }, { subject: 'Old', date: '2026-01-01' }],
  plan: [{ date: '2026-12-13', subject: 'Maths', task: 'Practice questions', minutes: 45, done: true },
    { date: '2026-12-14', subject: 'Maths', task: 'Practice test', minutes: 60, done: false }],
  quizzesDone: 4,
};
const T = '2026-12-13';

Deno.test('overview shows study data but never chats', () => {
  const r = runTool('get_study_overview', {}, snap, [], T);
  assert(r.text.includes('Name: Asha'));
  assert(r.text.includes('Maths on 2026-12-20 (in 7 days)'));
  assert(r.text.includes('1 of 2 cards known'));
  assert(r.text.includes('✓ Maths: Practice questions (45 min)'));
  for (const tool of ['get_study_overview', 'list_exams', 'get_timetable', 'list_flashcard_decks']) {
    const text = runTool(tool, {}, snap, [], T).text;
    assert(!text.includes('Secret chat') && !text.includes('private question'), tool);
  }
});

Deno.test('no backup yet explains what to do', () => {
  assert(runTool('get_study_overview', {}, null, [], T).text.includes('Back up now'));
});

Deno.test('writes become inbox items and are validated', () => {
  const r = runTool('add_exam', { subject: ' Science ', date: '2027-01-20' }, snap, [], T);
  assertEquals(r.inbox, { action: 'add_exam', args: { subject: 'Science', date: '2027-01-20' } });
  assertThrows(() => runTool('add_exam', { subject: 'X', date: '2020-01-01' }, snap, [], T), ToolError, 'past');
  assertThrows(() => runTool('add_exam', { subject: 'X', date: '2027-02-30' }, snap, [], T), ToolError);
  const deck = runTool('create_flashcard_deck', { title: 'Water', cards: [{ front: 'Evaporation', back: 'Water to vapour' }, { front: '', back: 'x' }] }, snap, [], T);
  assertEquals((deck.inbox!.args as any).cards.length, 1);
  assertThrows(() => runTool('make_timetable', { minutes_per_day: 5 }, snap, [], T), ToolError);
  assertEquals(runTool('mark_task_done', { date: '2026-12-14', subject: 'Maths' }, snap, [], T).inbox!.args, { date: '2026-12-14', subject: 'Maths', done: true });
});

Deno.test('pending changes are shown to Claude', () => {
  const r = runTool('list_exams', {}, snap, [{ action: 'add_exam', args: { subject: 'Science', date: '2027-01-20' } }], T);
  assert(r.text.includes('add exam Science on 2027-01-20'));
});

Deno.test('decks by number or title', () => {
  assert(runTool('get_flashcard_deck', { deck: '1' }, snap, [], T).text.includes('Nucleus → Control centre (known)'));
  assert(runTool('get_flashcard_deck', { deck: 'cells' }, snap, [], T).text.includes('Wall'));
  assertThrows(() => runTool('get_flashcard_deck', { deck: '9' }, snap, [], T), ToolError);
});

Deno.test('tool list and protocol', () => {
  assertEquals(toolList().length, 10);
  assert(toolList().every((t) => t.inputSchema.type === 'object'));
  assertEquals(protocolVersion('2025-03-26'), '2025-03-26');
  assertEquals(protocolVersion('1999-01-01'), '2025-06-18');
});
