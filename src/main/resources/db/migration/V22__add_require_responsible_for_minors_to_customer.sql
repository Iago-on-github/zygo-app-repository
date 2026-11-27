ALTER TABLE customer_table
    ADD COLUMN IF NOT EXISTS require_responsible_for_minor_student BOOLEAN
    DEFAULT FALSE NOT NULL;

ALTER TABLE customer_table
    ADD COLUMN IF NOT EXISTS require_responsible_for_minor_student_since DATE;

-- constraint para impedir que o 'require_responsible_for_minor_student_since' tenha valor definido quando o
-- 'require_responsible_for_minor_student' for false
ALTER TABLE customer_table
    ADD CONSTRAINT chk_require_responsible_for_minor_student
    CHECK (
        (require_responsible_for_minor_student = FALSE AND require_responsible_for_minor_student_since IS NULL)
        OR (require_responsible_for_minor_student = TRUE AND require_responsible_for_minor_student_since IS NOT NULL)
    );