ALTER TABLE users
    ADD COLUMN password_hash VARCHAR(100);

INSERT INTO demo_sessions (id, created_at, expires_at, simulated_at)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    NOW(),
    '2099-12-31T23:59:59Z',
    NOW()
);

INSERT INTO users (
    id,
    session_id,
    full_name,
    email,
    country_code,
    role,
    active,
    password_hash
)
VALUES
    (
        '00000000-0000-0000-0000-000000000101',
        '00000000-0000-0000-0000-000000000001',
        'Titular da demonstração',
        'titular@legatum.demo',
        'BR',
        'INVESTOR',
        TRUE,
        '$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC'
    ),
    (
        '00000000-0000-0000-0000-000000000102',
        '00000000-0000-0000-0000-000000000001',
        'Beneficiário da demonstração',
        'beneficiario@legatum.demo',
        'BR',
        'BENEFICIARY',
        TRUE,
        '$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC'
    ),
    (
        '00000000-0000-0000-0000-000000000103',
        '00000000-0000-0000-0000-000000000001',
        'Confirmador da demonstração',
        'confirmador@legatum.demo',
        'BR',
        'CONFIRMER',
        TRUE,
        '$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC'
    ),
    (
        '00000000-0000-0000-0000-000000000104',
        '00000000-0000-0000-0000-000000000001',
        'Analista da demonstração',
        'analista@legatum.demo',
        'BR',
        'ANALYST',
        TRUE,
        '$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC'
    ),
    (
        '00000000-0000-0000-0000-000000000105',
        '00000000-0000-0000-0000-000000000001',
        'Executor da demonstração',
        'executor@legatum.demo',
        'BR',
        'OPERATOR',
        TRUE,
        '$2a$10$Qgw0A.E.NX3SIR2xcAUobeX1L4Yy6J3taU6GrdEVI.9rV8Jr.sntC'
    );

ALTER TABLE users
    ALTER COLUMN password_hash SET NOT NULL;
