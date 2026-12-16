-- ao sair de um customer o perfil fica como histórico e a conta é desvinculada (user_account_id = NULL)
ALTER TABLE IF EXISTS student_table ALTER COLUMN user_account_id DROP NOT NULL;
ALTER TABLE IF EXISTS driver_table ALTER COLUMN user_account_id DROP NOT NULL;
ALTER TABLE IF EXISTS administrator_table ALTER COLUMN user_account_id DROP NOT NULL;
ALTER TABLE IF EXISTS responsible_adult_table ALTER COLUMN user_account_id DROP NOT NULL;
