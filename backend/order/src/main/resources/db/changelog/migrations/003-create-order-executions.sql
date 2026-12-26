--liquibase formatted sql

--changeset order:003-create-order-executions
CREATE TABLE order_executions (
    trade_id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    execution_price NUMERIC NOT NULL,
    execution_quantity NUMERIC NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_order_executions_order FOREIGN KEY (order_id) REFERENCES orders (id)
);

--rollback DROP TABLE order_executions;
