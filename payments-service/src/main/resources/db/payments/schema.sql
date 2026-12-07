--liquibase formatted sql

--changeset market:payments-001
CREATE TABLE accounts (
    user_id UUID PRIMARY KEY,
    balance NUMERIC(19, 2) NOT NULL DEFAULT 0 CHECK (balance >= 0)
);

CREATE TABLE payment_inbox (
    event_id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    user_id UUID NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);

CREATE INDEX payment_inbox_pending_idx
    ON payment_inbox (received_at, event_id) WHERE processed_at IS NULL;

CREATE TABLE order_payments (
    order_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(16) NOT NULL DEFAULT 'PROCESSING',
    failure_reason VARCHAR(32),
    CHECK (
        (status IN ('PROCESSING', 'PAID') AND failure_reason IS NULL)
        OR (status = 'REJECTED' AND failure_reason IS NOT NULL
            AND failure_reason IN ('ACCOUNT_NOT_FOUND', 'INSUFFICIENT_FUNDS'))
    )
);
