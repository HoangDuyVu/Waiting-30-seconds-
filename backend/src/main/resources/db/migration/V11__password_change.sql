-- Tokens issued before the last password change are refused, so changing the password signs out other devices.
ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMP WITH TIME ZONE;
