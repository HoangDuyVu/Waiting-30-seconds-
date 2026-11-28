-- Runs on H2 (PostgreSQL mode) for local use and on PostgreSQL in production.

CREATE TABLE users (
  id            UUID PRIMARY KEY,
  email         VARCHAR(200) UNIQUE,
  password_hash VARCHAR(200),
  name          VARCHAR(100) NOT NULL,
  guest         BOOLEAN NOT NULL,
  role          VARCHAR(20) NOT NULL,
  created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

-- AI usage per user per day: the daily quota and the token/cost ledger.
CREATE TABLE usage_days (
  id             UUID PRIMARY KEY,
  user_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  usage_date     DATE NOT NULL,
  actions        INT NOT NULL,
  input_tokens   BIGINT NOT NULL,
  output_tokens  BIGINT NOT NULL,
  cached_tokens  BIGINT NOT NULL,
  llm_calls      INT NOT NULL,
  cost_micros    BIGINT NOT NULL,
  CONSTRAINT uq_usage_user_day UNIQUE (user_id, usage_date)
);

-- The 5 onboarding answers and the assessment computed from them.
CREATE TABLE profiles (
  user_id      UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  answers_json VARCHAR(4000) NOT NULL,
  score        DOUBLE PRECISION NOT NULL,
  risk_level   INT NOT NULL,
  updated_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Results only. The message text itself is never stored.
CREATE TABLE check_records (
  id           UUID PRIMARY KEY,
  user_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  kind         VARCHAR(20) NOT NULL,
  risk_level   INT NOT NULL,
  score        INT NOT NULL,
  signal_codes VARCHAR(200) NOT NULL,
  card_id      VARCHAR(80),
  title        VARCHAR(200) NOT NULL,
  input_tokens  BIGINT NOT NULL,
  output_tokens BIGINT NOT NULL,
  created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_check_records_user ON check_records(user_id, created_at);

-- The scam-card knowledge base: news feed and RAG source. Only PUBLISHED cards are served.
CREATE TABLE scam_cards (
  id           VARCHAR(80) PRIMARY KEY,
  title        VARCHAR(300) NOT NULL,
  grp          VARCHAR(60) NOT NULL,
  summary      VARCHAR(1000) NOT NULL,
  targets_json VARCHAR(2000) NOT NULL,
  steps_json   VARCHAR(8000) NOT NULL,
  phrases_json VARCHAR(8000) NOT NULL,
  signals_json VARCHAR(500) NOT NULL,
  verify       VARCHAR(1000) NOT NULL,
  source_name  VARCHAR(300) NOT NULL,
  source_url   VARCHAR(500),
  warned_at    DATE,
  hot          BOOLEAN NOT NULL,
  icon         VARCHAR(40) NOT NULL,
  status       VARCHAR(20) NOT NULL,
  created_by   VARCHAR(20) NOT NULL,
  created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Community reports of accounts, phone numbers and links used by scammers.
CREATE TABLE reports (
  id          UUID PRIMARY KEY,
  kind        VARCHAR(20) NOT NULL,
  value_norm  VARCHAR(300) NOT NULL,
  user_id     UUID REFERENCES users(id) ON DELETE SET NULL,
  demo        BOOLEAN NOT NULL,
  created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_reports_value ON reports(kind, value_norm);
