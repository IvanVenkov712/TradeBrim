# Known risks

## Stale order state after acquiring a write lock

The risk arises when a caller loads an order into its JPA persistence context before calling a state transition method in the same context. `findByIdForUpdate` acquires a `PESSIMISTIC_WRITE` lock on the database row, but an already managed `Order` can retain its earlier state. If it still holds `PENDING_APPROVAL` after another transaction commits approval, `rejectOrder` can overwrite `PENDING_EXECUTION` with `REJECTED`.

In the current Kafka rejection flow, the service records the event ID and then loads the order for the first time through `findByIdForUpdate`. If approval commits before the rejection acquires the lock, the rejection reads `PENDING_EXECUTION` and the domain rejects the transition.

When adding a caller, use the locking query for the first load in the transaction. If the order is already managed, ensure it is refreshed under the write lock before evaluating the transition.

[`OrderStateTransitionIT`](../src/test/java/com/tradebrim/order/integration/OrderStateTransitionIT.java) exercises the scenario where the caller has already loaded the order.
