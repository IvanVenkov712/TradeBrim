# Backend architecture

```mermaid
flowchart LR
    Client -->|HTTP| Gateway
    Gateway --> Auth
    Gateway --> Order
    Gateway --> Portfolio
    MarketData[Market Data] --> Prices[Kafka market-data]
    Prices --> Portfolio
    Prices --> Execution
    Order -->|Created| Orders[Kafka orders]
    Orders -->|Created and executed| Portfolio
    Portfolio -->|Approved or rejected| Orders
    Orders -->|Approved| Execution
    Execution -->|Executed| Orders
    Orders -->|Decision and fill| Order
    Portfolio -->|Cash shortfall| Alerts[Kafka portfolio-events]
```

[Gateway](../gateway/README.md) forwards the original path, query and bearer token. See [identity and access](system-rules.md#identity-and-access) for authentication and authorization. [Execution's trade API](../execution/docs/rest-api.md) has no gateway route.

Each trading service owns its PostgreSQL schema. Liquibase applies migrations. Kafka carries order and price data between services. [Market Data](../market_data/README.md) publishes CSV or live prices.

## Order lifecycle

Follow the [trading rules](trading-rules.md) from creation through settlement. The [price selection rules](trading-rules.md#market-prices) explain why reservation and execution prices can differ.

## Consistency

See [idempotency and recovery](system-rules.md#idempotency-and-recovery) for transaction boundaries, duplicate handling and missing publications.
