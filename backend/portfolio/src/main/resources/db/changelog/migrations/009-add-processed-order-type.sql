--liquibase formatted sql

--changeset portfolio:009-add-processed-order-type
ALTER TABLE processed_orders ADD COLUMN type VARCHAR(255) NOT NULL DEFAULT 'MARKET';
ALTER TABLE processed_orders ALTER COLUMN type DROP DEFAULT;

--rollback ALTER TABLE processed_orders DROP COLUMN type;
