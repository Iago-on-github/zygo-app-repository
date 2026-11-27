-- email aceita null
ALTER TABLE user_account_table
ALTER COLUMN email DROP NOT NULL;

-- adiciona os novos dados de inatividade na table
ALTER TABLE user_account_table
    ADD COLUMN IF NOT EXISTS inactivity_state varchar(50) DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS inactivity_stage_at TIMESTAMP WITH TIME ZONE DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS anonymized_at TIMESTAMP WITH TIME ZONE DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS first_joined_customer_at TIMESTAMP WITH TIME ZONE DEFAULT NULL;

-- nova check adicionado para apenas aceitar null no email qd o campo de anonimação estiver preenchido
ALTER TABLE user_account_table
ADD CONSTRAINT chk_email_requires_anonymized_account CHECK (
    email IS NOT NULL OR anonymized_at IS NOT NULL
    );

-- preenche as entidades que já existem com registro de entrada no customer
UPDATE user_account_table
    SET first_joined_Customer_at = CURRENT_TIMESTAMP
    WHERE first_joined_Customer_at IS NULL;

-- index usado pelo job filtra as contas não anonimizadas a partir do last_activity_at
CREATE INDEX IF NOT EXISTS idx_accounts_filtered_by_last_activity
    ON user_account_table (last_activity_at)
    WHERE last_activity_at IS NOT NULL
    AND anonymized_at IS NULL;

DROP INDEX IF EXISTS idx_user_account_last_activity_at_active;