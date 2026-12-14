import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  buildBatchUserMessage, buildTranslationMessages, parseBatchAnswer, parseTranslateRequest,
} from '../src/translate.ts';
import { isAuthorized } from '../src/auth.ts';

test('rejects missing or invalid lines', () => {
  assert.equal(typeof parseTranslateRequest({}), 'string');
  assert.equal(typeof parseTranslateRequest({ text: '   ' }), 'string');
  assert.equal(typeof parseTranslateRequest(null), 'string');
  assert.equal(typeof parseTranslateRequest({ lines: [] }), 'string');
  assert.equal(typeof parseTranslateRequest({ lines: ['ok', 3] }), 'string');
  assert.equal(typeof parseTranslateRequest({ lines: Array(9).fill('x') }), 'string');
  assert.equal(typeof parseTranslateRequest({ lines: ['x'.repeat(501)] }), 'string');
  assert.equal(typeof parseTranslateRequest({ lines: Array(5).fill('x'.repeat(450)) }), 'string');
});

test('single text is accepted as one line; defaults and trimmed history', () => {
  const history = Array.from({ length: 20 }, (_, i) => ({ source: `s${i}`, target: `t${i}` }));
  const r = parseTranslateRequest({ text: ' Hello ', context: { history, glossary: { Kratos: 'Kratos', bad: 1 } } });
  if (typeof r === 'string') throw new Error(r);
  assert.deepEqual(r.lines, ['Hello']);
  assert.equal(r.targetLanguage, 'id');
  assert.equal(r.history.length, 8);
  assert.equal(r.history[0].source, 's12');
  assert.deepEqual(r.glossary, { Kratos: 'Kratos' });
});

test('builds single-line chat messages with history and glossary', () => {
  const r = parseTranslateRequest({ lines: ['Watch out!'], context: { history: [{ source: 'Hi', target: 'Hai' }], glossary: { Ellie: 'Ellie' } } });
  if (typeof r === 'string') throw new Error(r);
  const m = buildTranslationMessages(r, r.lines[0]);
  assert.equal(m[0].role, 'system');
  assert.match(m[0].content, /Indonesian/);
  assert.match(m[0].content, /"Ellie" → "Ellie"/);
  assert.deepEqual(m.slice(1).map((x) => x.role), ['user', 'assistant', 'user']);
  assert.equal(m.at(-1)?.content, 'Watch out!');
});

test('batch user message lists context and lines as JSON', () => {
  const r = parseTranslateRequest({ lines: ['Run!', 'He said "go"'], context: { history: [{ source: 'Hi', target: 'Hai' }] } });
  if (typeof r === 'string') throw new Error(r);
  const msg = buildBatchUserMessage(r);
  assert.match(msg, /EN: Hi\nID: Hai/);
  assert.match(msg, /exactly 2 string/);
  assert.ok(msg.endsWith(JSON.stringify(['Run!', 'He said "go"'])));
});

test('batch answer validation', () => {
  assert.deepEqual(parseBatchAnswer('{"translations":[" Lari! ","Ayo"]}', 2), ['Lari!', 'Ayo']);
  assert.equal(typeof parseBatchAnswer('{"translations":["a"]}', 2), 'string');
  assert.equal(typeof parseBatchAnswer('{"translations":[1,2]}', 2), 'string');
  assert.equal(typeof parseBatchAnswer('not json', 1), 'string');
});

test('auth', () => {
  assert.equal(isAuthorized('Bearer abc', 'abc'), true);
  assert.equal(isAuthorized('Bearer abd', 'abc'), false);
  assert.equal(isAuthorized('abc', 'abc'), false);
  assert.equal(isAuthorized('Bearer abc', undefined), false);
  assert.equal(isAuthorized(null, 'abc'), false);
});
