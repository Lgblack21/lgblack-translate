import type { Env } from './env.ts';
import { isAuthorized } from './auth.ts';
import { buildTranslationMessages, parseTranslateRequest, type TranslateRequest } from './translate.ts';
import { openAiTranslate } from './providers/openai.ts';
import { anthropicTranslate, createAnthropicClient } from './providers/anthropic.ts';
import { ProviderError } from './providers/errors.ts';

const VERSION = '0.2.0';

/**
 * LGBlack Translate gateway. Provider keys live only here (Cloudflare secrets).
 *   GET  /health        – public liveness + configuration status (no secrets)
 *   POST /v1/translate  – authenticated EN→ID contextual translation of 1–8 subtitle lines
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
          model: env.TRANSLATION_MODEL,
          priceConfigured: estimateCostUsd(env, { inputTokens: 0, outputTokens: 0 }) !== null,
          providerConfigured: Boolean(providerKey(env)),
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

      return json({ error: 'not_found' }, 404);
    } catch (e) {
      console.error('Unhandled error', e);
      return json({ error: 'internal_error' }, 500);
    }
  },
} satisfies ExportedHandler<Env>;

function providerKey(env: Env): string | undefined {
  if (env.TRANSLATION_PROVIDER === 'anthropic') return env.ANTHROPIC_API_KEY;
  if (env.TRANSLATION_PROVIDER === 'openai') return env.OPENAI_API_KEY;
  return undefined;
}

async function handleTranslate(request: Request, env: Env): Promise<Response> {
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return json({ error: 'invalid_json' }, 400);
  }
  const parsed = parseTranslateRequest(body);
  if (typeof parsed === 'string') return json({ error: 'bad_request', detail: parsed }, 400);

  const key = providerKey(env);
  if (env.TRANSLATION_PROVIDER !== 'anthropic' && env.TRANSLATION_PROVIDER !== 'openai') {
    return json({ error: 'provider_not_supported', detail: env.TRANSLATION_PROVIDER }, 501);
  }
  if (!key) return json({ error: 'provider_not_configured' }, 503);

  const started = Date.now();
  try {
    const { translations, usage } = await translate(env.TRANSLATION_PROVIDER, key, env.TRANSLATION_MODEL, parsed);
    return json({
      translations,
      text: translations.join('\n'),
      provider: env.TRANSLATION_PROVIDER,
      model: env.TRANSLATION_MODEL,
      latencyMs: Date.now() - started,
      usage: usage && { ...usage, costUsd: estimateCostUsd(env, usage) },
    });
  } catch (e) {
    if (e instanceof ProviderError) {
      console.warn(e.message);
      return json({ error: e.code, status: e.status }, e.status >= 400 && e.status < 600 ? e.status : 502);
    }
    throw e;
  }
}

interface Usage { inputTokens: number; outputTokens: number }

async function translate(
  provider: string, key: string, model: string, req: TranslateRequest,
): Promise<{ translations: string[]; usage?: Usage }> {
  if (provider === 'anthropic') {
    const r = await anthropicTranslate(createAnthropicClient(key), model, req);
    console.log(`anthropic ok lines=${req.lines.length} in=${r.inputTokens} out=${r.outputTokens}`);
    return { translations: r.translations, usage: { inputTokens: r.inputTokens, outputTokens: r.outputTokens } };
  }
  const out: string[] = [];
  for (const line of req.lines) out.push(await openAiTranslate(key, model, buildTranslationMessages(req, line)));
  return { translations: out };
}

/** Estimated USD cost from token counts and the configured price; null if no price is set. */
export function estimateCostUsd(env: Env, u: Usage): number | null {
  const pin = Number(env.PRICE_INPUT_USD_PER_MTOK);
  const pout = Number(env.PRICE_OUTPUT_USD_PER_MTOK);
  if (!env.PRICE_INPUT_USD_PER_MTOK || !env.PRICE_OUTPUT_USD_PER_MTOK || !isFinite(pin) || !isFinite(pout)) return null;
  return (u.inputTokens * pin + u.outputTokens * pout) / 1_000_000;
}

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });
}
