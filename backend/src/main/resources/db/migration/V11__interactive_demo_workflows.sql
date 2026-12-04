ALTER TABLE portfolios DROP CONSTRAINT IF EXISTS portfolios_jurisdiction_code_check;
ALTER TABLE portfolios ADD CONSTRAINT portfolios_jurisdiction_code_check
    CHECK (jurisdiction_code IN ('A', 'B', 'C'));

ALTER TABLE jurisdiction_rules DROP CONSTRAINT IF EXISTS jurisdiction_rules_code_check;
ALTER TABLE jurisdiction_rules ADD CONSTRAINT jurisdiction_rules_code_check
    CHECK (code IN ('A', 'B', 'C'));

INSERT INTO jurisdiction_rules (
    id, code, version, name, required_confirmations,
    requires_analyst_review, contest_period_hours,
    redemption_penalty, configuration, effective_from
) VALUES (
    '70000000-0000-0000-0000-000000000003',
    'C', 1, 'Regra fictícia C', 2, TRUE, 96, 5.0000,
    '{"requiresApprovedDocuments":true,"requiresClosedContestPeriod":true,"requiresAnalystReview":true,"requiresFiscalOpinion":true}'::jsonb,
    '2026-01-01T00:00:00Z'
) ON CONFLICT (code, version) DO NOTHING;

CREATE TABLE demo_workflows (
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    family_id VARCHAR(30) NOT NULL,
    portfolio_id UUID NOT NULL,
    stage INTEGER NOT NULL DEFAULT 0,
    confirmation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    analysis_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    operation_status VARCHAR(30) NOT NULL DEFAULT 'NOT_REQUESTED',
    operation_type VARCHAR(30),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (session_id, family_id),
    FOREIGN KEY (session_id, portfolio_id) REFERENCES portfolios(session_id, id),
    CHECK (family_id IN ('almeida', 'moreau', 'schneider')),
    CHECK (stage BETWEEN 0 AND 5),
    CHECK (confirmation_status IN ('PENDING', 'CONFIRMED')),
    CHECK (analysis_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CHECK (operation_status IN ('NOT_REQUESTED', 'REQUESTED', 'AUTHORIZED', 'EXECUTED')),
    CHECK (operation_type IS NULL OR operation_type IN ('PORTABILITY', 'REDEMPTION'))
);

CREATE TABLE demo_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    family_id VARCHAR(30) NOT NULL,
    type VARCHAR(50) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    submitted_by UUID NOT NULL,
    reviewed_by UUID,
    review_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_at TIMESTAMPTZ,
    UNIQUE (session_id, family_id, type),
    FOREIGN KEY (session_id, family_id) REFERENCES demo_workflows(session_id, family_id),
    FOREIGN KEY (session_id, submitted_by) REFERENCES users(session_id, id),
    FOREIGN KEY (session_id, reviewed_by) REFERENCES users(session_id, id),
    CHECK (type IN ('DEATH_NOTIFICATION', 'IDENTITY_PROOF', 'RELATIONSHIP_PROOF')),
    CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);
