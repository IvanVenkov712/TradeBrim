# TradeBrim — Order Execution Service

The Order Execution Service turns Portfolio approvals into recorded trades and is the source of truth for trade executions. Traders can query their own trades through a read-only REST API.

The service uses Java 21, Spring Boot, Spring Data JPA, PostgreSQL, Liquibase, and Apache Kafka.

## Service boundaries

| Responsibility | Owning service |
| --- | --- |
| Order creation and lifecycle | Order Management |
| Approval, resource reservation, and cash and position settlement | Portfolio |
| Market price updates | Market Data |
| Execution price and quantity, trade persistence, and trade queries | Order Execution |

```mermaid
flowchart LR
    P[Portfolio] -->|OrderApprovedEvent| E[Order Execution]
    M[Market Data] -->|PriceUpdatedEvent| E
    E -->|OrderExecutedEvent| O[Order Management]
    E -->|OrderExecutedEvent| P
```

Order events share the `orders` topic and use the order ID as the Kafka key. Market Data publishes on `market-data`. Its `PriceUpdatedEvent` is read by Execution as `MarketPriceUpdatedEvent`. Execution reports a fill, and Portfolio handles settlement separately.

## MVP execution model

- Each approved `MARKET` order, `BUY` or `SELL`, fills in one trade for the full approved quantity in whole shares.
- The trade uses the latest positive price stored for the asset at execution time. Execution looks up that price independently of Portfolio's reservation.
- Approval processing deduplicates by event ID and by order ID. An equivalent approval with a new event ID records that ID and preserves the original trade. Conflicting execution details for the same order and a new event ID fail processing.
- PostgreSQL commits the successful event registration, the local order update, and the trade in one transaction. Kafka publication is asynchronous and is submitted during that transaction.

## Documented MVP limitations

- A missing usable price raises `PriceNotFoundException` and rolls back approval processing. The Kafka listener applies its retry and dead-letter policy. Any age of stored positive price is accepted. Waiting for market data, automatic recovery after dead-letter publication, and a dedicated execution-failure business event are deferred.
- PostgreSQL commits and Kafka sends have independent outcomes. A send can fail after a trade commits, and a published event can be visible before a database rollback. Transactional Outbox and reconciliation are deferred.
- Limit and Stop orders, partial fills, cancellation, liquidity, order book matching, and slippage are outside the MVP.
- Producers must preserve the payload when reusing an event ID for redelivery. Reusing the ID for a different payload can hide a conflict. [Known risks](docs/known-risks.md)

## Documentation

| Guide | Covers |
| --- | --- |
| [Local development](docs/local-development.md) | Prerequisites, profiles, configuration, and startup |
| [Docker deployment](docs/deployment.md) | Image build, production configuration, startup, and verification |
| [Architecture](docs/architecture.md) | Approval processing, transaction boundaries, and database schema |
| [Trading policies](docs/trading-policies.md) | Eligibility, price selection, and duplicate approvals |
| [Kafka events](../docs/kafka-events.md) | Topics, keys, payloads, retries, and dead-letter records |
| [REST API](docs/rest-api.md) | Authentication, trade lookup, filters, sorting, and pagination |
| [Testing](docs/testing.md) | Existing coverage, commands, and cross-service checks |
