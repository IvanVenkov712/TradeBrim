--liquibase formatted sql

--changeset order:004-add-order-version
ALTER TABLE orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

--rollback ALTER TABLE orders DROP COLUMN version;
