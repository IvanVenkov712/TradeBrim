--liquibase formatted sql

--changeset order:001-create-orders
CREATE TABLE orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    portfolio_id UUID NOT NULL,
    quantity NUMERIC NOT NULL,
    asset VARCHAR(255) NOT NULL,
    side VARCHAR(255) NOT NULL,
    type VARCHAR(255) NOT NULL,
    state VARCHAR(255) NOT NULL,
    rejection_reason VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    idempotency_key UUID NOT NULL,
    CONSTRAINT uk_user_id_idempotency_key UNIQUE (user_id, idempotency_key)
);

--rollback DROP TABLE orders;
