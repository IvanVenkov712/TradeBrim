# Portfolio Service architecture

## Service boundaries

Portfolio owns cash, positions, reservations, and the database records needed to settle executions safely. Order Management owns order creation and lifecycle. Order Execution owns trade execution, including the execution price and quantity. Market Data supplies prices, and Auth supplies user identity for the HTTP API. Portfolio reads its own PostgreSQL database for prices and trading state.

```mermaid
flowchart LR
    Client["API client"] -->|"HTTP + Auth Service JWT"| Portfolio["Portfolio Service"]
    Management["Order Management"] -->|"OrderCreatedEvent"| Orders["Kafka orders"]
    Execution["Order Execution"] -->|"OrderExecutedEvent"| Orders
    Orders --> Portfolio
    Portfolio -->|"Approval or rejection"| Orders
    Market["Market Data"] --> Prices["Kafka market-data"]
    Prices --> Portfolio
    Portfolio --> Database["Portfolio PostgreSQL"]
```

Spring MVC routes HTTP requests to `PortfolioController`. Spring Security authenticates the JWT before the controller passes the user ID to the portfolio and position services. Kafka listeners dispatch order events to `OrderEventProcessingService` and price updates to `PricesService`. Service methods own business decisions and transaction boundaries. Spring Data repositories perform database reads and writes, and Liquibase defines the schema and constraints.

## Event contracts

| Event | Direction | Topic | Purpose |
| --- | --- | --- | --- |
| `OrderCreatedEvent` | Inbound | `orders` | Validate ownership, decide whether to reserve resources, and publish the decision. |
| `OrderExecutedEvent` | Inbound | `orders` | Settle the reported trade and release the order's reservation. |
| `PriceUpdatedEvent` | Inbound | `market-data` | Update the most recent known price for an asset. |
| `OrderApprovedEvent` | Outbound | `orders` | Carries the approved order after the reservation update succeeds in the transaction. |
| `OrderRejectedEvent` | Outbound | `orders` | Carries the order ID and rejection reason. |

The order listener uses group `portfolio-service` and dispatches incoming JSON by the Kafka type header. Its default handler ignores other events on the shared topic, including Portfolio's decisions. The market data listener uses group `portfolio-service-market-data` and deserializes records as `PriceUpdatedEvent`. Both consumers start from the earliest retained records when their group has no committed offsets. See the [application configuration](../src/main/resources/application.yaml) for the order type mappings.

## Data ownership

| Table | Purpose |
| --- | --- |
| `portfolios` | Owner, portfolio name, total cash, and reserved cash. |
| `positions` | Total and reserved quantity for each portfolio and asset. |
| `processed_orders` | Order identity, approval decision, recorded reservation, and execution flag. |
| `applied_trades` | Trade IDs and their associated orders. |
| `processed_events` | Processed order event IDs. |
| `latest_market_prices` | One price per asset, shared by all Portfolio replicas. |

PostgreSQL constraints enforce unique portfolio names per user, unique positions per portfolio and asset, non-negative reserved cash, and `0 <= reservedQuantity <= quantity`. The market price upsert updates an asset only when the incoming event timestamp is strictly newer, so older and equal-timestamp updates leave the stored row intact. See the [Liquibase changelog](../src/main/resources/db/changelog/db.changelog-master.yaml).

[Migration 007](../src/main/resources/db/changelog/migrations/007-add-processed-order-details.sql) truncates `applied_trades` and `processed_orders` while keeping reserved balances in `portfolios` and `positions`. All existing Portfolio databases were initialized with a changelog that included migration 007. On a fresh database, Liquibase runs it before the service processes orders, so both tables are empty and there are no active reservations. Applying migration 007 to a database with pre-existing active reservations would leave those balances reserved after the corresponding order records are gone.

## Transactions and idempotency

- **Approval.** Register the event ID, claim the order ID, conditionally reserve cash or units, and record the decision in one database transaction. Conditional updates put the availability check and reservation in the same SQL statement, so competing orders cannot reserve the same available resources.
- **Settlement.** Register the event ID and claim the trade ID in the transaction that validates the order, sets its executed flag, updates balances and positions, and releases its reservation. An exception rolls back those database changes together.
- **Redelivery.** Conflict-safe inserts suppress repeated event, order, and trade IDs. A duplicate order ID under a fresh event ID produces no additional reservation or decision. A separate trade ID for an already executed order fails the conditional update of that order's executed flag.
- **Publication.** The Kafka publisher submits decision events asynchronously during approval processing. A decision can reach Kafka before the database transaction commits, and a send failure can leave a committed decision absent from Kafka. Redelivery of an already committed order will skip publication. The transactional outbox is deferred.

See the [trading and settlement policies](trading-policies.md) for approval rules, settlement validation, and processing failures.

## Kafka publication logs

The Kafka publisher logs the full `OrderApprovedEvent` at `INFO` on successful sends and at `ERROR` on failed sends. The event includes the user ID, portfolio ID, asset, side, and quantity, which help trace orders during testing and debugging. Broader access to these logs can expose user-linked order details, and longer log retention can preserve those details after the source records are removed. Revisit which fields are logged if access or retention expands.
