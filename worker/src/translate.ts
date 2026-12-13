/** Pure request validation and prompt construction (unit-tested, no network). */

export interface TranslateRequest {
  text: string;
  sourceLanguage: string;
  targetLanguage: string;
  domain: string;
  history: Array<{ source: string; target: string }>;
  glossary: Record<string, string>;
}

export interface ChatMessage {
  role: 'system' | 'user' | 'assistant';
  content: string;
}

const MAX_TEXT = 2000;
const MAX_HISTORY = 8;

export function parseTranslateRequest(body: unknown): TranslateRequest | string {
  if (typeof body !== 'object' || body === null) return 'Body must be a JSON object';
  const b = body as Record<string, unknown>;
  if (typeof b.text !== 'string' || b.text.trim() === '') return '"text" is required';
  if (b.text.length > MAX_TEXT) return `"text" exceeds ${MAX_TEXT} characters`;

  const ctx = (typeof b.context === 'object' && b.context !== null ? b.context : {}) as Record<string, unknown>;
  const history = Array.isArray(ctx.history)
    ? ctx.history
        .filter((h): h is { source: string; target: string } =>
          typeof h === 'object' && h !== null &&
          typeof (h as any).source === 'string' && typeof (h as any).target === 'string')
        .slice(-MAX_HISTORY)
    : [];
  const glossary: Record<string, string> = {};
  if (typeof ctx.glossary === 'object' && ctx.glossary !== null) {
    for (const [k, v] of Object.entries(ctx.glossary as Record<string, unknown>)) {
      if (typeof v === 'string') glossary[k] = v;
    }
  }
  return {
    text: b.text.trim(),
    sourceLanguage: typeof ctx.sourceLanguage === 'string' ? ctx.sourceLanguage : 'en',
    targetLanguage: typeof ctx.targetLanguage === 'string' ? ctx.targetLanguage : 'id',
    domain: typeof ctx.domain === 'string' ? ctx.domain : 'game',
    history,
    glossary,
  };
}

export function buildTranslationMessages(req: TranslateRequest): ChatMessage[] {
  const glossaryLines = Object.entries(req.glossary).map(([k, v]) => `- "${k}" → "${v}"`);
  const system = [
    `You translate ${req.domain} dialogue subtitles from English to natural, conversational Indonesian (Bahasa Indonesia).`,
    'Preserve meaning, tone and emotion. Translate slang and idioms to natural Indonesian equivalents.',
    'Keep character names, proper nouns and common gaming terms (e.g. HP, XP, boss, quest) when Indonesians normally keep them.',
    'Keep it short enough to read as a subtitle. Output ONLY the translation, no quotes or notes.',
    glossaryLines.length ? `Fixed glossary:\n${glossaryLines.join('\n')}` : '',
  ].filter(Boolean).join('\n');

  const messages: ChatMessage[] = [{ role: 'system', content: system }];
  for (const h of req.history) {
    messages.push({ role: 'user', content: h.source }, { role: 'assistant', content: h.target });
  }
  messages.push({ role: 'user', content: req.text });
  return messages;
}
