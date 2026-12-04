ALTER TABLE demo_documents DROP CONSTRAINT demo_documents_type_check;
ALTER TABLE demo_documents ADD CONSTRAINT demo_documents_type_check
    CHECK (type IN ('DEATH_NOTIFICATION', 'IDENTITY_PROOF', 'RELATIONSHIP_PROOF', 'ADDITIONAL_PROOF_1', 'ADDITIONAL_PROOF_2'));
