ALTER TABLE push_notification_device_tokens
    ADD COLUMN IF NOT EXISTS deactivated_at TIMESTAMPTZ;

ALTER TABLE push_notification_device_tokens
    ADD COLUMN IF NOT EXISTS last_registered_at TIMESTAMPTZ;

UPDATE push_notification_device_tokens
SET last_registered_at = CURRENT_DATE
WHERE last_registered_at IS NULL;