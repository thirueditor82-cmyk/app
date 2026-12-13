import test from 'node:test';
import assert from 'node:assert/strict';
import { cleanJson, parseQuiz, parseDeck, generatePlan, allocate, streak, quickTitle, convertMathInText, isoFromDay, dayNumber } from '../src/shared/logic.mjs';

test('cleanJson strips code fences and chatter', () => {
  assert.equal(cleanJson('```json\n{"a":1}\n```'), '{"a":1}');
  assert.equal(cleanJson('Sure! Here it is: {"a":[1]} Enjoy'), '{"a":[1]}');
});

test('parseQuiz keeps only valid questions', () => {
  const qs = parseQuiz(JSON.stringify({ questions: [
    { question: 'Q1', options: ['a', 'b', 'c', 'd'], answerIndex: 2, explanation: 'x' },
    { question: 'bad', options: ['a'], answerIndex: 0 },
    { question: 'Q3', options: ['a', 'b'], answerIndex: 5 },
  ] }));
  assert.equal(qs.length, 1);
  assert.equal(qs[0].answerIndex, 2);
});

test('parseDeck accepts a bare array and falls back to a title', () => {
  const d = parseDeck('[{"front":"F","back":"B"},{"front":"","back":"x"}]', 'Topic');
  assert.deepEqual(d, { title: 'Topic', cards: [{ front: 'F', back: 'B' }] });
});

test('allocate splits blocks by weight and uses them all', () => {
  const a = allocate([1, 1, 2], 8);
  assert.equal(a.reduce((x, y) => x + y, 0), 8);
  assert.ok(a[2] >= a[0]);
});

test('generatePlan fills days before each exam and stops at the exam', () => {
  const start = '2026-12-01';
  const plan = generatePlan([{ subject: 'Maths', date: '2026-12-05' }, { subject: 'Science', date: '2026-12-10' }], start, 60, (d) => `t${d}`);
  assert.ok(plan.length > 0);
  assert.ok(plan.every((p) => p.minutes % 15 === 0));
  assert.ok(!plan.some((p) => p.subject === 'Maths' && p.date >= '2026-12-05'));
  // The day before an exam goes to that exam only.
  assert.deepEqual(plan.filter((p) => p.date === '2026-12-04').map((p) => p.subject), ['Maths']);
  for (const day of new Set(plan.map((p) => p.date))) {
    assert.ok(plan.filter((p) => p.date === day).reduce((s, p) => s + p.minutes, 0) <= 60);
  }
});

test('generatePlan ignores past exams', () => {
  assert.deepEqual(generatePlan([{ subject: 'Old', date: '2026-01-01' }], '2026-12-01', 60, () => ''), []);
});

test('streak counts back from today or yesterday', () => {
  const today = '2026-12-13';
  const d = (n) => isoFromDay(dayNumber(today) - n);
  assert.equal(streak(new Set([d(0), d(1), d(2)]), today), 3);
  assert.equal(streak(new Set([d(1), d(2)]), today), 2);
  assert.equal(streak(new Set([d(2)]), today), 0);
});

test('quickTitle shortens long messages at a word', () => {
  assert.equal(quickTitle('short one'), 'short one');
  assert.ok(quickTitle('this is a very long first message that keeps going on and on').endsWith('…'));
});

test('math in text becomes readable symbols', () => {
  const out = convertMathInText('Area $\\pi r^2$ and $\\frac{1}{2}$');
  assert.ok(out.includes('π'));
  assert.ok(!out.includes('$'));
});
