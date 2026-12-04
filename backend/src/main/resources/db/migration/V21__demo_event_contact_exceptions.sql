ALTER TABLE demo_workflows ADD COLUMN event_reported_at timestamptz;
ALTER TABLE demo_workflows ADD COLUMN event_reported_by uuid;
ALTER TABLE demo_beneficiary_cases ADD COLUMN notified_at timestamptz;
ALTER TABLE demo_beneficiary_cases ADD COLUMN acknowledged_at timestamptz;
ALTER TABLE demo_beneficiary_cases ADD COLUMN contact_channel varchar(20)
    CHECK (contact_channel IN ('APP','PHONE','EMAIL','ADVISOR'));
ALTER TABLE demo_beneficiary_cases ADD COLUMN receipt_status varchar(20) NOT NULL DEFAULT 'CLEAR'
    CHECK (receipt_status IN ('CLEAR','BLOCKED'));
ALTER TABLE demo_beneficiary_cases ADD COLUMN receipt_reason varchar(500);

-- Sessions already in progress keep their established flow.
UPDATE demo_workflows SET event_reported_at=NOW() WHERE event_reported_at IS NULL;
UPDATE demo_beneficiary_cases c SET notified_at=NOW(),acknowledged_at=NOW(),contact_channel='APP'
FROM demo_workflows w WHERE w.session_id=c.session_id AND w.portfolio_id=c.portfolio_id;
