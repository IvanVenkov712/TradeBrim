# Market Data

Market Data is a TradeBrim microservice that turns incoming asset prices into `PriceUpdatedEvent` messages for downstream services. Each event carries the asset symbol, its new price, and the timestamp of the update. The Kafka topic is `market-data`.

The `source` setting in [config/application.yml](config/application.yml) selects the input mode.

- `csv` replays recorded prices from a CSV file with `timestamp`, `ticker`, and `price` columns. The replay uses the time between rows and scales it by `csv.replay-speed`.
- `yf_websocket` listens for live Yahoo Finance price updates for the configured tickers and publishes them to Kafka.

## CSV replay clock

The bundled configuration replays `data/high-frequency.csv` at `csv.replay-speed: 1`. With `csv.shift-timestamps: true`, the first valid quote takes the feed startup time. The service adds the same offset to every ticker. Set `csv.start-timestamp` to an ISO 8601 value with a timezone to anchor the replay to a fixed instant. Set `csv.shift-timestamps: false` to keep the recorded timestamps.

Replay speed controls the delay between rows. For example, at speed `2`, two quotes recorded ten seconds apart arrive about five seconds apart and their timestamps still differ by ten seconds.

Set `csv.path` to a path relative to the market-data component directory or to an absolute path. The [CSV generator](src/tradebrim/ohlcv_to_prices.py) writes to that same path. Choose a separate output path before generating data to preserve the bundled feed.

## Quote API

The service listens on port 8085. Clients use the [gateway](../gateway/docs/ROUTING.md) with a bearer token. The API keeps the successfully published quote with the newest timestamp per asset in memory. An equal timestamp preserves the first quote.

| Request | Response |
| --- | --- |
| `GET /api/market/assets` | Feed `source`, `status`, and a `quotes` array sorted by asset. The array can be empty before prices arrive. |
| `GET /api/market/quote?asset=AAPL` | Feed `source`, `status`, and one `quote`. Use the exact symbol. Missing or empty `asset` returns 400. An unpublished symbol returns 404. |

Each quote includes `asset`, a decimal `price` string, and the published `timestamp`, including any replay shift. Feed status can be `starting`, `running`, `completed`, `disconnected`, or `failed`. CSV replay runs once per process start. After completion, the last published quotes remain available.

[Backend Kafka contracts](../docs/kafka-events.md#market-data)

[Docker deployment](docs/deployment.md)
