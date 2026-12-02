CREATE INDEX idx_audit_events_case_sequence
    ON audit_events(session_id, case_id, sequence_number);

CREATE INDEX idx_audit_events_entity
    ON audit_events(session_id, entity_type, entity_id);
