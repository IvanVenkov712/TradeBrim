# Market Data

Market Data is a TradeBrim microservice that turns incoming asset prices into `PriceUpdatedEvent` messages for downstream services. Each event carries the asset symbol, its new price, and the timestamp of the update. The Kafka topic is `market-data`.

The `source` setting in [config/application.yml](config/application.yml) selects the input mode.

- `csv` replays recorded prices from a CSV file with `timestamp`, `ticker`, and `price` columns. The replay uses the time between rows and scales it by `csv.replay-speed`.
- `yf_websocket` listens for live Yahoo Finance price updates for the configured tickers. The current callback does not await the Kafka publish call, so live updates are not delivered to Kafka.
