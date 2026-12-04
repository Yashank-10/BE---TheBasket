CREATE TABLE inventory_stock (
    sku         VARCHAR(50)  PRIMARY KEY,
    quantity    INTEGER      NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_inventory_stock_quantity CHECK (quantity >= 0)
);
