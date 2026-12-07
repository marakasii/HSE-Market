--liquibase formatted sql

--changeset market:orders-1
CREATE TABLE orders (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    amount numeric(19, 2) NOT NULL CHECK (amount > 0),
    description varchar(500) NOT NULL DEFAULT '',
    status varchar(12) NOT NULL DEFAULT 'NEW',
    failure_reason varchar(24),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT order_status_matches_failure CHECK (
        (status IN ('NEW', 'FINISHED') AND failure_reason IS NULL)
        OR
        (status = 'CANCELLED' AND failure_reason IS NOT NULL
            AND failure_reason IN ('ACCOUNT_NOT_FOUND', 'INSUFFICIENT_FUNDS'))
    )
);

CREATE INDEX orders_by_user ON orders (user_id, created_at DESC, id DESC);

CREATE TABLE payment_inbox (
    event_id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    received_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
