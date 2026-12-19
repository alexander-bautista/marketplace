CREATE TABLE orders (
    id                    UUID           PRIMARY KEY,
    buyer_id              VARCHAR(100)   NOT NULL,
    idempotency_key       VARCHAR(100)   NOT NULL,
    request_fingerprint   VARCHAR(64)    NOT NULL,
    seller_id             VARCHAR(100)   NOT NULL,
    seller_country        VARCHAR(2)     NOT NULL,
    market                VARCHAR(2)     NOT NULL,
    currency              VARCHAR(3)     NOT NULL,
    status                VARCHAR(20)    NOT NULL,
    buyer_total_amount    NUMERIC(19, 4) NOT NULL,
    buyer_total_currency  VARCHAR(3)     NOT NULL,
    seller_total_amount   NUMERIC(19, 4) NOT NULL,
    seller_total_currency VARCHAR(3)     NOT NULL,
    version               BIGINT         NOT NULL,
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_orders_buyer_idempotency_key UNIQUE (buyer_id, idempotency_key)
);

CREATE TABLE order_lines (
    order_id                UUID           NOT NULL REFERENCES orders (id),
    line_number             INTEGER        NOT NULL,
    item_id                 VARCHAR(100)   NOT NULL,
    user_product_id         VARCHAR(100)   NOT NULL,
    title                   VARCHAR(500)   NOT NULL,
    quantity                INTEGER        NOT NULL CHECK (quantity > 0),
    local_unit_amount       NUMERIC(19, 4) NOT NULL,
    local_currency          VARCHAR(3)     NOT NULL,
    reference_unit_amount   NUMERIC(19, 4) NOT NULL,
    reference_currency      VARCHAR(3)     NOT NULL,
    fx_from                 VARCHAR(3),
    fx_to                   VARCHAR(3),
    fx_rate                 NUMERIC(19, 8),
    fx_as_of                TIMESTAMP(6) WITH TIME ZONE,
    fx_source               VARCHAR(100),
    warranty_type           VARCHAR(20),
    warranty_value          INTEGER,
    warranty_unit           VARCHAR(10),
    PRIMARY KEY (order_id, line_number),
    CONSTRAINT ck_order_lines_fx_complete CHECK (
        (fx_rate IS NULL AND fx_from IS NULL AND fx_to IS NULL AND fx_as_of IS NULL AND fx_source IS NULL)
        OR (fx_rate IS NOT NULL AND fx_from IS NOT NULL AND fx_to IS NOT NULL AND fx_as_of IS NOT NULL AND fx_source IS NOT NULL)),
    CONSTRAINT ck_order_lines_warranty_complete CHECK (
        (warranty_type IS NULL AND warranty_value IS NULL AND warranty_unit IS NULL)
        OR (warranty_type IS NOT NULL AND warranty_value IS NOT NULL AND warranty_unit IS NOT NULL))
);
