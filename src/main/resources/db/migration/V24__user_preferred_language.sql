ALTER TABLE users
    ADD COLUMN preferred_language varchar(5)
        CONSTRAINT chk_users_preferred_language_valid
        CHECK (preferred_language IN ('en', 'vi'));
