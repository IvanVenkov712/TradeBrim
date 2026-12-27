--liquibase formatted sql

--changeset execution:004-create-trades
CREATE TABLE trades (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    execution_quantity NUMERIC NOT NULL,
    execution_price NUMERIC NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_trade_order FOREIGN KEY (order_id) REFERENCES approved_orders (id),
    CONSTRAINT uk_trade_order UNIQUE (order_id),
    CONSTRAINT chk_trade_execution_quantity CHECK (
        execution_quantity > 0 AND execution_quantity < 'Infinity'::NUMERIC
        AND execution_quantity = trunc(execution_quantity)
    ),
    CONSTRAINT chk_trade_execution_price CHECK (execution_price > 0 AND execution_price < 'Infinity'::NUMERIC)
);

--rollback DROP TABLE trades;
