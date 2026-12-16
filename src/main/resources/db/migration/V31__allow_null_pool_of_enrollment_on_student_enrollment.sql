-- o número da matrícula é limpo (NULL) quando os dados do estudante são removidos; no cadastro continua obrigatório (validado no DTO)
ALTER TABLE IF EXISTS student_enrollment_table ALTER COLUMN pool_of_enrollment DROP NOT NULL;
