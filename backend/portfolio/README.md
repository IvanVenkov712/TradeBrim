# Portfolio Service

The Portfolio Service is a microservice in **TradeBrim** responsible for managing user portfolios, cash balances, asset positions, and order reservations. It determines whether portfolios have sufficient resources to cover new orders and applies executed trades to their balances and positions.

The service communicates with the other trading services through Apache Kafka and stores the latest market prices in PostgreSQL.

## Responsibilities

- Create and retrieve user portfolios.
- Maintain cash balances and asset holdings.
- Calculate available cash and asset quantities.
- Approve or reject orders based on resource availability.
- Reserve cash for buy orders and asset quantities for sell orders.
- Apply executed trades and release the corresponding reservations.
- Maintain the latest known market prices.
- Prevent duplicate processing of events and trades.

Order creation and lifecycle management belong to the Order Management Service. Trade execution and execution prices are determined by the Order Execution Service, not by the Portfolio Service.

## Trading rules

The initial version supports simulated trading with:

- Market buy and sell orders.
- Whole asset units and a single cash currency (USD).
- At most one trade can be applied per approved order.
- Long-only positions: position quantities must never become negative.
- No short selling or margin-based order approval.

A buy order must be covered by available cash at the time of approval. A sell order must be covered by available units of the requested asset.

A market buy's final execution price may differ from its estimated price at approval. Under the intended cash policy, an already executed buy may result in a negative cash balance. A negative cash balance does not authorize further buys; sells of owned, unreserved assets remain possible.
## Balances and reservations

A reservation earmarks resources for a specific order without immediately changing the total cash balance or position quantity.

```text
availableCash     = cash - reservedCash
availableQuantity = quantity - reservedQuantity
```

The following invariants must be maintained:

- `reservedCash >= 0`
- `quantity >= 0`
- `0 <= reservedQuantity <= quantity`
- Each portfolio has at most one position per asset.
- Each order's reservation is created and released at most once.

For example, if a portfolio owns 10 shares and 3 are reserved for a pending sell order, only 7 shares are available for other sell orders.

## Domain model

| Entity | Purpose |
| --- | --- |
| `Portfolio` | User-owned portfolio containing its name, cash balance, and reserved cash. |
| `Position` | Quantity and reserved quantity of a specific asset within a portfolio. |
| `ProcessedOrder` | Tracks an order by ID, its reserved cash or quantity, and whether its trade has been applied. |
| `AppliedTrade` | Records a trade ID and links it to the processed order. |
| `ProcessedEvent` | Records processed event identifiers for deduplication. |

Portfolio names are unique per user. Asset positions are unique by the combination of portfolio and asset.

Cash amounts and prices use `BigDecimal`; whole asset quantities use `BigInteger`.

## Event-driven communication

The following describes the intended order-processing behavior.

### Incoming events

| Event | Producer | Responsibility |
| --- | --- | --- |
| `OrderCreatedEvent` | Order Management Service | Check availability and approve or reject the order. |
| `OrderExecutedEvent` | Order Execution Service | Reflect the executed trade in the portfolio and release its reservation. |
| `PriceUpdatedEvent` | Market Data Service | Update the latest stored price for an asset. |

### Outgoing events

| Event | When it is published |
| --- | --- |
| `OrderApprovedEvent` | The required resources have been successfully reserved. |
| `OrderRejectedEvent` | The order cannot be covered or fails portfolio validation. |
| Cash shortfall event (name TBD) | An executed buy causes a cash deficit. |

### Order approval

When an `OrderCreatedEvent` is received:

1. Validate the order, portfolio ownership and positive order quantity.
2. For a BUY, estimate the required cash using the latest known asset price. If no valid price is available, the order cannot be approved.
3. For a SELL, check the available quantity of the asset.
4. Atomically reserve the required cash or quantity and record the reservation.
5. Publish `OrderApprovedEvent` if successful; otherwise publish `OrderRejectedEvent` without modifying existing reservations.

### Trade application

When an `OrderExecutedEvent` is received, the service uses the trade's actual execution price and quantity.

| Side | Cash | Position |
| --- | --- | --- |
| BUY | Decrease by execution price × quantity | Increase by executed quantity; create the position if absent. |
| SELL | Increase by execution price × quantity | Decrease by executed quantity. |

The trade application and reservation release must be atomic. If an execution would cause a negative position or conflict with another reservation, it must be flagged for reconciliation rather than silently applied or discarded.

An executed buy may leave the portfolio with negative cash. Reporting those shortfalls for reconciliation is planned.

### Market data

Portfolio replicas share the `portfolio-service-market-data` consumer group and store one price per asset in PostgreSQL. An update replaces the stored price only when its event timestamp is strictly newer. The first deployment reads the available `market-data` history when the new group has no committed offsets.

BUY approval reads the stored price from PostgreSQL. An asset needs a positive stored price before a BUY can be approved.

## Consistency and reliability

- Availability checks and reservations must be performed atomically to prevent concurrent orders from reserving the same resources.
- Database constraints should enforce position uniqueness and non-negative quantities.
- Event registration and its database changes share a transaction. Repeating an event ID has no effect.
- Order creation is deduplicated by order ID. A repeated order does not reserve resources again or publish another decision, even if the event ID is different.
- Trade application is deduplicated by trade ID. An atomic update also allows at most one applied trade per order. A different trade ID for an already executed order is treated as an inconsistent execution.
- Database commits and Kafka publication can succeed or fail independently. The transactional outbox is deferred.
- Transient processing failures must be retried safely. Permanent inconsistencies require reconciliation rather than repeated balance changes.

## Technology stack

- Java 21
- Spring Boot
- Spring Data JPA and Hibernate
- PostgreSQL
- Liquibase
- Spring for Apache Kafka
- Spring Security (OAuth2 Resource Server / JWT)
- Spring Boot Actuator
- Maven
- JUnit and Testcontainers

See [pom.xml](pom.xml) for the module's actual dependency versions.

## Current development status

The service implements portfolio creation and retrieval, market price storage, order reservation, and trade application. Settlement validation and reconciliation are still in development.

Until full partial-fill support is implemented, settlement accepts a single execution for less than the ordered quantity. Applying that execution releases the full reservation and marks the order as executed.

Short selling, fractional quantities, and additional order types are outside the initial scope. Reservation release for canceled or failed orders and the final shortfall/reconciliation event contract still need to be defined.

## Technical references

- [PostgreSQL constraints](https://www.postgresql.org/docs/current/ddl-constraints.html)
- [Spring for Apache Kafka transactions](https://docs.spring.io/spring-kafka/reference/kafka/transactions.html)
