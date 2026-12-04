CREATE TABLE reservations (
    order_id      UUID         PRIMARY KEY,
    sku           VARCHAR(50)  NOT NULL,
    quantity      INTEGER      NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    request_hash  VARCHAR(64)  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_reservations_quantity CHECK (quantity > 0),
    CONSTRAINT chk_reservations_status CHECK (status IN ('RESERVED', 'UNAVAILABLE'))
);
