--liquibase formatted sql

--changeset execution:003-create-approved-orders
CREATE TABLE approved_orders (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    portfolio_id UUID NOT NULL,
    quantity NUMERIC NOT NULL,
    asset VARCHAR(255) NOT NULL,
    side VARCHAR(255) NOT NULL,
    type VARCHAR(255) NOT NULL,
    state VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_approved_order_quantity CHECK (
        quantity > 0 AND quantity < 'Infinity'::NUMERIC AND quantity = trunc(quantity)
    )
);

--rollback DROP TABLE approved_orders;
