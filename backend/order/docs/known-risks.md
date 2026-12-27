# Known risks

## Lost order creation event after a Kafka send failure

Order creation submits `OrderCreatedEvent` to Kafka asynchronously while the PostgreSQL transaction is open. If the send fails asynchronously, the publisher logs the error and the order can still commit. A retry with the same `Idempotency-Key` returns the existing order without publishing another event. Portfolio can miss the order entirely, leaving it in `PENDING_APPROVAL`.

The [Transactional Outbox](../README.md#outbox-events-planned) is planned for a later phase. It will save the order and its outbox event in the same PostgreSQL transaction. A relay will publish the stored event to Kafka and retry failed deliveries independently of HTTP retries. If delivery is repeated, consumers can deduplicate it using the same `eventId`.

## Stale order state after acquiring a write lock

The risk arises when a caller loads an order into its JPA persistence context before calling a state transition method in the same context. `findByIdForUpdate` acquires a `PESSIMISTIC_WRITE` lock on the database row, and an already managed `Order` can retain its earlier state. `@Version` protects against overwriting a concurrent change when the other writer increments the version. Hibernate increments the version on entity updates, and `transitionState` increments it explicitly.

In the current Kafka rejection flow, the service records the event ID and then loads the order for the first time through `findByIdForUpdate`. If approval commits before the rejection acquires the lock, the rejection reads `PENDING_EXECUTION` and the domain rejects the transition.

When adding a caller, use the locking query for the first load in the transaction. If the order is already managed, ensure it is refreshed under the write lock before evaluating the transition.

[`OrderStateTransitionIT`](../src/test/java/com/tradebrim/order/integration/OrderStateTransitionIT.java) exercises the scenario where the caller has already loaded the order.

## Reuse of an event ID for a different event

The event contract assigns each `eventId` to one immutable event across all producers and event types consumed by this service. Redelivery of that event with the same ID is safe. The listener decodes and validates each delivery. The consumer records only the ID in `processed_events` and skips the checks against stored order and trade data for an already processed ID.

If a producer reuses a processed ID for a different event that passes payload validation, the consumer silently skips it. A legitimate order transition can be missed, or a conflict in the order data, rejection reason, or trade ID can go undetected. This risk depends on a violation of the event identity contract.
