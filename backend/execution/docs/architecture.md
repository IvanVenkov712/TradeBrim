# Architecture

Execution has two Kafka inputs and a read-only HTTP API. The market data listener updates a local price cache. The order listener processes approvals, using that cache and a separate database transaction for each approval. The API reads committed trades from PostgreSQL.

## Approval transaction

1. The Kafka listener validates the deserialized approval and its nested order.
2. `OrderExecutionEventService` opens a transaction and attempts to insert the event ID into `processed_events` with `ON CONFLICT DO NOTHING`. An existing ID ends processing for that delivery.
3. `OrderExecutionService` attempts a conflict-safe insert into `approved_orders` with local state `PENDING_EXECUTION`. It checks that the type is `MARKET` and takes a pessimistic write lock on the order row.
4. For a new order, it reads the latest usable price, saves one full trade, changes the local order state to `EXECUTED`, and submits an asynchronous `OrderExecutedEvent` send with a new event ID. For an existing order, it checks that the execution details match and that the local state is `EXECUTED`.
5. Commit makes the event registration and any order and trade changes visible together. An exception propagated during processing rolls them back, including an immediate exception from the Kafka publisher.

The publisher logs failures reported by the send future. The database transaction does not wait for that future, so a failed asynchronous send can leave a committed trade without its execution event. A successful send can also be visible before the database transaction commits. Duplicate approvals do not publish a second execution event. [MVP limitations](../README.md#documented-mvp-limitations)

## PostgreSQL schema

Liquibase applies the schema migrations at startup. Hibernate validates the resulting schema. [Changelog](../src/main/resources/db/changelog/db.changelog-master.yaml)

| Table | Contents and constraints |
| --- | --- |
| `processed_events` | Successfully processed approval IDs, keyed by UUID, with processing timestamps. |
| `latest_market_prices` | One price per asset, with the source timestamp stored as decimal Unix epoch seconds at nanosecond precision. Updates use an atomic upsert guarded by the source timestamp. |
| `approved_orders` | One local record per order ID, with user, portfolio, asset, quantity, side, type, local state, timestamps, and version. |
| `trades` | Trade UUID, order foreign key, execution quantity and price, timestamps, and version. The unique constraint on `order_id` enforces one trade per order. |

Prices and quantities use PostgreSQL `NUMERIC` values. The trade requires a positive price, and both order and execution quantities must be positive whole numbers. The API and execution event derive identity and order details by joining the trade to its approved order. [Trade response fields](rest-api.md#trade-response)
