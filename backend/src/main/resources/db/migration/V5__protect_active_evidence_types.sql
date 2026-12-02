CREATE UNIQUE INDEX uq_evidences_active_type_per_case
    ON evidences(case_id, type)
    WHERE status IN ('PENDING', 'APPROVED');
