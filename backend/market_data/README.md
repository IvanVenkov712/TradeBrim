# Market Data

Market Data is a TradeBrim microservice that turns incoming asset prices into `PriceUpdatedEvent` messages for downstream services. Each event carries the asset symbol, its new price, and the timestamp of the update. The Kafka topic is `market-data`.

The `source` setting in [config/application.yml](config/application.yml) selects the input mode.

- `csv` replays recorded prices from a CSV file with `timestamp`, `ticker`, and `price` columns. The replay uses the time between rows and scales it by `csv.replay-speed`.
- `yf_websocket` listens for live Yahoo Finance price updates for the configured tickers and publishes them to Kafka.

Set `csv.shift-timestamps: true` to publish the first valid CSV quote at service startup or at an explicit `csv.start-timestamp` (ISO 8601 with timezone). Subsequent quotes preserve their original offsets from that first quote across all tickers. Replay speed only scales the wait between rows. With shifting disabled (default), quotes retain their CSV timestamps.

Set `csv.path` to a path relative to the market-data component directory or to an absolute path. The default, `data/prices.csv`, works from any working directory where the service can be launched. CSV replay and generation use the same path.

## Quote API

The service listens on port 8085. Clients use the [gateway](../gateway/docs/ROUTING.md) with a bearer token. The API reflects the most recent successfully published quote per asset in the running process.

| Request | Response |
| --- | --- |
| `GET /api/market/assets` | Feed `source`, `status`, and a `quotes` array sorted by asset. The array can be empty before prices arrive. |
| `GET /api/market/quote?asset=AAPL` | Feed `source`, `status`, and one `quote`. Use the exact symbol. Missing or empty `asset` returns 400. An unpublished symbol returns 404. |

Each quote includes `asset`, a decimal `price` string, and the original source `timestamp`. Feed status can be `starting`, `running`, `completed`, `disconnected`, or `failed`. CSV replay runs once per process start. After completion, the last published quotes remain available.

[Backend Kafka contracts](../docs/kafka-events.md#market-data)

[Docker deployment](docs/deployment.md)
