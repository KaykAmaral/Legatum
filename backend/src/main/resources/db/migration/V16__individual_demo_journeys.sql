CREATE TABLE demo_beneficiary_cases (
    session_id UUID NOT NULL,
    portfolio_id UUID NOT NULL,
    beneficiary_id UUID NOT NULL,
    rule_id UUID NOT NULL REFERENCES jurisdiction_rules(id),
    analysis_status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (analysis_status IN ('PENDING','APPROVED','REJECTED')),
    fiscal_approved BOOLEAN NOT NULL DEFAULT FALSE,
    contest_open BOOLEAN NOT NULL DEFAULT FALSE,
    contest_deadline TIMESTAMPTZ,
    simulated_at TIMESTAMPTZ,
    operation_status VARCHAR(30) NOT NULL DEFAULT 'NOT_REQUESTED' CHECK (operation_status IN ('NOT_REQUESTED','REQUESTED','AUTHORIZED','EXECUTED')),
    operation_type VARCHAR(30) CHECK (operation_type IN ('PORTABILITY','REDEMPTION')),
    operation_amount NUMERIC(19,2),
    operation_penalty_rate NUMERIC(7,4),
    operation_penalty_amount NUMERIC(19,2),
    operation_net_amount NUMERIC(19,2),
    operation_destination VARCHAR(200),
    PRIMARY KEY (session_id, portfolio_id, beneficiary_id),
    FOREIGN KEY (session_id, portfolio_id) REFERENCES portfolios(session_id,id),
    FOREIGN KEY (session_id, beneficiary_id) REFERENCES users(session_id,id)
);

INSERT INTO demo_beneficiary_cases (session_id,portfolio_id,beneficiary_id,rule_id)
SELECT DISTINCT p.session_id,p.id,pb.beneficiary_id,
    (SELECT id FROM jurisdiction_rules WHERE code=p.jurisdiction_code ORDER BY version DESC LIMIT 1)
FROM demo_workflows w JOIN portfolios p ON p.id=w.portfolio_id
JOIN succession_plans sp ON sp.portfolio_id=p.id
JOIN plan_beneficiaries pb ON pb.plan_id=sp.id;

-- Keep operations even if an old allocation has since been superseded.
UPDATE demo_beneficiary_cases c SET
    operation_status=w.operation_status,operation_type=w.operation_type,
    operation_amount=w.operation_amount,operation_penalty_rate=w.operation_penalty_rate,
    operation_penalty_amount=w.operation_penalty_amount,operation_net_amount=w.operation_net_amount,
    operation_destination=w.operation_destination,analysis_status=w.analysis_status
FROM demo_workflows w WHERE c.session_id=w.session_id AND c.portfolio_id=w.portfolio_id
AND c.beneficiary_id=w.operation_beneficiary_id;

ALTER TABLE demo_documents ADD COLUMN beneficiary_id UUID;
UPDATE demo_documents d SET beneficiary_id = CASE
    WHEN u.email='beneficiario@legatum.demo' AND d.family_id IN ('moreau','schneider') THEN
        COALESCE((SELECT id FROM users WHERE session_id=d.session_id AND email=
            CASE WHEN d.family_id='moreau' THEN 'julien@legatum.demo' ELSE 'anna@legatum.demo' END),d.submitted_by)
    ELSE d.submitted_by END
FROM users u WHERE u.session_id=d.session_id AND u.id=d.submitted_by;
ALTER TABLE demo_documents ALTER COLUMN beneficiary_id SET NOT NULL;
ALTER TABLE demo_documents DROP CONSTRAINT demo_documents_session_id_family_id_type_key;
ALTER TABLE demo_documents ADD UNIQUE (session_id,family_id,beneficiary_id,type),
    ADD FOREIGN KEY (session_id,beneficiary_id) REFERENCES users(session_id,id);

CREATE TABLE demo_case_confirmations (
    session_id UUID NOT NULL, portfolio_id UUID NOT NULL, beneficiary_id UUID NOT NULL,
    confirmer_id UUID NOT NULL, confirmed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY(session_id,portfolio_id,beneficiary_id,confirmer_id),
    FOREIGN KEY(session_id,portfolio_id,beneficiary_id) REFERENCES demo_beneficiary_cases,
    FOREIGN KEY(session_id,confirmer_id) REFERENCES users(session_id,id)
);
ALTER TABLE demo_activity_history ADD COLUMN beneficiary_id UUID,
    ADD FOREIGN KEY (session_id,beneficiary_id) REFERENCES users(session_id,id);
-- Historic family-wide confirmations cannot be attributed to two independent people.
-- Earlier history remains available to staff and the investor.
UPDATE users u SET active=TRUE WHERE role='BENEFICIARY' AND EXISTS (
    SELECT 1 FROM plan_beneficiaries pb JOIN succession_plans sp ON sp.id=pb.plan_id AND sp.status='ACTIVE'
    JOIN demo_workflows w ON w.portfolio_id=sp.portfolio_id
    WHERE pb.session_id=u.session_id AND pb.beneficiary_id=u.id
);
CREATE INDEX demo_sessions_created ON demo_sessions(created_at);

CREATE FUNCTION initialize_demo_cases() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE target UUID;
BEGIN
    IF TG_TABLE_NAME='demo_workflows' THEN
        target := NEW.portfolio_id;
    ELSE
        SELECT w.portfolio_id INTO target FROM succession_plans sp
          JOIN demo_workflows w ON w.portfolio_id=sp.portfolio_id WHERE sp.id=NEW.plan_id;
    END IF;
    INSERT INTO demo_beneficiary_cases (session_id,portfolio_id,beneficiary_id,rule_id)
        SELECT p.session_id,p.id,pb.beneficiary_id,
          (SELECT id FROM jurisdiction_rules WHERE code=p.jurisdiction_code ORDER BY version DESC LIMIT 1)
        FROM portfolios p JOIN succession_plans sp ON sp.portfolio_id=p.id AND sp.status='ACTIVE'
        JOIN plan_beneficiaries pb ON pb.plan_id=sp.id WHERE p.id=target
        ON CONFLICT DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER demo_cases_for_family AFTER INSERT ON demo_workflows
FOR EACH ROW EXECUTE FUNCTION initialize_demo_cases();
CREATE TRIGGER demo_cases_for_plan AFTER INSERT ON plan_beneficiaries
FOR EACH ROW EXECUTE FUNCTION initialize_demo_cases();
