import Anthropic from '@anthropic-ai/sdk';
import { BATCH_SCHEMA, buildBatchUserMessage, parseBatchAnswer, systemPrompt, type TranslateRequest } from '../translate.ts';
import { ProviderError } from './errors.ts';

export interface BatchTranslation {
  translations: string[];
  inputTokens: number;
  outputTokens: number;
}

/** Client tuned for live subtitles: fail fast so the app can fall back to its offline translator. */
export function createAnthropicClient(apiKey: string): Anthropic {
  return new Anthropic({ apiKey, baseURL: 'https://api.anthropic.com', maxRetries: 1, timeout: 15_000 });
}

/**
 * Translates a batch of subtitle lines with Claude (default model: Claude Haiku 5.5) using
 * structured output, so the answer is always {"translations": [...]} with one entry per line.
 */
export async function anthropicTranslate(
  client: Anthropic,
  model: string,
  req: TranslateRequest,
): Promise<BatchTranslation> {
  let response: Anthropic.Message;
  try {
    response = await client.messages.create({
      model,
      // Room for adaptive thinking plus up to 8 subtitle lines.
      max_tokens: 4096,
      system: systemPrompt(req),
      messages: [{ role: 'user', content: buildBatchUserMessage(req) }],
      output_config: {
        effort: 'low', // short, latency-sensitive task
        format: { type: 'json_schema', schema: BATCH_SCHEMA },
      },
    });
  } catch (e) {
    throw mapError(e);
  }

  if (response.stop_reason === 'refusal') {
    throw new ProviderError(`Claude declined (category: ${response.stop_details?.category ?? 'none'})`, 422, 'refused');
  }
  if (response.stop_reason === 'max_tokens') {
    throw new ProviderError('Claude answer was cut off at max_tokens', 502);
  }
  const text = response.content.flatMap((b) => (b.type === 'text' ? [b.text] : [])).join('');
  const parsed = parseBatchAnswer(text, req.lines.length);
  if (typeof parsed === 'string') throw new ProviderError(`Claude ${parsed}`, 502);
  return {
    translations: parsed,
    inputTokens: response.usage.input_tokens,
    outputTokens: response.usage.output_tokens,
  };
}

function mapError(e: unknown): ProviderError {
  if (e instanceof Anthropic.AuthenticationError || e instanceof Anthropic.PermissionDeniedError) {
    return new ProviderError(`Anthropic rejected the API key: ${e.message}`, 503, 'provider_auth');
  }
  if (e instanceof Anthropic.PaymentRequiredError) {
    return new ProviderError(`Anthropic billing: ${e.message}`, 402, 'credits_exhausted');
  }
  if (e instanceof Anthropic.RateLimitError) {
    return new ProviderError(`Anthropic rate limit: ${e.message}`, 429, 'rate_limited');
  }
  if (e instanceof Anthropic.BadRequestError) {
    return new ProviderError(`Anthropic bad request: ${e.message}`, 502);
  }
  if (e instanceof Anthropic.APIConnectionError) {
    return new ProviderError(`Anthropic unreachable: ${e.message}`, 504, 'provider_unreachable');
  }
  if (e instanceof Anthropic.APIError) {
    return new ProviderError(`Anthropic HTTP ${e.status}: ${e.message}`, 502);
  }
  return new ProviderError(`Unexpected error: ${String(e)}`, 500, 'internal_error');
}
