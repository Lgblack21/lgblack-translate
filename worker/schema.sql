-- D1 schema planned for Milestone 2 (apply with: npx wrangler d1 execute lgblack --file=schema.sql)
CREATE TABLE IF NOT EXISTS sessions (
  id TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  source_lang TEXT NOT NULL DEFAULT 'en',
  target_lang TEXT NOT NULL DEFAULT 'id',
  domain TEXT NOT NULL DEFAULT 'game'
);

CREATE TABLE IF NOT EXISTS subtitle_lines (
  id TEXT PRIMARY KEY,
  session_id TEXT NOT NULL REFERENCES sessions(id),
  created_at INTEGER NOT NULL,
  source_text TEXT NOT NULL,
  translated_text TEXT,
  latency_ms INTEGER
);
CREATE INDEX IF NOT EXISTS idx_lines_session ON subtitle_lines(session_id, created_at);
