export interface Env {
  /** "anthropic" (default, Claude Haiku 5.5) or "openai". */
  TRANSLATION_PROVIDER: string;
  TRANSLATION_MODEL: string;
  ANTHROPIC_API_KEY?: string;
  OPENAI_API_KEY?: string;
  APP_TOKEN?: string;
}
