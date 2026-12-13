import { test } from 'node:test';
import assert from 'node:assert/strict';
import { buildTranslationMessages, parseTranslateRequest } from '../src/translate.ts';
import { isAuthorized } from '../src/auth.ts';

test('rejects missing text', () => {
  assert.equal(typeof parseTranslateRequest({}), 'string');
  assert.equal(typeof parseTranslateRequest({ text: '   ' }), 'string');
  assert.equal(typeof parseTranslateRequest(null), 'string');
});

test('parses defaults and trims history', () => {
  const history = Array.from({ length: 20 }, (_, i) => ({ source: `s${i}`, target: `t${i}` }));
  const r = parseTranslateRequest({ text: ' Hello ', context: { history, glossary: { Kratos: 'Kratos', bad: 1 } } });
  assert.notEqual(typeof r, 'string');
  if (typeof r === 'string') return;
  assert.equal(r.text, 'Hello');
  assert.equal(r.targetLanguage, 'id');
  assert.equal(r.history.length, 8);
  assert.equal(r.history[0].source, 's12');
  assert.deepEqual(r.glossary, { Kratos: 'Kratos' });
});

test('builds system + history + user messages', () => {
  const r = parseTranslateRequest({ text: 'Watch out!', context: { history: [{ source: 'Hi', target: 'Hai' }], glossary: { Ellie: 'Ellie' } } });
  if (typeof r === 'string') throw new Error(r);
  const m = buildTranslationMessages(r);
  assert.equal(m[0].role, 'system');
  assert.match(m[0].content, /Indonesian/);
  assert.match(m[0].content, /"Ellie" → "Ellie"/);
  assert.deepEqual(m.slice(1).map((x) => x.role), ['user', 'assistant', 'user']);
  assert.equal(m.at(-1)?.content, 'Watch out!');
});

test('auth', () => {
  assert.equal(isAuthorized('Bearer abc', 'abc'), true);
  assert.equal(isAuthorized('Bearer abd', 'abc'), false);
  assert.equal(isAuthorized('abc', 'abc'), false);
  assert.equal(isAuthorized('Bearer abc', undefined), false);
  assert.equal(isAuthorized(null, 'abc'), false);
});
