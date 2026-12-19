--liquibase formatted sql

--changeset tradebrim:002-convert-user-id-to-uuid
ALTER TABLE users ALTER COLUMN id DROP IDENTITY;
ALTER TABLE users ALTER COLUMN id TYPE UUID USING gen_random_uuid();
