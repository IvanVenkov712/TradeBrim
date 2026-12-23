--liquibase formatted sql

--changeset portfolio:007-add-processed-order-details
TRUNCATE TABLE applied_trades, processed_orders;

ALTER TABLE processed_orders
    ADD COLUMN user_id UUID NOT NULL,
    ADD COLUMN portfolio_id UUID NOT NULL,
    ADD COLUMN quantity NUMERIC NOT NULL,
    ADD COLUMN side VARCHAR(255) NOT NULL,
    ADD CONSTRAINT chk_processed_order_quantity CHECK (
        quantity > 0 AND quantity < 'Infinity'::NUMERIC AND quantity = trunc(quantity)
    ),
    ADD CONSTRAINT chk_processed_order_side CHECK (side IN ('BUY', 'SELL'));

--rollback ALTER TABLE processed_orders DROP COLUMN side, DROP COLUMN quantity, DROP COLUMN portfolio_id, DROP COLUMN user_id;
