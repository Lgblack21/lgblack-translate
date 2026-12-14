/**
 * End-to-end tests of the Worker handler with the real Anthropic SDK; only the network
 * (globalThis.fetch) is replaced, so request shape and error mapping are exercised.
 */
import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../src/index.ts';
import type { Env } from '../src/env.ts';

const env: Env = {
  TRANSLATION_PROVIDER: 'anthropic',
  TRANSLATION_MODEL: 'claude-haiku-5-5',
  ANTHROPIC_API_KEY: 'sk-ant-test',
  APP_TOKEN: 'app-token',
  PRICE_INPUT_USD_PER_MTOK: '0.10',
  PRICE_OUTPUT_USD_PER_MTOK: '0.50',
};
const realFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = realFetch; });

function claudeReply(text: string, stop = 'end_turn') {
  return {
    id: 'msg_1', type: 'message', role: 'assistant', model: 'claude-haiku-5-5',
    content: [{ type: 'thinking', thinking: '', signature: 'sig' }, { type: 'text', text }],
    stop_reason: stop, stop_sequence: null, stop_details: null,
    usage: { input_tokens: 120, output_tokens: 30 },
  };
}

function mockAnthropic(status: number, body: unknown, seen: Array<{ url: string; init: RequestInit }>) {
  globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
    seen.push({ url: String(input instanceof Request ? input.url : input), init: init ?? {} });
    return new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
  }) as typeof fetch;
}

function call(body: unknown, token = 'app-token') {
  return worker.fetch(new Request('https://gw.example/v1/translate', {
    method: 'POST',
    headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
    body: JSON.stringify(body),
  }), env);
}

test('translates a batch through Claude with structured output', async () => {
  const seen: Array<{ url: string; init: RequestInit }> = [];
  mockAnthropic(200, claudeReply('{"translations":["Awas!","Ayo pergi."]}'), seen);
  const res = await call({ lines: ['Watch out!', "Let's go."], context: { history: [{ source: 'Hi', target: 'Hai' }] } });
  assert.equal(res.status, 200);
  const data = await res.json() as {
    translations: string[]; provider: string;
    usage: { inputTokens: number; outputTokens: number; costUsd: number };
  };
  assert.deepEqual(data.translations, ['Awas!', 'Ayo pergi.']);
  assert.equal(data.usage.inputTokens, 120);
  assert.equal(data.usage.outputTokens, 30);
  // 120 × $0.10/M + 30 × $0.50/M
  assert.ok(Math.abs(data.usage.costUsd - 0.000027) < 1e-12);
  assert.equal(data.provider, 'anthropic');

  assert.equal(seen.length, 1);
  assert.match(seen[0].url, /\/v1\/messages$/);
  const sent = JSON.parse(String(seen[0].init.body));
  assert.equal(sent.model, 'claude-haiku-5-5');
  assert.equal(sent.output_config.format.type, 'json_schema');
  assert.equal(sent.output_config.effort, 'low');
  assert.equal(sent.temperature, undefined);
  assert.match(sent.messages[0].content, /EN: Hi\nID: Hai/);
  const headers = new Headers(seen[0].init.headers);
  // The SDK decides how to present the key (x-api-key or Authorization); it must be the Worker secret.
  assert.ok([headers.get('x-api-key'), headers.get('authorization')].some((v) => v?.includes('sk-ant-test')));
});

test('rejects a wrong app token without calling Claude', async () => {
  const seen: Array<{ url: string; init: RequestInit }> = [];
  mockAnthropic(200, claudeReply('{}'), seen);
  const res = await call({ lines: ['Hi'] }, 'wrong');
  assert.equal(res.status, 401);
  assert.equal(seen.length, 0);
});

test('refusal and wrong line count become errors (app falls back)', async () => {
  mockAnthropic(200, claudeReply('', 'refusal'), []);
  let res = await call({ lines: ['Hi'] });
  assert.equal(res.status, 422);
  assert.equal(((await res.json()) as { error: string }).error, 'refused');

  mockAnthropic(200, claudeReply('{"translations":["a","b"]}'), []);
  res = await call({ lines: ['Hi'] });
  assert.equal(res.status, 502);
});

test('maps Anthropic billing and rate-limit errors', async () => {
  mockAnthropic(429, { type: 'error', error: { type: 'rate_limit_error', message: 'slow down' } }, []);
  let res = await call({ lines: ['Hi'] });
  assert.equal(res.status, 429);
  assert.equal(((await res.json()) as { error: string }).error, 'rate_limited');

  mockAnthropic(402, { type: 'error', error: { type: 'billing_error', message: 'no credit' } }, []);
  res = await call({ lines: ['Hi'] });
  assert.equal(res.status, 402);
  assert.equal(((await res.json()) as { error: string }).error, 'credits_exhausted');
});

test('health reports configuration without secrets', async () => {
  const res = await worker.fetch(new Request('https://gw.example/health'), env);
  const text = await res.text();
  assert.match(text, /"providerConfigured":true/);
  assert.doesNotMatch(text, /sk-ant-test|app-token/);
});
