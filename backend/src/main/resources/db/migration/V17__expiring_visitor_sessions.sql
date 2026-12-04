-- Only newly issued, disposable visits are eligible for automatic removal.
ALTER TABLE demo_sessions ADD COLUMN disposable BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX demo_sessions_disposable_expiry ON demo_sessions(expires_at) WHERE disposable;

ALTER TABLE demo_beneficiary_cases ADD COLUMN legacy_revalidation BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE demo_beneficiary_cases c SET legacy_revalidation=TRUE FROM demo_workflows w
WHERE w.session_id=c.session_id AND w.portfolio_id=c.portfolio_id AND w.operation_beneficiary_id=c.beneficiary_id
AND c.operation_status IN ('REQUESTED','AUTHORIZED');
