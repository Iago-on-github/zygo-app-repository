ALTER TABLE sensitive_operations_table
DROP CONSTRAINT sensitive_operations_table_sensitive_operation_type_check;

ALTER TABLE sensitive_operations_table
    ADD CONSTRAINT sensitive_operations_table_sensitive_operation_type_check
        CHECK (
            sensitive_operation_type IN (
                                         'CREATE_PLATFORM_ADMIN',
                                         'UPDATE_PLATFORM_ADMIN',
                                         'DELETE_PLATFORM_ADMIN',
                                         'LEAVE_CUSTOMER',
                                         'CHANGE_CUSTOMER_PLAN',
                                         'DELETE_DOMAIN_ACCOUNT',
                                         'CUSTOMER_DEACTIVATED',
                                         'CUSTOMER_ACTIVATE'
                )
            );
