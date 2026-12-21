ALTER TABLE customer_table
 ADD CONSTRAINT active_customer_requires_city
    CHECK ( status <> 'ACTIVE' OR city_id IS NOT NULL );