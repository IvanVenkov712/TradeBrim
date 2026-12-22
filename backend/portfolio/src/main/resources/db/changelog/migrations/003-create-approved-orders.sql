--liquibase formatted sql

--changeset portfolio:003-create-approved-orders
CREATE TABLE approved_orders (
    id UUID PRIMARY KEY,
    asset VARCHAR(255) NOT NULL,
    reserved_cash NUMERIC NOT NULL,
    reserved_quantity NUMERIC NOT NULL,
    executed BOOLEAN NOT NULL,
    CONSTRAINT chk_approved_order_reserved_cash CHECK (reserved_cash >= 0 AND reserved_cash < 'Infinity'::NUMERIC),
    CONSTRAINT chk_approved_order_reserved_quantity CHECK (
        reserved_quantity >= 0 AND reserved_quantity < 'Infinity'::NUMERIC AND reserved_quantity = trunc(reserved_quantity)
    )
);

--rollback DROP TABLE approved_orders;
