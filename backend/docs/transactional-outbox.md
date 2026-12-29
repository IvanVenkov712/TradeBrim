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

1. Locate the producing transaction. In its database, query by order UUID for lifecycle events or portfolio UUID for shortfalls. Match the payload order ID when a portfolio has multiple alerts.

   ```sql
   SELECT id, aggregatetype, aggregateid, type, created_at
   FROM public.outbox
   WHERE aggregateid = '<uuid>'
   ORDER BY created_at;
   ```

2. Check [Compose startup and connector status](../../docs/deployment.md#trading-event-delivery). Inspect service logs for rollback, Connect task traces for errors and PostgreSQL replication slots for lag. A stored row alone cannot establish Kafka delivery.
3. Compare the original event ID with the Kafka record, consumer offsets, processed IDs and [dead-letter records](kafka-events.md#delivery-and-recovery). Restore the failed component and preserve offsets and slots. Replaying a retained row can repeat delivery. Follow [recovery rules](system-rules.md#idempotency-and-recovery) before intervening in business state.

## Remaining work

- **Duplicate delivery.** A restart or fresh snapshot can replay events. Preserve the original ID and key. Consumers still need idempotency and [per-order sequencing](../../docs/order-event-ordering.md).
- **Storage.** Rows accumulate indefinitely. An inactive slot can also retain WAL. Monitor both. Safe cleanup requires a retention policy and proof that the relay has advanced beyond the selected committed rows.
- **Settlement.** Dead-lettered inputs, missing prices and cross-service reconciliation require separate recovery. The shortfall topic currently has no backend subscriber.
- **Verification.** Service integration suites inspect database output. For an end-to-end check, pause a connector, commit an operation, resume it and compare the Kafka key, type header, event ID and JSON with the stored row. Repeat across restart and confirm that replay causes no second business change.
