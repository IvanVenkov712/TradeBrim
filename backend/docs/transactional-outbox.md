# Transactional outbox

Order, Portfolio and Execution persist trading events in their own PostgreSQL databases. Each service runs its Liquibase migration on startup. Its `OutboxEventPublisher` requires an existing transaction (`Propagation.MANDATORY`), converts the event to a JSON tree and saves one row through `OutboxRepository`. Serialization or insert failure rolls back the business change. Debezium reads committed changes through logical replication and writes to Kafka.

## Resolved producer failures

| Service and transaction | Outgoing event | Failure addressed |
| --- | --- | --- |
| [Order creation](../order/docs/architecture.md) | `OrderCreatedEvent` | A process crash after commit used to leave a pending order with no durable event. The original row survives a matching HTTP retry. |
| [Portfolio decision](../portfolio/docs/architecture.md) | `OrderApprovedEvent` or `OrderRejectedEvent` | Execution cannot act on a rolled-back reservation through this path. A committed decision survives a broker outage even when the input is deduplicated. |
| [Execution fill](../execution/docs/architecture.md) | `OrderExecutedEvent` | A committed trade retains its settlement instruction. Rolling back the fill also removes the outgoing event. |
| [Portfolio settlement](../portfolio/docs/trading-policies.md) | `PortfolioCashShortfallDetectedEvent` | A crash between negative-cash settlement and a post-commit callback can no longer discard the alert. |

The guarantee covers local persistence. PostgreSQL commit can precede Kafka delivery and downstream settlement by an arbitrary interval. Market prices and dead-letter forwarding use separate paths.

## From row to record

Each [connector](../../debezium/connectors) captures only `public.outbox` in its own database. For example, `order` uses `tradebrim_order`, publication `order_outbox_pub` and slot `order_outbox_slot`. Portfolio and Execution follow the same naming convention. An initial snapshot can include pre-existing rows. Subsequent changes come from the write-ahead log (WAL).

| Column | Meaning |
| --- | --- |
| `id` | Event UUID, also present as `eventId` in the payload. Preserve it on replay. |
| `aggregatetype` | Destination topic, either `orders` or `portfolio-events`. |
| `aggregateid` | String record key. Use the order UUID for lifecycle events and the portfolio UUID for alerts. |
| `type` | Event alias routed to the `__TypeId__` header. |
| `payload` | JSONB expanded into the [Kafka JSON value](kafka-events.md) with schemas disabled. |
| `created_at` | Row creation time. Delivery progress belongs to the connector. |

## Stalled orders and recovery

| Symptom | First checks |
| --- | --- |
| `PENDING_APPROVAL` | Find the creation row in Order and the decision row in Portfolio. Check the `order` connector and Portfolio consumer for missing decisions. For a stored decision, check the `portfolio` connector and Order consumer. |
| `PENDING_EXECUTION` | Follow the approval to Execution. Check its local price and dead-letter topic if the fill is missing. For a committed fill, check the `execution` connector and Order consumer. |
| `EXECUTED` with a reservation | Check Portfolio settlement by trade ID. Order and Portfolio consume the fill independently. Portfolio emits a shortfall only when a BUY leaves negative cash. |

A retry with the same HTTP idempotency key returns the existing order. It creates no replacement event. A healthy connector can still have lag, and rows remain after delivery.

1. Locate the producing transaction. In its database, query by order UUID for lifecycle events or portfolio UUID for shortfalls. Match the payload order ID when a portfolio has multiple alerts.

   ```sql
   SELECT id, aggregatetype, aggregateid, type, created_at
   FROM public.outbox
   WHERE aggregateid = '<uuid>'
   ORDER BY created_at;
   ```

2. Check [Compose startup and connector status](../../docs/deployment.md#trading-event-delivery). Inspect service logs for rollback, Connect task traces for errors and PostgreSQL replication slots for lag. A stored row alone cannot establish Kafka delivery.
3. Compare the original event ID with the Kafka record, consumer offsets, processed IDs and [dead-letter records](kafka-events.md#delivery-and-recovery). Restore the failed component and preserve offsets and slots. Replaying a retained row can repeat delivery. Follow [recovery rules](system-rules.md#idempotency-and-recovery) before intervening in business state.

## Local verification

Use an isolated [Compose stack](../../docs/deployment.md#trading-event-delivery). Check that `postgres-init`, `outbox-ready` and `debezium-init` exited with code 0 and that each connector and its task reports `RUNNING`. Prices and elapsed times vary with the feed.

Use a dedicated trader and a fresh portfolio with enough cash for the reservation. Wait for a quote available to both Portfolio and Execution. The example used USD 100,000. Pause the Execution **connector** at `http://localhost:8083` with `PUT /connectors/execution/pause`, wait for its task to reach `PAUSED`, then submit a market BUY for one AAPL share. Keep the Execution application running. Resume the connector with `PUT /connectors/execution/resume` after inspecting the trade and outbox. Verify that the task returns to `RUNNING`, then check Order and Portfolio independently.

Recorded example from an earlier Compose run with existing volumes and an AAPL execution price of USD 349.4599914550781.

| Observation | Order state | Cash (USD) | Reserved (USD) | AAPL units | Trades |
| --- | --- | ---: | ---: | ---: | ---: |
| Paused, 10 seconds after submission | `PENDING_EXECUTION` | 100,000.00 | 366.93 | No position | 1 |
| 12 seconds after resume | `EXECUTED` | 99,650.54 | 0 | 1 | 1 |
| Five seconds later | `EXECUTED` | 99,650.54 | 0 | 1 | 1 |

Amounts are rounded for display. The paused database contained one execution row in `outbox`. After resume, the Kafka record on `orders` used order ID `3b0acad1-2744-4a01-b1c8-267aad30304b` as key and `__TypeId__=order-executed`. Its JSON matched the stored payload, including event ID `a3320549-ed50-4593-9542-f14343748d7c` and execution price `349.4599914550781`. The observed result was one cash debit and one position update.

## Remaining work

- **Duplicate delivery.** A restart or fresh snapshot can replay events. Preserve the original ID and key. Consumers still need idempotency and [per-order sequencing](../../docs/order-event-ordering.md).
- **Storage.** Rows accumulate indefinitely. An inactive slot can also retain WAL. Monitor both. Safe cleanup requires a retention policy and proof that the relay has advanced beyond the selected committed rows.
- **Settlement.** Dead-lettered inputs, missing prices and cross-service reconciliation require separate recovery. [Realtime](../realtime/README.md#event-routing) forwards shortfall alerts to the trader. Settlement commits before notification.
- **Verification.** Repeat with a worker crash and deliberate duplicate replay. Check that the same event ID produces no second business change.
