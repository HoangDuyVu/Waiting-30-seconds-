-- Reports keep what the user typed (for display), the bank for account numbers, where the report came from
-- (form / chat / check) and a short note on the trick. One user reports a value once.
ALTER TABLE reports ADD COLUMN display_value VARCHAR(200);
ALTER TABLE reports ADD COLUMN bank VARCHAR(40);
ALTER TABLE reports ADD COLUMN source VARCHAR(20);
ALTER TABLE reports ADD COLUMN note VARCHAR(300);
CREATE INDEX ix_reports_user ON reports(user_id);
