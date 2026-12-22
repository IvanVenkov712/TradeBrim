--liquibase formatted sql

--changeset portfolio:001-create-portfolios
CREATE TABLE portfolios (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    cash NUMERIC NOT NULL,
    reserved_cash NUMERIC NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_name_user_id UNIQUE (user_id, name),
    CONSTRAINT chk_cash_finite CHECK (cash > '-Infinity'::NUMERIC AND cash < 'Infinity'::NUMERIC),
    CONSTRAINT chk_reserved_cash CHECK (reserved_cash >= 0 AND reserved_cash < 'Infinity'::NUMERIC)
);

--rollback DROP TABLE portfolios;
