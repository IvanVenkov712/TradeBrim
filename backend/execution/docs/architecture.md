# Architecture

Execution has two Kafka inputs and a read-only HTTP API. The market data listener updates a local price cache. The order listener processes approvals, using that cache and a separate database transaction for each approval. The API reads committed trades from PostgreSQL.

## Approval transaction

1. The Kafka listener validates the deserialized approval and its nested order.
2. `OrderExecutionEventService` opens a transaction and attempts to insert the event ID into `processed_events` with `ON CONFLICT DO NOTHING`. An existing ID ends processing for that delivery.
3. `OrderExecutionService` attempts a conflict-safe insert into `approved_orders` with local state `PENDING_EXECUTION`. It checks that the type is `MARKET` and takes a pessimistic write lock on the order row.
4. For a new order, it reads the latest usable price, saves one full trade, changes the local order state to `EXECUTED`, and stores an `OrderExecutedEvent` in the outbox with a new event ID. For an existing order, it checks that the execution details match and that the local state is `EXECUTED`.
5. Commit makes the event registration, order, trade and outgoing event visible together. A serialization or outbox insert error rolls back all four writes. A connector failure after commit delays delivery.

Debezium relays the committed fill to Order and Portfolio through `orders`. A duplicate approval produces no second fill or outbox row. A delayed relay can leave the reservation in place until settlement. See the [transactional outbox](../../docs/transactional-outbox.md).

## PostgreSQL schema

Liquibase applies the schema migrations at startup. Hibernate validates the resulting schema. [Changelog](../src/main/resources/db/changelog/db.changelog-master.yaml)

| Table | Contents and constraints |
| --- | --- |
| `processed_events` | Successfully processed approval IDs, keyed by UUID, with processing timestamps. |
| `outbox` | One outgoing execution record per new fill, with event UUID as primary key and order UUID as Kafka key. |
| `latest_market_prices` | One price per asset, with the source timestamp stored as decimal Unix epoch seconds at nanosecond precision. Updates use an atomic upsert guarded by the source timestamp. |
| `approved_orders` | One local record per order ID, with user, portfolio, asset, quantity, side, type, local state, timestamps, and version. |
| `trades` | Trade UUID, order foreign key, execution quantity and price, timestamps, and version. The unique constraint on `order_id` enforces one trade per order. |

Prices and quantities use PostgreSQL `NUMERIC` values. The trade requires a positive price, and both order and execution quantities must be positive whole numbers. The API and execution event derive identity and order details by joining the trade to its approved order. [Trade response fields](rest-api.md#trade-response)
