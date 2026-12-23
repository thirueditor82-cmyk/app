import test from 'node:test';
import assert from 'node:assert/strict';
import { cleanContents, requestBody, parseLine, errorCode, validModel, modelLabel, systemText } from '../src/shared/gemini.mjs';

const t = (role, text) => ({ role, parts: [{ text }] });

test('contents: merge roles, drop leading Buddy turn', () => {
  const out = cleanContents([t('model', 'Hi'), t('user', 'a'), t('user', 'b'), t('model', 'c'), t('user', 'd')]);
  assert.deepEqual(out.map((c) => c.role), ['user', 'model', 'user']);
  assert.equal(out[0].parts.length, 2);
});

test('request: system instruction, profile, JSON mode', () => {
  const body = requestBody(systemText('You are Buddy', { name: 'Asha', level: 'Class 8', language: 'Tamil' }), [t('user', 'hi')], true);
  assert.match(body.systemInstruction.parts[0].text, /- Level: Class 8\n- App language: Tamil/);
  assert.equal(body.generationConfig.responseMimeType, 'application/json');
  assert.equal(requestBody('s', [t('user', 'hi')]).generationConfig.responseMimeType, undefined);
});

test('stream lines: text, thoughts skipped, blocks', () => {
  assert.deepEqual(parseLine('data: {"candidates":[{"content":{"parts":[{"text":"x","thought":true},{"text":"Hello"}]}}]}'), { text: 'Hello' });
  assert.deepEqual(parseLine('data: {"promptFeedback":{"blockReason":"SAFETY"}}'), { error: 'blocked' });
  assert.equal(parseLine('data: {bad'), null);
  assert.equal(parseLine(''), null);
});

test('errors and model names', () => {
  assert.equal(errorCode(400, '{"reason":"API_KEY_INVALID"}'), 'bad_key');
  assert.equal(errorCode(404), 'bad_model');
  assert.equal(errorCode(503), 'busy');
  assert.equal(errorCode(400, '{}'), 'generic');
  assert.ok(validModel('gemma-4-31b-it'));
  assert.ok(!validModel('../x'));
  assert.equal(modelLabel('gemini-2.5-pro'), 'Gemini 2.5 Pro');
});
