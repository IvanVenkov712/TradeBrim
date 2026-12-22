--liquibase formatted sql

--changeset portfolio:006-create-applied-trades
CREATE TABLE applied_trades (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    CONSTRAINT fk_applied_trades_order FOREIGN KEY (order_id) REFERENCES processed_orders (id)
);

CREATE INDEX idx_applied_trades_order_id ON applied_trades (order_id);

--rollback DROP TABLE applied_trades;
