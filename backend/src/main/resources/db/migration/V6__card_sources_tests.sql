-- Each scam card keeps every source it was checked against (org, title, url, date) and the
-- "reaction tests": messages the user can send to see how the other person reacts.
ALTER TABLE scam_cards ADD COLUMN sources_json VARCHAR(4000);
ALTER TABLE scam_cards ADD COLUMN tests_json VARCHAR(4000);
