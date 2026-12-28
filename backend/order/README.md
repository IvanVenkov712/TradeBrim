# TradeBrim Order Management Service

The Order Management Service owns trading orders and their lifecycle. Portfolio Service checks and reserves resources and settles trades. Order Execution Service executes orders and owns trade records.

The service runs on Java 21 and uses Spring Boot, Spring Data JPA, PostgreSQL, Liquibase, Kafka, and Spring Security.

## Getting started

- [Local development](docs/local-development.md) covers PostgreSQL, Kafka, JWT setup, and startup commands.
- [Docker deployment](docs/deployment.md) covers building, configuring, running, and checking the container.
- [REST API](docs/rest-api.md) covers order creation, lookup by ID, search, authentication, and HTTP idempotency.
- [Architecture](docs/architecture.md) covers service boundaries, persistence, and transactions.
- [Trading policies](docs/trading-policies.md) covers order states and how decisions and executions are applied.
- [Kafka events](../docs/kafka-events.md) covers record formats, retries, and dead-letter handling.
- [Testing](docs/testing.md) covers Maven commands and test infrastructure.
- [Known risks](docs/known-risks.md) describes failure modes in the current implementation.

## Current behavior

- `POST /api/orders/create` creates a `PENDING_APPROVAL` order for the authenticated trader and submits an `OrderCreatedEvent` to Kafka.
- `GET /api/orders/{orderId}` returns one order belonging to the authenticated trader.
- `GET /api/orders` searches the authenticated trader's orders with filters, sorting, and pagination.
- Kafka events drive approval, rejection, and full execution. The market-order flow ends at `REJECTED` or `EXECUTED`. `EXECUTED` confirms execution by Order Execution Service. Portfolio settlement occurs separately.

```mermaid
stateDiagram-v2
    [*] --> PENDING_APPROVAL
    PENDING_APPROVAL --> PENDING_EXECUTION: OrderApprovedEvent
    PENDING_APPROVAL --> REJECTED: OrderRejectedEvent
    PENDING_EXECUTION --> EXECUTED: OrderExecutedEvent
    REJECTED --> [*]
    EXECUTED --> [*]
```

## Persistence and event handling

Liquibase manages the `orders`, `processed_events`, and `order_executions` tables. The last table stores the trade ID, order ID, execution price, and execution quantity for a recorded full execution.

- **HTTP idempotency.** PostgreSQL enforces uniqueness on `(user_id, idempotency_key)`. An equivalent retry returns the existing order in its current state. Changed request fields under the same key for the same user result in HTTP `409`.
- **Event idempotency.** After decoding and validation, the consumer records each new `eventId` in the same PostgreSQL transaction as the resulting changes. Processing failures roll back both. An already processed ID skips the business checks and database updates. For a different event ID, the service checks repeated approvals, rejections, and executions against the stored order and execution data.
- **Concurrent updates.** Event-driven state transitions acquire a write lock on the order row. The order also has a JPA version field to guard against stale writes.
- **Kafka.** The service publishes order creation to `orders` and consumes approval, rejection, and execution from the same topic in group `order-service`. The consumer error handler can retry failed records and route them to `orders.order.DLT`.

## Roadmap

The implemented trading flow covers full market-order execution. Partial fills, cancellation, Limit and Stop execution rules, and state-transition history are planned.

### Outbox events (planned)

Order creation currently submits the Kafka send asynchronously while the PostgreSQL transaction is open. If the broker reports a send failure asynchronously, the order can still commit. An HTTP retry with the same key returns the stored order without submitting another event. The planned Transactional Outbox would persist the order and its outgoing event in one database transaction so a relay can send and retry the event independently of the HTTP request. [Known risk and impact](docs/known-risks.md#lost-order-creation-event-after-a-kafka-send-failure)
