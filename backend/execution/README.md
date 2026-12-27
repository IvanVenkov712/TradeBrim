# TradeBrim — Order Execution Service

The Order Execution Service is responsible for executing approved trading orders and recording the resulting trades. It is the source of truth for trade executions within TradeBrim.

This document describes the intended MVP and its deliberately deferred improvements, rather than asserting that all features are already implemented.

## Technology Stack

- Java 17+
- Spring Boot
- Spring Data JPA / Hibernate
- PostgreSQL
- Apache Kafka / Spring for Apache Kafka

## Responsibilities

- Consume approved orders from the Portfolio Service.
- Maintain the latest known market price for each asset using market data events.
- Determine execution prices and quantities.
- Execute approved orders and persist the resulting trades.
- Publish execution events for the Order Management and Portfolio services.
- Ensure idempotent and concurrency-safe processing.

The service does not create orders on behalf of users, approve orders, reserve resources, manage order lifecycle states, or settle trades against portfolios.

## MVP Execution Model

- Only `MARKET` orders are supported, for both `BUY` and `SELL`.
- Each approved order is executed in full, producing a single trade.
- Execution uses the latest known price for the asset at the time of processing, regardless of the price used for resource reservation.
- The execution quantity equals the approved order quantity. Only whole shares are supported.
- Liquidity, slippage, order books, and matching against other orders are not simulated.
- Partial fills, Limit/Stop orders, and cancellation are outside the MVP.

An execution confirms that a trade has occurred; it does not confirm that the Portfolio Service has completed settlement.

## Event-Driven Communication

```mermaid
flowchart LR
    PS["Portfolio Service"] -->|OrderApprovedEvent| OES["Order Execution Service"]
    MDS["Market Data Service"] -->|PriceUpdatedEvent| OES
    OES -->|OrderExecutedEvent| OMS["Order Management Service"]
    OES -->|OrderExecutedEvent| PS
```

The diagram represents logical event flows, not individual Kafka topics.

### Consumed Events

| Event | Producer | Behavior |
| --- | --- | --- |
| `OrderApprovedEvent` | Portfolio Service | Execute the approved order and record its trade. |
| `PriceUpdatedEvent` | Market Data Service | Update the latest known price for the corresponding asset. |

### Published Events

| Event | Consumers | Behavior |
| --- | --- | --- |
| `OrderExecutedEvent` | Order Management Service, Portfolio Service | Confirm execution and provide the trade details required to update order state and settle the portfolio. |

The intended Kafka topology uses a shared `order-events` topic with `orderId` as the key for all order lifecycle events. Each service uses its own consumer group. Preserve sequential processing within each partition and consistent key serialization and partitioning across producers. Market data is a separate event stream; no ordering between that stream and order events is assumed.

## Execution Flow

When an `OrderApprovedEvent` is received:

1. Check event idempotency and whether the order has already been executed.
2. Validate the approved order and its supported execution type.
3. Retrieve the latest known price for its asset.
4. If no price is available, throw `PriceNotFoundException`.
5. Create a trade using the approved order's details, the current known price, and its full quantity.
6. Persist the trade and the successful event-processing record within the same local database transaction.
7. Publish an `OrderExecutedEvent` containing the trade.

The database write and event publication are not assumed to be atomic with each other in the MVP. See the documented limitations below.

## Data Persistence

### Trades

Each trade represents the actual execution of an order and includes:

- `tradeId`
- `orderId`
- `userId`
- `portfolioId`
- `asset`
- `side`
- `executionPrice`
- `executionQuantity`
- `orderType`

An execution timestamp may be stored if included in the domain model. Use appropriate exact numeric types for monetary values and quantities.

The trade is an immutable execution record. Enforce unique trade IDs and, for the current single-fill model, a database-level uniqueness constraint on `orderId`.

### Latest Market Prices

Maintain the latest known price for each asset independently of order processing. Price updates must not themselves trigger trades in the MVP.

### Processed Events

Record successfully processed event identifiers to prevent repeated application of Kafka events.

## Idempotency and Consistency

- Deduplicate redelivered events by `eventId`.
- Independently prevent multiple trades for the same order, even when repeated approvals have different event IDs.
- Compare immutable order details when an approval refers to an already executed order. Treat identical approvals as safe duplicates and conflicting approvals as errors.
- Do not recalculate an existing trade using a newer market price or create a new trade for a duplicate approval.
- Protect against concurrent duplicate execution using database constraints and appropriate transactional mechanisms.
- Register processed events and persist their local effects atomically. Unexpected processing failures must roll back rather than incorrectly marking an event as processed.

See [reuse of an event ID for a different order approval](docs/known-risks.md#reuse-of-an-event-id-for-a-different-order-approval).

## Documented MVP Limitations

### Missing and stale market prices

If an approved order cannot be executed because no price is available for the asset, the service throws `PriceNotFoundException`. No trade is created, no execution event is published, and the approval must not be marked as successfully processed.

The MVP does **not** check price staleness or enforce a maximum price age. A previously received price may therefore be used even if it is outdated.

More advanced missing-price recovery, waiting for market data, and stale-price policies are deliberately deferred. A missing price is not interpreted as an order rejection by the Execution Service.

### Transactional Outbox

Transactional Outbox and the consistency problems it addresses are deliberately deferred.

Direct Kafka publication and PostgreSQL persistence do not form one atomic operation. A trade may be committed without its execution event being published, or an event may become visible even though the corresponding database transaction subsequently fails. Duplicate-event handling alone does not resolve these failure windows.

Reliable publication and reconciliation will be addressed later, potentially with a transactional outbox and Debezium.

### Simplified execution

The execution model does not account for market liquidity, order book depth, slippage, cancellation races, or partial executions. No dedicated execution-failure business event is introduced for missing prices in the MVP.

## Service Boundaries

| Responsibility | Owning service |
| --- | --- |
| Order creation and lifecycle | Order Management Service |
| Approval and resource reservation | Portfolio Service |
| Market data production | Market Data Service |
| Execution price and quantity determination | Order Execution Service |
| Trade creation and persistence | Order Execution Service |
| Cash and position settlement | Portfolio Service |

## Roadmap

- [ ] Define robust missing-price handling and price freshness policies.
- [ ] Introduce Transactional Outbox and associated consistency/recovery mechanisms.
- [ ] Support Limit and Stop orders.
- [ ] Support partial fills and remaining quantities.
- [ ] Coordinate order cancellation and execution.
- [ ] Consider more realistic execution models, including liquidity and slippage.

## References

- [Apache Kafka — Introduction and event ordering](https://kafka.apache.org/documentation/)
