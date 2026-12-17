CREATE TABLE news_event (
    id UUID PRIMARY KEY,
    idempotency_key UUID NOT NULL UNIQUE,
    ticker TEXT NOT NULL,
    title TEXT NOT NULL,
    source_url TEXT NOT NULL,
    discovered_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL
);


CREATE TABLE delivery (
    id UUID PRIMARY KEY,
    news_event_id UUID NOT NULL REFERENCES news_event (id),
    recipient TEXT NOT NULL,
    channel TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'EXPIRED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts > 0),
    next_attempt_at TIMESTAMPTZ NOT NULL,
    locked_by TEXT,
    locked_until TIMESTAMPTZ,
    last_error TEXT,
    sent_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ NOT NULL,
    UNIQUE (news_event_id, recipient, channel)
);

CREATE INDEX delivery_status_next_attempt_at_idx ON delivery (status, next_attempt_at);


CREATE TABLE delivery_attempt (
    delivery_id UUID NOT NULL REFERENCES delivery (id),
    attempt_number INTEGER NOT NULL CHECK (attempt_number > 0),
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    outcome TEXT,
    provider_response TEXT,
    PRIMARY KEY (delivery_id, attempt_number)
);
