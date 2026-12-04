-- Existing visits gain a third independent confirmer without changing past signatures.
INSERT INTO users (id, session_id, full_name, email, country_code, role, active, password_hash)
SELECT gen_random_uuid(), session_id, 'Clara Vogel', 'confirmador3@legatum.demo', 'DE', 'CONFIRMER', TRUE, password_hash
FROM users WHERE email='confirmador@legatum.demo'
ON CONFLICT (session_id, email) DO NOTHING;