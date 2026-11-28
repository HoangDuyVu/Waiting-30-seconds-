-- Experience points that grow each user's Tofu. One row per award; the total is the sum.
-- source: "lesson:<id>" (quiz points, 10 per right answer, only the part above the previous best)
--         "check:<id>" (a finished message check)
CREATE TABLE xp_events (
  id         UUID PRIMARY KEY,
  user_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  source     VARCHAR(160) NOT NULL,
  xp         INT NOT NULL,
  doubled    BOOLEAN NOT NULL,
  xp_date    DATE NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_xp_user ON xp_events(user_id);
