export interface Env {
  /** "anthropic" (default, Claude Haiku 5.5) or "openai". */
  TRANSLATION_PROVIDER: string;
  TRANSLATION_MODEL: string;
  /** USD per million tokens, used to report the cost of each request to the app. */
  PRICE_INPUT_USD_PER_MTOK?: string;
  PRICE_OUTPUT_USD_PER_MTOK?: string;
  ANTHROPIC_API_KEY?: string;
  OPENAI_API_KEY?: string;
  APP_TOKEN?: string;
}
