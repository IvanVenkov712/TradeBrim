--liquibase formatted sql

--changeset portfolio:002-create-positions
CREATE TABLE positions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    portfolio_id UUID NOT NULL,
    asset VARCHAR(255) NOT NULL,
    quantity NUMERIC NOT NULL,
    reserved_quantity NUMERIC NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_positions_portfolio FOREIGN KEY (portfolio_id) REFERENCES portfolios (id),
    CONSTRAINT uk_position_portfolio_asset UNIQUE (portfolio_id, asset),
    CONSTRAINT chk_quantity CHECK (quantity >= 0 AND quantity < 'Infinity'::NUMERIC AND quantity = trunc(quantity)),
    CONSTRAINT chk_reserved_quantity CHECK (
        reserved_quantity >= 0 AND reserved_quantity <= quantity AND reserved_quantity = trunc(reserved_quantity)
    )
);

--rollback DROP TABLE positions;
