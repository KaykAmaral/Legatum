CREATE UNIQUE INDEX uq_open_case_contestation_by_submitter
    ON contestations(session_id, submitted_by, case_id)
    WHERE case_id IS NOT NULL AND status IN ('OPEN', 'UNDER_REVIEW');

CREATE UNIQUE INDEX uq_open_event_contestation_by_submitter
    ON contestations(session_id, submitted_by, event_id)
    WHERE event_id IS NOT NULL AND status IN ('OPEN', 'UNDER_REVIEW');
