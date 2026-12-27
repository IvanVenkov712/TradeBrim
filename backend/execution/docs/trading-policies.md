# Trading policies

## Eligibility and fill

Execution processes approvals from Portfolio on the shared order stream. The event type identifies the approval. The payload's `order.state` is required for validation, while the local execution record follows its own `PENDING_EXECUTION` to `EXECUTED` transition. Order Management owns the external lifecycle.

[Shared trading rules](../../docs/trading-rules.md) apply. A recognized unsupported type such as `LIMIT` or `STOP` rolls back the transaction.

## Price selection

See [market prices](../../docs/trading-rules.md#market-prices) for timestamp ordering and eligibility. An absent or non-positive stored price raises `PriceNotFoundException`.

## Repeat approvals

| Incoming approval | Result |
| --- | --- |
| Same successfully processed event ID | Skip execution at event registration. [Event ID reuse risk](known-risks.md#reuse-of-an-event-id-for-a-different-order-approval) |
| New event ID, same executed order and matching execution details | Commit the new event registration and preserve the original trade, including its price. |
| New event ID, same executed order and conflicting execution details on a supported approval | Throw `IdempotencyConflictException` and roll back the registration. |

The comparison uses order ID, user ID, portfolio ID, asset, quantity, side, and type. Execution checks the stored local state separately.
