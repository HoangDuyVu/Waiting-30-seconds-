-- Users can suggest an article or video about a scam for "Lướt tin". A screening agent checks each one first:
-- a suggestion it keeps waits as PENDING for a team member, one it filters out is kept as REJECTED (so the same
-- link is not screened twice) and the team can still look at it. Nothing a user suggests goes live without a person.
ALTER TABLE scam_feed_items ADD COLUMN suggested_by UUID REFERENCES users(id) ON DELETE SET NULL;
-- The user's own words on why it is worth showing (checked by the input guard, shown only to the team).
ALTER TABLE scam_feed_items ADD COLUMN suggest_note VARCHAR(300);
-- The screening: OK (looks right), UNSURE (a person should look closely) or REJECT; why; by "ai" or "rules".
ALTER TABLE scam_feed_items ADD COLUMN screen_verdict VARCHAR(10);
ALTER TABLE scam_feed_items ADD COLUMN screen_reason VARCHAR(300);
ALTER TABLE scam_feed_items ADD COLUMN screen_by VARCHAR(10);
CREATE INDEX ix_scam_feed_suggested ON scam_feed_items(suggested_by, found_at);
