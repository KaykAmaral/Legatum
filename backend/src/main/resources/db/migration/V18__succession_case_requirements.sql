-- Existing cases retain the original three-document contract.
ALTER TABLE succession_cases
    ADD COLUMN required_document_count smallint NOT NULL DEFAULT 3 CHECK (required_document_count IN (2,3,5)),
    ADD COLUMN fiscal_approved_at timestamptz,
    ADD COLUMN fiscal_approved_by uuid,
    ADD FOREIGN KEY (session_id,fiscal_approved_by) REFERENCES users(session_id,id),
    ADD CHECK ((fiscal_approved_at IS NULL) = (fiscal_approved_by IS NULL));

ALTER TABLE evidences DROP CONSTRAINT evidences_type_check;
ALTER TABLE evidences ADD CHECK (type IN ('DEATH_NOTIFICATION','IDENTITY_PROOF','RELATIONSHIP_PROOF',
    'ADDITIONAL_PROOF_1','ADDITIONAL_PROOF_2'));
