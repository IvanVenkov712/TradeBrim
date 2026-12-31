# Backend event catalog

Each event name links to its JSON example. Consumers listed below apply business changes. Other subscribers to the same topic may decode and ignore the record.

## orders

| Event | Producer and trigger | Consumer and effect |
| --- | --- | --- |
| [OrderCreatedEvent](kafka-events.md#ordercreatedevent) | Order inserts a new order for a trader. | Portfolio checks ownership and available resources, then approves or rejects the order. |
| [OrderApprovedEvent](kafka-events.md#orderapprovedevent) | Portfolio reserves cash or units. | Order moves to PENDING_EXECUTION. Execution independently prices and fills the order. The snapshot can still show PENDING_APPROVAL. |
| [OrderRejectedEvent](kafka-events.md#orderrejectedevent) | Portfolio declines the order and includes the submitting user's `userId`. | Order records the rejection reason and moves to REJECTED. |
| [OrderExecutedEvent](kafka-events.md#orderexecutedevent) | Execution records a full fill. | Order records the trade and moves to EXECUTED. Portfolio independently settles the trade and releases the reservation. |

For a single order, follow creation through either rejection or approval and execution. Match records by order UUID. Each step has its own event UUID. See [order transitions](../order/docs/trading-policies.md#order-lifecycle) and [duplicate handling](system-rules.md#idempotency-and-recovery).

## market-data

[Market Data](../market_data/README.md) publishes [PriceUpdatedEvent](kafka-events.md#market-data) for each CSV or live quote. Portfolio uses its local price for BUY reservations and Execution uses its own price for both sides. A quote alone never triggers a fill. See [price ordering and missing prices](trading-rules.md#market-prices).

## portfolio-events

Portfolio writes [PortfolioCashShortfallDetectedEvent](kafka-events.md#portfolio-events) to its outbox in the same transaction that settles a BUY with negative cash. Debezium publishes the alert after commit. The alert identifies the user by `userId`. Correlate the alert with the fill using the order and trade UUIDs. Realtime forwards the alert to the affected user on `/user/queue/portfolio`.

[Realtime](../realtime/README.md#event-routing) also forwards prices from `market-data` to `/topic/prices/{asset}` and all four order events to the trader on `/user/queue/orders`.

## Delivery

For trading events, the producer owns the [outbox row](transactional-outbox.md) and Debezium writes the Kafka record after commit.

See [Kafka contracts](kafka-events.md#orders) for keys and type headers and [delivery and recovery](kafka-events.md#delivery-and-recovery) for consumer groups, retries and dead-letter topics.
