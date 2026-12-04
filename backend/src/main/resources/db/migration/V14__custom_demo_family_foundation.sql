-- Famílias personalizadas pertencem à sessão demonstrativa que as criou.
ALTER TABLE demo_workflows DROP CONSTRAINT demo_workflows_family_id_check;

CREATE TABLE demo_custom_families (
    session_id UUID NOT NULL,
    family_id VARCHAR(30) NOT NULL,
    name VARCHAR(150) NOT NULL,
    investor_name VARCHAR(150) NOT NULL,
    bank_name VARCHAR(150) NOT NULL,
    country_code VARCHAR(2) NOT NULL CHECK (country_code IN ('BR', 'FR', 'DE')),
    PRIMARY KEY (session_id, family_id),
    FOREIGN KEY (session_id, family_id) REFERENCES demo_workflows(session_id, family_id),
    CHECK (family_id ~ '^custom-[a-f0-9]{16}$')
);

-- Identifica o beneficiário representado em cada acesso da demonstração.
CREATE TABLE demo_family_beneficiaries (
    session_id UUID NOT NULL,
    family_id VARCHAR(30) NOT NULL,
    beneficiary_id UUID NOT NULL,
    PRIMARY KEY (session_id, family_id, beneficiary_id),
    FOREIGN KEY (session_id, family_id) REFERENCES demo_custom_families(session_id, family_id),
    FOREIGN KEY (session_id, beneficiary_id) REFERENCES users(session_id, id)
);
