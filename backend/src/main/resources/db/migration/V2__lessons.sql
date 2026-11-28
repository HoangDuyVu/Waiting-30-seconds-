-- Quizzes for lessons (scam cards and "what to do after being scammed" guides).
-- One quiz per lesson, shared by all users: made once (by Claude, or by the rule-based maker) and reused.
CREATE TABLE quizzes (
  lesson_id      VARCHAR(120) PRIMARY KEY,
  questions_json VARCHAR(20000) NOT NULL,
  made_by        VARCHAR(20) NOT NULL,
  created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

-- What each user has read and their best quiz score.
CREATE TABLE lesson_progress (
  id          UUID PRIMARY KEY,
  user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  lesson_id   VARCHAR(120) NOT NULL,
  read_at     TIMESTAMP WITH TIME ZONE,
  best_score  INT,
  attempts    INT NOT NULL,
  updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
  CONSTRAINT uq_progress_user_lesson UNIQUE (user_id, lesson_id)
);
