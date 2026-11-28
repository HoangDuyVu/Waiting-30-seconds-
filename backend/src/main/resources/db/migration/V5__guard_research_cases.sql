-- Audit log: what each agent and each guarded request did, allowed or blocked. Never holds message text.
CREATE TABLE audit_log (
  id         UUID PRIMARY KEY,
  user_id    UUID,
  actor      VARCHAR(40) NOT NULL,
  action     VARCHAR(80) NOT NULL,
  allowed    BOOLEAN NOT NULL,
  detail     VARCHAR(500),
  created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_audit_time ON audit_log(created_at);

-- Anonymized real cases that users chose to share. Linked to the scam card they match.
CREATE TABLE community_cases (
  id          UUID PRIMARY KEY,
  user_id     UUID REFERENCES users(id) ON DELETE CASCADE,
  story       VARCHAR(2000) NOT NULL,
  signals     VARCHAR(200),
  card_id     VARCHAR(120),
  match_score DOUBLE PRECISION,
  source      VARCHAR(20) NOT NULL,
  status      VARCHAR(20) NOT NULL,
  mode        VARCHAR(20) NOT NULL,
  created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_cases_card ON community_cases(card_id, created_at);
CREATE INDEX ix_cases_user ON community_cases(user_id);

-- One row per run of the daily research agent.
CREATE TABLE research_runs (
  id          UUID PRIMARY KEY,
  started_at  TIMESTAMP WITH TIME ZONE NOT NULL,
  finished_at TIMESTAMP WITH TIME ZONE,
  trigger_by  VARCHAR(20) NOT NULL,
  found       INT NOT NULL,
  drafted     INT NOT NULL,
  status      VARCHAR(20) NOT NULL,
  note        VARCHAR(2000)
);
