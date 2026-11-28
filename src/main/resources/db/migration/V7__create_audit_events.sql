CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    actor_id UUID,
    action VARCHAR(40) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id VARCHAR(100),
    description VARCHAR(1000) NOT NULL,
    correlation_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_events_actor_id
    ON audit_events(actor_id);

CREATE INDEX idx_audit_events_created_at
    ON audit_events(created_at);

CREATE INDEX idx_audit_events_correlation_id
    ON audit_events(correlation_id);