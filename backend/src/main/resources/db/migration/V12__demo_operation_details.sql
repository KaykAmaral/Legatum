ALTER TABLE demo_workflows
    ADD COLUMN operation_beneficiary_id UUID,
    ADD COLUMN operation_amount NUMERIC(19,2),
    ADD COLUMN operation_penalty_rate NUMERIC(7,4),
    ADD COLUMN operation_penalty_amount NUMERIC(19,2),
    ADD COLUMN operation_net_amount NUMERIC(19,2),
    ADD COLUMN operation_destination VARCHAR(200),
    ADD FOREIGN KEY (session_id, operation_beneficiary_id) REFERENCES users(session_id, id);
