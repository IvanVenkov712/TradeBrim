--liquibase formatted sql

--changeset order:002-create-processed-events
CREATE TABLE processed_events (
    id UUID PRIMARY KEY,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

--rollback DROP TABLE processed_events;
