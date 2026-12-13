import type { ChatMessage } from '../translate.ts';

/**
 * Calls the OpenAI Chat Completions API. Written against the public API contract;
 * it has NOT been exercised against the live API in this repository's CI (no key there).
 */
export async function openAiTranslate(apiKey: string, model: string, messages: ChatMessage[]): Promise<string> {
  const res = await fetch('https://api.openai.com/v1/chat/completions', {
    method: 'POST',
    headers: { 'content-type': 'application/json', authorization: `Bearer ${apiKey}` },
    body: JSON.stringify({ model, messages, temperature: 0.3 }),
  });
  if (!res.ok) {
    const detail = (await res.text()).slice(0, 300);
    throw new ProviderError(`OpenAI HTTP ${res.status}: ${detail}`, res.status);
  }
  const data = (await res.json()) as { choices?: Array<{ message?: { content?: string } }> };
  const text = data.choices?.[0]?.message?.content?.trim();
  if (!text) throw new ProviderError('OpenAI returned an empty translation', 502);
  return text;
}

export class ProviderError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}
