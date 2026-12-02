INSERT INTO jurisdiction_rules (
    id, code, version, name, required_confirmations,
    requires_analyst_review, contest_period_hours,
    redemption_penalty, configuration, effective_from
)
VALUES
    (
        '70000000-0000-0000-0000-000000000001',
        'A', 1, 'Regra fictícia A', 2, FALSE, 48, 0.0000,
        '{"requiresApprovedDocuments":true,"requiresClosedContestPeriod":true,"blocksOnOpenContestation":true}'::jsonb,
        '2026-01-01T00:00:00Z'
    ),
    (
        '70000000-0000-0000-0000-000000000002',
        'B', 1, 'Regra fictícia B', 2, TRUE, 72, 10.0000,
        '{"requiresApprovedDocuments":true,"requiresClosedContestPeriod":true,"blocksOnOpenContestation":true,"requiresAnalystReview":true}'::jsonb,
        '2026-01-01T00:00:00Z'
    );

CREATE UNIQUE INDEX uq_analyst_review_case_context
    ON analyst_reviews(case_id, decision_context_hash);
