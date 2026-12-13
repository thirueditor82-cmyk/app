// The backup format must never contain usage/Focus Guard data and must round-trip.
import test from 'node:test';
import assert from 'node:assert/strict';
import { makeSnapshot, applySnapshot } from '../src/shared/backup.mjs';

const local = {
  profile: { name: 'Asha', level: 'Creator' }, language: 'ta', theme: 'dark', dailyGoalMin: 90,
  conversations: [
    { id: 'a', title: 'Photosynthesis', updatedAt: 5, messages: [{ user: true, text: 'What is it?', attachment: { name: 'x.png', data: 'AAAA' } }, { user: false, text: 'It is…' }] },
    { id: 'b', title: 'empty', updatedAt: 6, messages: [] },
  ],
  decks: [{ id: 'd', title: 'Cells', cards: [{ front: 'Nucleus', back: 'Control centre', known: true }] }],
  exams: [{ subject: 'Maths', date: '2027-01-10' }, { subject: 'bad', date: 'tomorrow' }],
  plan: [{ date: '2027-01-01', subject: 'Maths', task: 'Revise', minutes: 40, done: false }],
  studySeconds: { '2026-12-13': 3600 }, pomodoro: { studyMin: 25, breakMin: 5, sessionsByDay: { '2026-12-13': 3 } },
  quizzesDone: 4, reminder: { enabled: true, time: '18:00' },
};

test('snapshot keeps study content and drops usage data and attachments', () => {
  const s = makeSnapshot(local);
  const json = JSON.stringify(s);
  assert.equal(s.version, 1);
  for (const banned of ['studySeconds', 'sessionsByDay', 'attachment', 'AAAA', 'pin', 'focus']) assert.ok(!json.includes(banned), banned);
  assert.equal(s.conversations.length, 1);
  assert.deepEqual(s.conversations[0].messages, [{ user: true, text: 'What is it?' }, { user: false, text: 'It is…' }]);
  assert.deepEqual(s.exams, [{ subject: 'Maths', date: '2027-01-10' }]);
  assert.equal(s.profile.level, 'Creator');
});

test('restore replaces study content but keeps local usage data', () => {
  const other = { profile: { name: 'Old', level: '' }, language: 'en', theme: 'light', conversations: [{ id: 'z', messages: [{ user: true, text: 'old' }] }],
    decks: [], exams: [], plan: [], studySeconds: { '2026-12-12': 60 }, quizzesDone: 9 };
  let n = 0;
  applySnapshot(other, JSON.parse(JSON.stringify(makeSnapshot(local))), () => `id${n++}`);
  assert.equal(other.profile.name, 'Asha');
  assert.equal(other.language, 'ta');
  assert.equal(other.conversations.length, 1);
  assert.equal(other.conversations[0].id, 'id0');
  assert.equal(other.decks[0].cards[0].known, true);
  assert.deepEqual(other.studySeconds, { '2026-12-12': 60 });
  assert.equal(other.quizzesDone, 9);
  assert.throws(() => applySnapshot(other, { version: 99 }, () => 'x'));
});
