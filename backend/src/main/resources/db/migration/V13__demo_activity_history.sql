CREATE TABLE demo_activity_history (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    family_id VARCHAR(30) NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(200) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    FOREIGN KEY (session_id, family_id) REFERENCES demo_workflows(session_id, family_id),
    FOREIGN KEY (session_id, actor_id) REFERENCES users(session_id, id)
);
CREATE INDEX idx_demo_activity_history ON demo_activity_history(session_id, family_id, occurred_at);
