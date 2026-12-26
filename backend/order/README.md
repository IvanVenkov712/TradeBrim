# TradeBrim - Order Management Service

The Order Management Service is the TradeBrim microservice responsible for creating, storing, and managing the lifecycle of trading orders.

It is the source of truth for orders and their states. Resource availability, reservation, trade execution, and portfolio settlement are handled by other microservices.

This document describes the intended MVP architecture and planned extensions. It does not imply that every feature described below has already been implemented.

## Technology Stack

- Java 17+
- Spring Boot
- Spring Data JPA / Hibernate
- PostgreSQL
- Apache Kafka / Spring for Apache Kafka
- Spring Security / JWT

## Responsibilities

### 1. Order Creation

- Provide a REST API for creating orders.
- Validate incoming request data.
- Identify the user through a validated JWT and enforce access control.
- Generate a unique order identifier.
- Persist new orders with the initial state `PENDING_APPROVAL`.
- Publish an `OrderCreatedEvent` when a new order is successfully created.
- Ensure idempotency when order creation requests are retried.

### 2. Order Lifecycle Management

- Reflect approval and rejection decisions received from the Portfolio Service.
- Reflect order executions received from the Order Execution Service.
- Enforce valid state transitions.
- Prevent conflicting changes during concurrent processing.
- Store relevant order execution information.

### 3. Order Retrieval

- Retrieve individual orders.
- Retrieve orders belonging to a user.
- Filter orders by portfolio, asset, state, type, creation date, and other criteria.
- Support sorting and pagination.
- Enforce access control when accessing orders.

## Order Lifecycle

The MVP supports fully executed market orders, without partial fills or order cancellation.

```mermaid
stateDiagram-v2
    [*] --> PENDING_APPROVAL
    PENDING_APPROVAL --> PENDING_EXECUTION: OrderApproved
    PENDING_APPROVAL --> REJECTED: OrderRejected
    PENDING_EXECUTION --> EXECUTED: OrderExecuted
    REJECTED --> [*]
    EXECUTED --> [*]
```

| State | Description |
| --- | --- |
| `PENDING_APPROVAL` | A newly created order awaiting a decision from the Portfolio Service. |
| `PENDING_EXECUTION` | An approved order with the required resources reserved, awaiting execution. |
| `REJECTED` | An order that has not been approved. |
| `EXECUTED` | An order whose full execution has been confirmed. |

`REJECTED` and `EXECUTED` are terminal states in the current MVP.

The `EXECUTED` state indicates that the order has been executed by the Order Execution Service. It **does not guarantee** that the Portfolio Service has already completed settlement and applied the trade to the portfolio.

## Event-Driven Communication

The Order Management Service communicates asynchronously with other microservices through Apache Kafka.

```mermaid
flowchart TD
    Client["Client / REST API"] --> OMS["Order Management Service"]
    OMS -->|OrderCreated| PS["Portfolio Service"]
    PS -->|OrderApproved / OrderRejected| OMS
    PS -->|OrderApproved| OES["Order Execution Service"]
    OES -->|OrderExecuted| OMS
    OES -->|OrderExecuted| PS
    MDS["Market Data Service"] -->|PriceUpdated| OES
    MDS -->|PriceUpdated| PS
```

The diagram represents logical event flows rather than the specific Kafka topic and partition topology.

### Published Events

| Event | Description |
| --- | --- |
| `OrderCreatedEvent` | Published when a new order is successfully created, initiating its processing by the Portfolio Service. |

### Consumed Events

| Event | Description | State transition |
| --- | --- | --- |
| `OrderApprovedEvent` | The Portfolio Service has approved the order and reserved the required resources. | `PENDING_APPROVAL → PENDING_EXECUTION` |
| `OrderRejectedEvent` | The Portfolio Service has rejected the order. | `PENDING_APPROVAL → REJECTED` |
| `OrderExecutedEvent` | The Order Execution Service has confirmed execution. The relevant execution information is recorded. | `PENDING_EXECUTION → EXECUTED` |

Event processing must distinguish between duplicate, valid, conflicting, and prematurely received events. A failed state transition does not necessarily mean that the event can be safely ignored.

## Idempotency

Idempotency is enforced at two independent levels: HTTP requests and Kafka events.

### HTTP Request Idempotency

When creating an order, the client provides an `Idempotency-Key`.

The uniqueness of the key is enforced at the database level through:

```sql
UNIQUE (user_id, idempotency_key)
```

Atomic order creation can use PostgreSQL's conflict-handling mechanism:

```sql
ON CONFLICT (user_id, idempotency_key) DO NOTHING
```

The service behaves as follows:

1. Attempt to create the order atomically.
2. If the order is successfully created, publish an `OrderCreatedEvent` and return the new order.
3. If an order with the same idempotency key already exists, compare the original request parameters with the new request.
4. If the parameters match, return the existing order without publishing another event.
5. If the parameters conflict, reject the request with an idempotency conflict.

### Event Idempotency

- Record previously processed `eventId` values.
- Prevent duplicate application of events.
- Validate state transitions.
- Detect conflicting events.
- Detect repeated `tradeId` values, including those received through events with different `eventId` values.
- Verify that an execution corresponds to the order to which it refers.

Recording a processed event and applying its resulting changes to the local database must occur within the same transaction. If an unexpected error occurs, the transaction must roll back so that the event is not incorrectly marked as successfully processed.

Receiving the same event again is different from receiving a new event containing a previously known trade. Conflicting executions must not be silently ignored.

## Data Persistence

### Orders

The `orders` table is the primary source of order data. It stores information such as:

- Order identifier.
- User and portfolio identifiers.
- Asset.
- Side (`BUY` or `SELL`).
- Order type.
- Quantity.
- Current state.
- Idempotency key.
- Timestamps, if included in the domain model.

For fully executed orders, the trade identifier, execution price, execution quantity, and execution timestamp may also be stored.

### Processed Events

The `processed_events` table records successfully processed Kafka events and ensures idempotency when events are redelivered.

### Order Executions (Optional)

A separate `order_executions` table may be introduced to store relevant execution information and detect conflicting trades.

For the current MVP, storing information about the single full execution directly in the `orders` table is sufficient. When partial fills are introduced, a separate table will allow multiple trades to be associated with a single order.

The Order Management Service does not replace the Order Execution Service as the source of truth for trades.

### Outbox Events (Planned)

The `outbox_events` table is planned as part of a future Transactional Outbox implementation.

The goal is to persist a new order and its corresponding outgoing event atomically in the local database, then reliably publish the event to Kafka afterward (for example, through Debezium).

Until the Outbox pattern is introduced, directly publishing events to Kafka and writing to PostgreSQL does not automatically provide a single atomic transaction.

## Service Boundaries

| Responsibility | Owning service |
| --- | --- |
| Creating, storing, and retrieving orders | Order Management Service |
| Managing order states | Order Management Service |
| Checking resource availability | Portfolio Service |
| Reserving and releasing resources | Portfolio Service |
| Updating cash balances and positions | Portfolio Service |
| Providing market data | Market Data Service |
| Determining execution price and quantity | Order Execution Service |
| Creating and storing trades | Order Execution Service |
| Managing users and issuing JWTs | Auth Service |
| Calculating financial metrics | Statistics Service (planned) |

In short:

- **Order Management Service:** What has the user ordered, and what is the current state of the order?
- **Portfolio Service:** What resources does the user have available, and what do they own?
- **Order Execution Service:** When, at what price, and in what quantity was the order executed?

## Consistency and Reliability

- Enforce valid state transitions.
- Protect against concurrent changes through appropriate transactional mechanisms and locking, or atomic conditional updates.
- Handle duplicate delivery of Kafka events.
- Account for potentially out-of-order event delivery, particularly across different topics.
- Distinguish safe duplicates from genuine conflicts.
- Provide a recovery mechanism for unexpected processing failures, such as retries and a Dead Letter Topic.
- Introduce reliable event publishing through the Transactional Outbox pattern as a future improvement.

## Roadmap

The following features are outside the scope of the current MVP:

- [ ] Manage order cancellation requests and coordinate with the Order Execution Service.
- [ ] Support partial fills (`PARTIALLY_FILLED`).
- [ ] Track executed and remaining quantities.
- [ ] Support Limit and Stop orders as order types and manage their lifecycle.
- [ ] Maintain a history of order state transitions.
- [ ] Implement reliable event publishing through the Transactional Outbox pattern.

Determining when Limit and Stop orders should be executed, and making the final decision between execution and cancellation, remain the responsibility of the Order Execution Service. The Order Management Service coordinates and reflects the corresponding requests and outcomes.

## References

- [PostgreSQL — INSERT and ON CONFLICT](https://www.postgresql.org/docs/current/sql-insert.html)
- [Spring for Apache Kafka — Transactions](https://docs.spring.io/spring-kafka/reference/kafka/transactions.html)
