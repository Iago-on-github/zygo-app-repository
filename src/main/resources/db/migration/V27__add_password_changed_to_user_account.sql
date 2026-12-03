ALTER TABLE user_account_table
    ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;