# Trading policies

## Eligibility and fill

Execution processes approvals from Portfolio on the shared order stream. The event type identifies the approval. The payload's `order.state` is required for validation, while the local execution record follows its own `PENDING_EXECUTION` to `EXECUTED` transition. Order Management owns the external lifecycle.

`MARKET` is the only supported type. Both `BUY` and `SELL` fill the full approved quantity as one trade. Quantities must be positive integers, and Kafka deserialization rejects fractional quantities. A recognized unsupported type such as `LIMIT` or `STOP` fails processing and rolls back the local transaction.

## Price selection

The lookup uses the order's asset identifier as received. Use the same identifier and case in market data and order messages. A price update must have a nonblank asset, a strictly positive price, and a source timestamp. For each asset, the first valid price is stored and only a strictly newer source timestamp replaces it. Equal timestamps preserve the price already stored. This comparison uses nanosecond precision.

Execution uses the latest positive price available in the local database when it looks up the asset. Price updates and approvals arrive on separate Kafka topics, so a price published before an approval can still reach Execution afterward. An absent or non-positive stored price raises `PriceNotFoundException`. An old positive price is eligible at any age. Price updates alone never create trades.

## Repeat approvals

| Incoming approval | Result |
| --- | --- |
| Same successfully processed event ID | Skip execution at event registration. [Event ID reuse risk](known-risks.md#reuse-of-an-event-id-for-a-different-order-approval) |
| New event ID, same executed order and matching execution details | Commit the new event registration and preserve the original trade, including its price. |
| New event ID, same executed order and conflicting execution details on a supported approval | Throw `IdempotencyConflictException` and roll back the registration. |

The comparison uses order ID, user ID, portfolio ID, asset, quantity, side, and type. Execution checks the stored local state separately.
