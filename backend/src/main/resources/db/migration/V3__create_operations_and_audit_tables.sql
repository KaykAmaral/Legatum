CREATE TABLE operations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    case_id UUID NOT NULL,
    requested_by UUID NOT NULL,
    executed_by UUID,
    type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    gross_amount NUMERIC(19,2) NOT NULL,
    penalty_rate NUMERIC(7,4) NOT NULL DEFAULT 0,
    penalty_amount NUMERIC(19,2) NOT NULL DEFAULT 0,
    net_amount NUMERIC(19,2) NOT NULL,
    destination JSONB,
    destination_verified_at TIMESTAMPTZ,
    authorization_snapshot JSONB,
    execution_receipt JSONB,
    idempotency_key UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    authorized_at TIMESTAMPTZ,
    executed_at TIMESTAMPTZ,

    UNIQUE (case_id),
    UNIQUE (session_id, idempotency_key),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, requested_by)
        REFERENCES users(session_id, id),

    FOREIGN KEY (session_id, executed_by)
        REFERENCES users(session_id, id),

    CHECK (type IN ('PORTABILITY', 'REDEMPTION')),
    CHECK (status IN (
        'REQUESTED',
        'AUTHORIZED',
        'BLOCKED',
        'EXECUTED',
        'CANCELLED'
    )),
    CHECK (gross_amount >= 0),
    CHECK (penalty_rate >= 0),
    CHECK (penalty_amount >= 0),
    CHECK (net_amount >= 0),
    CHECK (penalty_amount = ROUND(gross_amount * penalty_rate / 100, 2)),
    CHECK (net_amount = gross_amount - penalty_amount),
    CHECK (type <> 'PORTABILITY' OR penalty_rate = 0),
    CHECK (executed_by IS NULL OR requested_by <> executed_by),
    CHECK (
        status NOT IN ('AUTHORIZED', 'EXECUTED')
        OR (authorized_at IS NOT NULL AND authorization_snapshot IS NOT NULL)
    ),
    CHECK (
        type <> 'PORTABILITY'
        OR status NOT IN ('AUTHORIZED', 'EXECUTED')
        OR (destination IS NOT NULL AND destination_verified_at IS NOT NULL)
    ),
    CHECK (
        status <> 'EXECUTED'
        OR (
            executed_by IS NOT NULL
            AND executed_at IS NOT NULL
            AND execution_receipt IS NOT NULL
        )
    )
);

CREATE TABLE audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    sequence_number BIGINT NOT NULL,
    actor_id UUID,
    actor_role VARCHAR(30) NOT NULL,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id UUID NOT NULL,
    case_id UUID,
    event_id UUID,
    rule_id UUID REFERENCES jurisdiction_rules(id),
    previous_state JSONB,
    new_state JSONB,
    previous_hash CHAR(64) NOT NULL,
    current_hash CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    simulated_at TIMESTAMPTZ,

    UNIQUE (session_id, sequence_number),

    FOREIGN KEY (session_id, actor_id)
        REFERENCES users(session_id, id),

    FOREIGN KEY (session_id, case_id)
        REFERENCES succession_cases(session_id, id),

    FOREIGN KEY (session_id, event_id)
        REFERENCES succession_events(session_id, id),

    CHECK (sequence_number > 0),
    CHECK (previous_hash ~ '^[0-9a-f]{64}$'),
    CHECK (current_hash ~ '^[0-9a-f]{64}$'),
    CHECK (actor_role IN (
        'INVESTOR',
        'BENEFICIARY',
        'CONFIRMER',
        'ANALYST',
        'OPERATOR',
        'SYSTEM'
    )),
    CHECK (
        (actor_role = 'SYSTEM' AND actor_id IS NULL)
        OR (actor_role <> 'SYSTEM' AND actor_id IS NOT NULL)
    )
);
