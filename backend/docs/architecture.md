# Backend architecture

```mermaid
flowchart LR
    Client <-->|HTTP and WebSocket| Gateway
    Gateway <-->|STOMP over WebSocket| Realtime
    Prices --> Realtime
    Orders --> Realtime
    Alerts --> Realtime
    Gateway --> Auth
    Gateway --> Order
    Gateway --> Portfolio
    Gateway --> Execution
    Gateway --> MarketData
    MarketData[Market Data] --> Prices[Kafka market-data]
    Prices --> Portfolio
    Prices --> Execution
    Order -->|Creation| OrderDB[(Order outbox)]
    Portfolio -->|Decision or cash shortfall| PortfolioDB[(Portfolio outbox)]
    Execution -->|Fill| ExecutionDB[(Execution outbox)]
    OrderDB --> Connect[Debezium]
    PortfolioDB --> Connect
    ExecutionDB --> Connect
    Connect -->|Order lifecycle| Orders[Kafka orders]
    Orders -->|Created and executed| Portfolio
    Orders -->|Approved| Execution
    Orders -->|Decision and fill| Order
    Connect -->|Cash shortfall| Alerts[Kafka portfolio-events]
```

[Gateway](../gateway/README.md) forwards the original path, query and bearer token. See [identity and access](system-rules.md#identity-and-access) for authentication and authorization. The gateway also exposes the [trade API](../execution/docs/rest-api.md) and the [market quote API](../market_data/README.md#quote-api).

Auth, Order, Portfolio, and Execution each use a separate PostgreSQL database in Compose. Liquibase applies migrations. Kafka carries order and price data between services. [Market Data](../market_data/README.md) publishes CSV or live prices.

[Realtime](../realtime/README.md) forwards prices to asset topics and order and cash shortfall events to private user queues. The browser applies price updates directly and refreshes trading records over HTTP after private notifications.

## Order lifecycle

Follow the [trading rules](trading-rules.md) from creation through settlement. The [price selection rules](trading-rules.md#market-prices) explain why reservation and execution prices can differ.

## Consistency

Order, Portfolio and Execution write to their own [transactional outbox](transactional-outbox.md). Debezium reads committed changes and routes them to Kafka. See [idempotency and recovery](system-rules.md#idempotency-and-recovery) for consumer behavior.
