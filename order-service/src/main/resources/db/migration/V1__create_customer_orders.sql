-- The table is called customer_orders because ORDER is a reserved word in SQL.
CREATE TABLE customer_orders (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id  VARCHAR(100) NOT NULL,
    sku          VARCHAR(50)  NOT NULL,
    quantity     INTEGER      NOT NULL,
    status       VARCHAR(30)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_customer_orders_quantity CHECK (quantity BETWEEN 1 AND 20),
    CONSTRAINT chk_customer_orders_status CHECK (status IN ('PENDING_RESERVATION', 'CONFIRMED', 'REJECTED'))
);

-- "My orders, newest first" (the list API).
CREATE INDEX idx_customer_orders_customer_created
    ON customer_orders (customer_id, created_at DESC, id DESC);

-- For the recovery job later: find orders in a status that did not change for a while.
CREATE INDEX idx_customer_orders_status_updated
    ON customer_orders (status, updated_at);
