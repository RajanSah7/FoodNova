-- Student self sign-up: one account per register number.
CREATE UNIQUE INDEX uq_user_register_no ON app_user (register_no);
