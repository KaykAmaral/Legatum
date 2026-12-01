CREATE TABLE demo_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    simulated_at TIMESTAMPTZ,

    CHECK (expires_at > created_at)
);

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL,
    country_code CHAR(2) NOT NULL,
    role VARCHAR(30) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (session_id, id),
    UNIQUE (session_id, email),

    CHECK (role IN (
        'INVESTOR',
        'BENEFICIARY',
        'CONFIRMER',
        'ANALYST',
        'OPERATOR'
    ))
);

CREATE TABLE portfolios (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    investor_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    currency CHAR(3) NOT NULL,
    jurisdiction_code CHAR(1) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (session_id, id),

    FOREIGN KEY (session_id, investor_id)
        REFERENCES users(session_id, id),

    CHECK (jurisdiction_code IN ('A', 'B')),
    CHECK (status IN (
        'ACTIVE',
        'IN_SUCCESSION',
        'CLOSED'
    ))
);

CREATE TABLE assets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    portfolio_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    symbol VARCHAR(20) NOT NULL,
    quantity NUMERIC(19,8) NOT NULL,
    unit_price NUMERIC(19,8) NOT NULL,
    currency CHAR(3) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    FOREIGN KEY (session_id, portfolio_id)
        REFERENCES portfolios(session_id, id),

    CHECK (quantity >= 0),
    CHECK (unit_price >= 0)
);

CREATE TABLE succession_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    portfolio_id UUID NOT NULL,
    version INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_by UUID NOT NULL,
    change_reason TEXT,
    effective_from TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (session_id, id),
    UNIQUE (session_id, portfolio_id, id),
    UNIQUE (portfolio_id, version),

    FOREIGN KEY (session_id, portfolio_id)
        REFERENCES portfolios(session_id, id),

    FOREIGN KEY (session_id, created_by)
        REFERENCES users(session_id, id),

    CHECK (version > 0),
    CHECK (status IN (
        'ACTIVE',
        'SUPERSEDED',
        'REVOKED'
    ))
);

CREATE UNIQUE INDEX uq_active_succession_plan
    ON succession_plans(portfolio_id)
    WHERE status = 'ACTIVE';

CREATE TABLE plan_beneficiaries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES demo_sessions(id),
    plan_id UUID NOT NULL,
    beneficiary_id UUID NOT NULL,
    relationship VARCHAR(50) NOT NULL,
    percentage NUMERIC(7,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (session_id, plan_id, id),
    UNIQUE (plan_id, beneficiary_id),

    FOREIGN KEY (session_id, plan_id)
        REFERENCES succession_plans(session_id, id),

    FOREIGN KEY (session_id, beneficiary_id)
        REFERENCES users(session_id, id),

    CHECK (percentage > 0 AND percentage <= 100)
);

CREATE TABLE jurisdiction_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code CHAR(1) NOT NULL,
    version INTEGER NOT NULL,
    name VARCHAR(100) NOT NULL,
    required_confirmations INTEGER NOT NULL,
    requires_analyst_review BOOLEAN NOT NULL,
    contest_period_hours INTEGER NOT NULL,
    redemption_penalty NUMERIC(7,4) NOT NULL,
    configuration JSONB NOT NULL DEFAULT '{}'::JSONB,
    effective_from TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    UNIQUE (code, version),

    CHECK (code IN ('A', 'B')),
    CHECK (version > 0),
    CHECK (required_confirmations >= 2),
    CHECK (contest_period_hours > 0),
    CHECK (redemption_penalty BETWEEN 0 AND 100)
);

CREATE INDEX idx_portfolios_investor
    ON portfolios(investor_id);

CREATE INDEX idx_assets_portfolio
    ON assets(portfolio_id);

CREATE INDEX idx_plans_portfolio
    ON succession_plans(portfolio_id);
