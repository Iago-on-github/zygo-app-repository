CREATE TABLE refresh_token_table (
    id                   UUID PRIMARY KEY,
    user_account_id      UUID        NOT NULL REFERENCES user_account_table (id),
    family_id            UUID        NOT NULL,
    replaced_by_id       UUID,
    expires_at           TIMESTAMPTZ NOT NULL,
    session_expires_at   TIMESTAMPTZ NOT NULL,
    created_at           TIMESTAMPTZ,
    used_at              TIMESTAMPTZ,
    token_revoked_reason VARCHAR(50),
    revoked_at           TIMESTAMPTZ
);

-- cria os indices

-- revokeFamily / existsByFamilyIdAndRevokedAtIsNull
CREATE INDEX IF NOT EXISTS idx_refresh_token_family_active
    ON refresh_token_table (family_id)
    WHERE revoked_at IS NULL;

-- revogação de todas as sessões do usuário
CREATE INDEX IF NOT EXISTS idx_refresh_token_user_account_active
    ON refresh_token_table (user_account_id)
    WHERE revoked_at IS NULL;

-- job deleteExpired
CREATE INDEX IF NOT EXISTS idx_refresh_token_expires_at
    ON refresh_token_table (expires_at);
