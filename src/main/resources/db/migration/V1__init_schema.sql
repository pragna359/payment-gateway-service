CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    merchant_ref    VARCHAR(100) NOT NULL UNIQUE,
    customer_email  VARCHAR(255) NOT NULL,
    amount_minor    BIGINT NOT NULL CHECK (amount_minor > 0),
    currency        VARCHAR(3) NOT NULL,
    status          VARCHAR(20) NOT NULL CHECK (status IN ('CREATED', 'PENDING', 'PAID', 'FAILED')),
    description     VARCHAR(500),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_customer_email ON orders (customer_email);

CREATE TABLE payments (
    id                   UUID PRIMARY KEY,
    order_id             UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    provider             VARCHAR(20) NOT NULL CHECK (provider IN ('STRIPE', 'RAZORPAY')),
    provider_order_id    VARCHAR(255),
    provider_payment_id  VARCHAR(255),
    checkout_url         VARCHAR(1000),
    amount_minor         BIGINT NOT NULL CHECK (amount_minor > 0),
    currency             VARCHAR(3) NOT NULL,
    status               VARCHAR(20) NOT NULL CHECK (status IN ('CREATED', 'PENDING', 'PAID', 'FAILED')),
    failure_reason       VARCHAR(500),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_order_id ON payments (order_id);
CREATE UNIQUE INDEX idx_payments_provider_order_id
    ON payments (provider, provider_order_id)
    WHERE provider_order_id IS NOT NULL;
CREATE INDEX idx_payments_provider_payment_id
    ON payments (provider, provider_payment_id);

CREATE TABLE webhook_events (
    id                 UUID PRIMARY KEY,
    provider           VARCHAR(20) NOT NULL CHECK (provider IN ('STRIPE', 'RAZORPAY')),
    event_id           VARCHAR(255) NOT NULL,
    event_type         VARCHAR(120) NOT NULL,
    payload            TEXT NOT NULL,
    signature_valid    BOOLEAN NOT NULL,
    processing_status  VARCHAR(20) NOT NULL CHECK (processing_status IN ('RECEIVED', 'PROCESSED', 'IGNORED', 'FAILED')),
    error_message      VARCHAR(1000),
    received_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at       TIMESTAMPTZ,
    CONSTRAINT uq_webhook_events_provider_event_id UNIQUE (provider, event_id)
);

CREATE INDEX idx_webhook_events_provider_status ON webhook_events (provider, processing_status);
CREATE INDEX idx_webhook_events_received_at ON webhook_events (received_at DESC);
