import type { Env } from './env.ts';
import { isAuthorized } from './auth.ts';
import { buildTranslationMessages, parseTranslateRequest } from './translate.ts';
import { openAiTranslate, ProviderError } from './providers/openai.ts';

const VERSION = '0.1.0';

/**
 * LGBlack Translate gateway.
 *   GET  /health        – public liveness + configuration status (no secrets)
 *   POST /v1/translate  – authenticated EN→ID contextual translation
 *   GET  /v1/stream     – WebSocket streaming ASR (Milestone 2, returns 501 for now)
 */
export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    try {
      if (url.pathname === '/health' && request.method === 'GET') {
        return json({
          ok: true,
          version: VERSION,
          translationProvider: env.TRANSLATION_PROVIDER,
          providerConfigured: Boolean(env.OPENAI_API_KEY),
          authConfigured: Boolean(env.APP_TOKEN),
        });
      }

      if (url.pathname.startsWith('/v1/')) {
        if (!isAuthorized(request.headers.get('authorization'), env.APP_TOKEN)) {
          return json({ error: 'unauthorized' }, 401);
        }
      }

      if (url.pathname === '/v1/translate' && request.method === 'POST') {
        return await handleTranslate(request, env);
      }

      if (url.pathname === '/v1/stream') {
        return json({ error: 'not_implemented', detail: 'Streaming speech recognition arrives in Milestone 2' }, 501);
      }

      return json({ error: 'not_found' }, 404);
    } catch (e) {
      console.error('Unhandled error', e);
      return json({ error: 'internal_error' }, 500);
    }
  },
} satisfies ExportedHandler<Env>;

async function handleTranslate(request: Request, env: Env): Promise<Response> {
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return json({ error: 'invalid_json' }, 400);
  }
  const parsed = parseTranslateRequest(body);
  if (typeof parsed === 'string') return json({ error: 'bad_request', detail: parsed }, 400);

  if (env.TRANSLATION_PROVIDER !== 'openai') {
    return json({ error: 'provider_not_supported', detail: env.TRANSLATION_PROVIDER }, 501);
  }
  if (!env.OPENAI_API_KEY) return json({ error: 'provider_not_configured' }, 503);

  const started = Date.now();
  try {
    const text = await openAiTranslate(env.OPENAI_API_KEY, env.TRANSLATION_MODEL, buildTranslationMessages(parsed));
    return json({ text, provider: 'openai', model: env.TRANSLATION_MODEL, latencyMs: Date.now() - started });
  } catch (e) {
    if (e instanceof ProviderError) {
      console.warn(e.message);
      return json({ error: 'provider_error', status: e.status }, 502);
    }
    throw e;
  }
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });
}
