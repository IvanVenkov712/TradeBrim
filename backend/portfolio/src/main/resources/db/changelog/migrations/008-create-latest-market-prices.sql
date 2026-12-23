--liquibase formatted sql

--changeset portfolio:008-create-latest-market-prices
CREATE TABLE latest_market_prices (
    asset TEXT PRIMARY KEY,
    price NUMERIC NOT NULL,
    event_time_epoch_seconds NUMERIC(26, 9) NOT NULL,
    CONSTRAINT chk_market_price CHECK (price >= 0 AND price < 'Infinity'::NUMERIC),
    CONSTRAINT chk_market_price_event_time CHECK (event_time_epoch_seconds < 'Infinity'::NUMERIC)
);

--rollback DROP TABLE latest_market_prices;
