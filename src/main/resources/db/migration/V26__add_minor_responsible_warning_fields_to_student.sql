ALTER TABLE student_table
    ADD COLUMN IF NOT EXISTS minor_responsible_warning_stage varchar(50);

ALTER TABLE student_table
    ADD COLUMN IF NOT EXISTS minor_responsible_warned_limit_date DATE