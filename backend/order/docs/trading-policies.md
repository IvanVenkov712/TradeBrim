# Order trading policies

The implemented trading flow is for `MARKET` orders filled in full. HTTP creation accepts `BUY` and `SELL`, requires a positive integer quantity, and stores the asset and portfolio supplied by the trader. The HTTP enum also accepts `LIMIT` and `STOP`. Portfolio rejects unsupported types with `UNSUPPORTED_ORDER_TYPE` after checking portfolio ownership. Partial fills and cancellation have no implemented order transitions. [REST creation contract](rest-api.md#create-an-order)

## Order lifecycle

| Action | Required current state | Result |
| --- | --- | --- |
| Create order over HTTP | New order | Store `PENDING_APPROVAL` and submit `OrderCreatedEvent`. |
| Apply Portfolio approval | `PENDING_APPROVAL` | Move to `PENDING_EXECUTION`. |
| Apply Portfolio rejection | `PENDING_APPROVAL` | Move to `REJECTED` and store the rejection reason. |
| Apply full execution | `PENDING_EXECUTION` | Record the execution and move to `EXECUTED`. |

`REJECTED` and `EXECUTED` are terminal. `EXECUTED` means Order Service has recorded the reported fill. Portfolio settlement has its own processing and may still be pending. See the [Kafka event contract](kafka-events.md) for the corresponding payloads.

Portfolio can report `PORTFOLIO_NOT_FOUND`, `UNSUPPORTED_ORDER_TYPE`, `UNKNOWN_MARKET_PRICE`, `INSUFFICIENT_CASH`, or `INSUFFICIENT_POSITION`. PostgreSQL stores the rejection reason and execution details, while HTTP responses expose the order state and core order fields. [REST response fields](rest-api.md#create-an-order)

## Repeated and conflicting events

The listener first decodes and validates the message. An already processed `eventId` skips the business checks against stored data and any further updates. The table describes what happens for a new ID, including events that report the same business outcome.

| Event | Safe repeat under a new ID | Conflicts and invalid transitions |
| --- | --- | --- |
| Approval | An order already in `PENDING_EXECUTION` or `EXECUTED` accepts a matching approval without changing state. | The order ID selects the stored order. Trader, portfolio, asset, side, quantity, and type must match. The payload's `state` field does not drive the transition. Approval of a rejected order fails. |
| Rejection | An order already in `REJECTED` accepts the same reason without changing state. | A different reason conflicts. Rejection after approval or execution fails. |
| Execution | An order already in `EXECUTED` accepts the recorded trade ID, order, quantity, and numerically equal price. For example, `12.5` and `12.50` compare equal. | A different trade ID for an executed order, a trade ID recorded against another order, or changed execution data conflicts. Execution before approval or after rejection fails. |

An execution must refer to the stored trader, portfolio, asset, and side. Both `orderQuantity` and `executionQuantity` must equal the stored order quantity. The price must be positive. Order Service stores the reported price from Order Execution Service. A missing order or another processing error rolls back the new event ID along with any database changes. [Transactions and concurrency](architecture.md#incoming-events)
