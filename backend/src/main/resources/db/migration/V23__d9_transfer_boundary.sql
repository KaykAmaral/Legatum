-- D9 transfer intents are separate from the local demonstration execution.
CREATE TABLE d9_transfer_intents (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id uuid NOT NULL,
    portfolio_id uuid NOT NULL,
    beneficiary_id uuid NOT NULL,
    status varchar(30) NOT NULL DEFAULT 'PREPARED'
        CHECK (status IN ('PREPARED','SUBMITTED','BLOCKED','RECONCILIATION_REQUIRED','CONFIRMED')),
    operation_type varchar(30) NOT NULL CHECK (operation_type IN ('PORTABILITY','REDEMPTION')),
    amount numeric(19,2) NOT NULL CHECK (amount > 0),
    currency char(3) NOT NULL,
    structure_country char(2) NOT NULL,
    beneficiary_country char(2) NOT NULL,
    structure_rule_id uuid NOT NULL REFERENCES jurisdiction_rules(id),
    beneficiary_rule_id uuid NOT NULL REFERENCES jurisdiction_rules(id),
    recipient_wallet varchar(42),
    rejection_code varchar(60),
    rejection_reason varchar(500),
    transaction_reference varchar(200),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(session_id,portfolio_id,beneficiary_id),
    UNIQUE(transaction_reference),
    FOREIGN KEY (session_id,portfolio_id,beneficiary_id)
        REFERENCES demo_beneficiary_cases(session_id,portfolio_id,beneficiary_id),
    CHECK (status <> 'CONFIRMED' OR transaction_reference IS NOT NULL),
    CHECK (status <> 'BLOCKED' OR (rejection_code IS NOT NULL AND rejection_reason IS NOT NULL))
);
