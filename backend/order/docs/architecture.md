# Order Service architecture

Order Service owns the stored order and its lifecycle. Auth Service issues trader tokens. Portfolio Service checks portfolio ownership, reserves cash for buys or units for sells, and settles trades. Order Execution Service determines fills and owns trade records. Order Service records the outcome reported by those services. The Kafka diagram shows the logical order flow through the shared topic.

```mermaid
flowchart LR
    Trader -->|REST with trader JWT| OrderService[Order Service]
    OrderService -->|Order data and processed event IDs| Database[(PostgreSQL)]
    OrderService -->|OrderCreatedEvent| Orders[Kafka orders]
    Orders -->|OrderCreatedEvent and OrderExecutedEvent| Portfolio[Portfolio Service]
    Portfolio -->|OrderApprovedEvent or OrderRejectedEvent| Orders
    Orders -->|OrderApprovedEvent| Execution[Order Execution Service]
    Execution -->|OrderExecutedEvent| Orders
    Orders -->|Approval, rejection, and execution| OrderService
```

See the [REST API](rest-api.md) for trader access, the [trading policies](trading-policies.md) for transitions, and the [Kafka contract](../../docs/kafka-events.md) for record formats and recovery.

## PostgreSQL

Liquibase applies migrations on startup and Hibernate validates the resulting schema. [Liquibase changelog](../src/main/resources/db/changelog/db.changelog-master.yaml)

| Table | Data and constraints |
| --- | --- |
| `orders` | Order UUID, trader and portfolio IDs, asset, side, type, quantity, state, rejection reason, timestamps, idempotency key, and JPA version. A unique constraint covers `(user_id, idempotency_key)`. |
| `processed_events` | Event UUID as the primary key and local processing time. One ID namespace covers approval, rejection, and execution. |
| `order_executions` | Trade UUID as the primary key, an order foreign key, execution price, execution quantity, and local processing time. The service enforces the full-execution rule when applying an event. |

## Transactions and concurrency

### HTTP requests

Creation inserts a pending order with PostgreSQL `ON CONFLICT (user_id, idempotency_key) DO NOTHING`, then loads the row by that pair. The database serializes competing inserts for the same key. The winning insert submits `OrderCreatedEvent`. A matching retry returns the existing order in its current state, and changed order fields produce HTTP `409`. Lookup and search run in read-only transactions and scope results to the JWT subject. [Order service](../src/main/java/com/tradebrim/order/service/OrderService.java)

The Kafka send runs asynchronously while the creation transaction is open. An immediate send exception propagates and rolls back creation. A later send failure is logged and the database write can still commit. Kafka publication and database commit are separate operations. [Lost order creation event](known-risks.md#lost-order-creation-event-after-a-kafka-send-failure)

### Incoming events

`OrderEventService` inserts the event UUID into `processed_events` with `ON CONFLICT (id) DO NOTHING`. An existing ID ends processing for that delivery. A new ID and the order changes, including any execution insert, commit together. An exception while applying the event rolls back the ID and the changes so the same event can be processed on retry.

For approval, rejection, and execution, `OrderService` acquires a pessimistic write lock when it first loads the order. The next writer checks its rules against the state left by the preceding transaction. JPA `@Version` guards against stale writes. If a caller has already loaded the entity into the same persistence context, acquiring the lock can leave the managed entity stale. Refresh it under the lock before checking its state. [Stale order state after acquiring a write lock](known-risks.md#stale-order-state-after-acquiring-a-write-lock)
