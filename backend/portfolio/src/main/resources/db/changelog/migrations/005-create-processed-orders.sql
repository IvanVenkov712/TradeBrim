--liquibase formatted sql

--changeset portfolio:005-create-processed-orders
CREATE TABLE processed_orders (
    id UUID PRIMARY KEY,
    asset VARCHAR(255) NOT NULL,
    reserved_cash NUMERIC NOT NULL,
    reserved_quantity NUMERIC NOT NULL,
    executed BOOLEAN NOT NULL,
    decision VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_processed_order_reserved_cash CHECK (
        reserved_cash >= 0 AND reserved_cash < 'Infinity'::NUMERIC
    ),
    CONSTRAINT chk_processed_order_reserved_quantity CHECK (
        reserved_quantity >= 0 AND reserved_quantity < 'Infinity'::NUMERIC
        AND reserved_quantity = trunc(reserved_quantity)
    ),
    CONSTRAINT chk_processed_order_decision CHECK (decision IN ('APPROVED', 'REJECTED'))
);

--rollback DROP TABLE processed_orders;
