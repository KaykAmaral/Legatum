CREATE TABLE succession_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    portfolio_id UUID NOT NULL,
    plan_id UUID,
    jurisdiction_rule_id UUID NOT NULL
        REFERENCES jurisdiction_rules(id),
    reported_by UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    reported_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    contest_deadline TIMESTAMPTZ NOT NULL,
    total_amount NUMERIC(19,2) NOT NULL,
    asset_snapshot JSONB NOT NULL,
    currency CHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REPORTED',

    UNIQUE (session_id, id),
    UNIQUE (portfolio_id),
    UNIQUE (session_id, id, plan_id, jurisdiction_rule_id),

    FOREIGN KEY (session_id, portfolio_id)
        REFERENCES portfolios(session_id, id),

    FOREIGN KEY (session_id, portfolio_id, plan_id)
        REFERENCES succession_plans(session_id, portfolio_id, id),

    FOREIGN KEY (session_id, reported_by)
        REFERENCES users(session_id, id),

    CHECK (total_amount >= 0),
    CHECK (reported_at >= occurred_at),
    CHECK (contest_deadline >= reported_at),

    CHECK (status IN (
        'REPORTED',
        'PENDING_MANUAL_REVIEW',
        'IN_PROGRESS',
        'COMPLETED',
        'REJECTED'
    ))
);

CREATE TABLE succession_cases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    event_id UUID NOT NULL,
    plan_id UUID NOT NULL,
    plan_beneficiary_id UUID NOT NULL,
    jurisdiction_rule_id UUID NOT NULL
        REFERENCES jurisdiction_rules(id),
    allocated_amount NUMERIC(19,2) NOT NULL,
    allocation_snapshot JSONB NOT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'AWAITING_DOCUMENTS',
    decision_result JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (session_id, id),
    UNIQUE (event_id, plan_beneficiary_id),

    FOREIGN KEY (
        session_id,
        event_id,
        plan_id,
        jurisdiction_rule_id
    )
    REFERENCES succession_events(
        session_id,
        id,
        plan_id,
        jurisdiction_rule_id
    ),

    FOREIGN KEY (
        session_id,
        plan_id,
        plan_beneficiary_id
    )
    REFERENCES plan_beneficiaries(
        session_id,
        plan_id,
        id
    ),

    CHECK (allocated_amount >= 0),

    CHECK (status IN (
        'AWAITING_DOCUMENTS',
        'DOCUMENT_REVIEW',
        'AWAITING_CONFIRMATIONS',
        'CONTESTATION_PERIOD',
        'UNDER_CONTESTATION',
        'RULE_EVALUATION',
        'ANALYST_REVIEW',
        'ELIGIBLE',
        'AWAITING_AUTHORIZATION',
        'AUTHORIZED',
        'COMPLETED',
        'REJECTED'
    ))
);

CREATE TABLE case_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID NOT NULL,
    user_id UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (case_id, user_id),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, user_id)
        REFERENCES users(session_id, id)
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    user_id UUID NOT NULL,
    case_id UUID,
    title VARCHAR(150) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(30) NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    FOREIGN KEY (session_id, user_id)
        REFERENCES users(session_id, id),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id)
);

CREATE TABLE evidences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID NOT NULL,
    submitted_by UUID NOT NULL,
    type VARCHAR(50) NOT NULL,
    content TEXT NOT NULL,
    document_hash CHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    reviewed_by UUID,
    review_reason TEXT,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, submitted_by)
        REFERENCES users(session_id, id),

    FOREIGN KEY (session_id, reviewed_by)
        REFERENCES users(session_id, id),

    CHECK (document_hash ~ '^[0-9a-f]{64}$'),

    CHECK (type IN (
        'DEATH_NOTIFICATION',
        'IDENTITY_PROOF',
        'RELATIONSHIP_PROOF'
    )),

    CHECK (status IN (
        'PENDING',
        'APPROVED',
        'REJECTED'
    )),

    CHECK (
        status = 'PENDING'
        OR (
            reviewed_by IS NOT NULL
            AND reviewed_at IS NOT NULL
        )
    ),

    CHECK (
        status <> 'REJECTED'
        OR NULLIF(TRIM(review_reason), '') IS NOT NULL
    )
);

CREATE TABLE confirmations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID NOT NULL,
    confirmer_id UUID NOT NULL,
    evidence_set_hash CHAR(64) NOT NULL,
    statement TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (case_id, confirmer_id, evidence_set_hash),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, confirmer_id)
        REFERENCES users(session_id, id),

    CHECK (evidence_set_hash ~ '^[0-9a-f]{64}$')
);

CREATE TABLE contestations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID,
    event_id UUID,
    submitted_by UUID NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    resolved_by UUID,
    resolution TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ,

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, event_id)
        REFERENCES succession_events(session_id, id),

    FOREIGN KEY (session_id, submitted_by)
        REFERENCES users(session_id, id),

    FOREIGN KEY (session_id, resolved_by)
        REFERENCES users(session_id, id),

    CHECK (
        (case_id IS NOT NULL AND event_id IS NULL)
        OR
        (case_id IS NULL AND event_id IS NOT NULL)
    ),

    CHECK (status IN (
        'OPEN',
        'UNDER_REVIEW',
        'ACCEPTED',
        'DISMISSED'
    )),

    CHECK (
        status NOT IN ('ACCEPTED', 'DISMISSED')
        OR (
            resolved_by IS NOT NULL
            AND resolved_at IS NOT NULL
            AND NULLIF(TRIM(resolution), '') IS NOT NULL
        )
    )
);

CREATE TABLE analyst_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID NOT NULL,
    analyst_id UUID NOT NULL,
    rule_id UUID NOT NULL REFERENCES jurisdiction_rules(id),
    decision_context_hash CHAR(64) NOT NULL,
    decision VARCHAR(30) NOT NULL,
    justification TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, analyst_id)
        REFERENCES users(session_id, id),

    CHECK (decision_context_hash ~ '^[0-9a-f]{64}$'),

    CHECK (decision IN (
        'APPROVED',
        'REJECTED'
    ))
);

CREATE INDEX idx_cases_event
    ON succession_cases(event_id);

CREATE INDEX idx_evidences_case
    ON evidences(case_id);

CREATE INDEX idx_confirmations_case
    ON confirmations(case_id);

CREATE INDEX idx_contestations_case
    ON contestations(case_id);

CREATE INDEX idx_contestations_event
    ON contestations(event_id);

CREATE INDEX idx_reviews_case
    ON analyst_reviews(case_id);

CREATE INDEX idx_notifications_user
    ON notifications(user_id);

CREATE INDEX idx_assignments_user
    ON case_assignments(user_id);
