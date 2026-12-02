ALTER TABLE operations
    ADD COLUMN authorized_by UUID;

ALTER TABLE operations
    ADD CONSTRAINT fk_operations_authorized_by
        FOREIGN KEY (session_id, authorized_by)
        REFERENCES users(session_id, id),
    ADD CONSTRAINT operations_authorizer_required
        CHECK (
            status NOT IN ('AUTHORIZED', 'EXECUTED')
            OR authorized_by IS NOT NULL
        );
