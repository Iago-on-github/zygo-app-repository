CREATE TABLE IF NOT EXISTS account_removal_audit_table (
    id UUID PRIMARY KEY,
    user_account_id UUID NOT NULL,
    action VARCHAR(50) NOT NULL,
    audit_reason VARCHAR(50) NOT NULL,
    executed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_account_removal_audit_user_account_id
    ON account_removal_audit_table (user_account_id)
    WHERE user_account_id IS NOT NULL;