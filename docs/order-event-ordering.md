# Order Event Ordering in TradeBrim

## Failure scenario after a skipped approval

1. Portfolio commits the reservation and an `OrderApprovedEvent` outbox row together. Its Debezium connector relays the approval to `orders`.
2. Execution consumes the approval and commits the trade and an `OrderExecutedEvent` row. Its connector relays the fill.
3. Order Management Service processes `OrderExecuted` before applying `OrderApproved`.
4. The order is still in `PENDING_APPROVAL`. Processing throws an exception because the transition to `EXECUTED` is invalid.
5. An operator replays the failed approval after the fill has also failed. Recover the approval first, then retry the fill with its original event ID.

This scenario can leave an already executed order in an incorrect state if `OrderExecuted` is skipped and never reprocessed.

## Partitioning and outbox delivery

All order lifecycle events are published to a single topic (`orders`), using `orderId` as the Kafka message key. With consistent key serialization, compatible partitioning strategies, and an unchanged partition assignment for the key, all events for a given order are written to the same partition.

Example:

| Offset | Key | Event |
|---|---|---|
| 100 | order-123 | `OrderCreated` |
| 101 | order-123 | `OrderApproved` |
| 102 | order-123 | `OrderExecuted` |

Execution can only consume an approval that has reached Kafka. Its connector can therefore relay the resulting fill only after the original approval reached the broker. The three [outboxes](../backend/docs/transactional-outbox.md#from-row-to-record) have independent replication slots and offsets. Comparing `created_at` across databases cannot establish Kafka order.

The example shows first delivery. After a connector restart, an earlier event can appear again at a later offset. Business consumers deduplicate by `eventId`. Cash shortfall alerts travel on `portfolio-events` keyed by portfolio UUID and have no ordering guarantee relative to `orders`.

Each microservice uses a separate consumer group. Order Management Service processes events sequentially within each partition and completes the database transaction for `OrderApproved` before processing `OrderExecuted`. Consumer groups progress independently, and different partitions may be processed in parallel.

Under these conditions, the described scenario does not occur during normal operation, even if Execution Service progresses faster than Order Management Service.

## Implementation Requirements

- Use a single topic for order lifecycle events and the same `orderId` key across all producers.
- Use a separate consumer group for each microservice. Order Management Service must handle its event types through the same consumer group and a single sequential processing stream per partition.
- Process records synchronously, without `@Async` or other mechanisms that introduce concurrent processing of records from the same partition.
- Apply state changes and register the processed event within the same database transaction. Do not acknowledge the offset before the database transaction commits successfully. Handle redelivery idempotently.
- A PostgreSQL commit makes the business change and outbox row durable together. Check the connector task and downstream consumer separately when delivery stalls.
- Use blocking retries for transient errors to prevent subsequent events from overtaking a failed event.
- When retries are exhausted, raise an alert and provide a controlled recovery mechanism. Sending a failed event to a dead-letter topic (DLT) and continuing consumption does not, by itself, preserve successful processing order. Strict ordering requires stopping the affected processing stream until the issue is resolved or using another recovery mechanism that respects event dependencies.
- Plan partition count increases carefully, as standard key hashing may route the same key to a different partition afterward.

## Order Management Service Behavior

Preserve the strict state transition model:

```text
PENDING_APPROVAL --OrderApproved--> PENDING_EXECUTION
PENDING_APPROVAL --OrderRejected--> REJECTED
PENDING_EXECUTION --OrderExecuted--> EXECUTED
```

If `OrderExecuted` is received for an order in `PENDING_APPROVAL`, throw an exception indicating an invalid state transition and roll back the transaction. Do not mark the event as successfully processed. Handle duplicate, consistent events idempotently and treat conflicting event data as an error.

A custom event reordering mechanism is unnecessary for the MVP. Instead, avoid undermining Kafka's ordering guarantees through separate event topics, asynchronous processing, non-blocking retries (`@RetryableTopic`), or skipping failed events. Kafka guarantees delivery order within a partition, but does not independently guarantee the order in which business transactions complete successfully.

## References

- [Apache Kafka — Introduction](https://kafka.apache.org/43/getting-started/introduction/)
- [Apache Kafka — Consumer Configuration](https://kafka.apache.org/43/configuration/consumer-configs/)
- [Spring Kafka — Handling Exceptions](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)
- [Spring Kafka — Non-Blocking Retry Pattern](https://docs.spring.io/spring-kafka/reference/retrytopic/how-the-pattern-works.html)

For the implemented topic, consumer groups, retry settings, and dead-letter behavior, see [Kafka contracts and recovery](../backend/docs/kafka-events.md#delivery-and-recovery).
