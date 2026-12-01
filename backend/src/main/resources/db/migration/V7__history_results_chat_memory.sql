-- The result of a check, so it can be reopened from the history. Never the message: quotes have long numbers
-- masked and links are kept as their domain only.
ALTER TABLE check_records ADD COLUMN result_json VARCHAR(200000);

-- Tofu's compressed memory of a user's two most recent chat sessions (short notes, numbers masked), so a chat
-- can be continued later. The chat itself stays on the user's device.
CREATE TABLE chat_memories (
  id          VARCHAR(140) PRIMARY KEY,
  user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  memory_json VARCHAR(8000) NOT NULL,
  updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_chat_memories_user ON chat_memories(user_id, updated_at);
