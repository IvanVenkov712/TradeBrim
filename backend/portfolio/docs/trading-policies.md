# Trading and settlement policies

The selected scope is market BUY and SELL orders, whole asset units, USD, and a single full fill per approved order. Positions are long-only and order approval requires available resources. Cash and prices use `BigDecimal`. Quantities use `BigInteger`.

## Balances and reservations

A reservation earmarks resources for an order while total cash and total position quantity stay the same until settlement.

```text
availableCash     = cash - reservedCash
availableQuantity = quantity - reservedQuantity
```

Reserved cash must be non-negative. Each position must have a non-negative quantity, with reserved quantity between zero and the total quantity. A portfolio with 10 shares and 3 reserved for a pending sell has 7 shares available to sell. Each order can reserve resources once, and successful settlement releases the recorded reservation once.

## Order approval

Validate order data, confirm portfolio ownership, and check available resources before approving a market order.

| Side | Selected policy |
| --- | --- |
| BUY | Require a positive stored market price and enough available cash to cover the estimated cost plus the reservation buffer. Reserve that amount. |
| SELL | Require enough available units of the requested asset to cover the full order quantity. |

The BUY estimate is the latest stored price multiplied by the order quantity. The reservation is `estimatedCost × (1 + app.order-rules.reservation-buffer)`. The default buffer is `0.05`, so a $100 estimate requires and reserves $105. The service uses the latest price by event timestamp and checks positivity at approval. It currently has no price-age cutoff.

The following rejections leave existing reservations intact.

| Reason | Condition |
| --- | --- |
| `PORTFOLIO_NOT_FOUND` | The portfolio is missing or belongs to a different user. |
| `UNSUPPORTED_ORDER_TYPE` | The order type is outside the supported market order scope. |
| `UNKNOWN_MARKET_PRICE` | The BUY has no positive stored price. |
| `INSUFFICIENT_CASH` | Available cash is below the required BUY reservation. |
| `INSUFFICIENT_POSITION` | Available units are below the requested SELL quantity. |

## Settlement

Use the actual execution price and quantity for settlement. Validate the execution against the approved order, including its user, portfolio, asset, side, and original quantity. The execution quantity must equal the approved order quantity. A smaller or larger quantity fails validation. Settle the trade and release its reservation in one database transaction.

| Side | Cash change | Position change |
| --- | --- | --- |
| BUY | Debit execution price × executed quantity. | Add the executed quantity, creating the position if needed. |
| SELL | Credit execution price × executed quantity. | Subtract the executed quantity while preserving units reserved for other orders. |

An executed BUY may leave a negative cash balance if its actual cost exceeds the portfolio's total cash. Portfolio settles the valid execution and blocks new BUY approvals while cash is negative. SELL orders may still reserve and sell available owned units.

After a BUY settlement commits with a negative cash balance, Portfolio logs the shortfall and publishes `PortfolioCashShortfallDetectedEvent` to `portfolio-events`, keyed by portfolio ID. The event includes `eventId`, `portfolioId`, `orderId`, `tradeId`, the resulting `cashBalance`, its absolute value as `shortfallAmount`, and `currency` (`USD`). A process crash or Kafka send failure after commit can leave a settled BUY without a corresponding event until an outbox is in place.

## Processing failures and deferred work

Under the current order lifecycle, every created and approved order is expected to execute successfully as a single full fill. Its reservation stays in place until settlement succeeds.

Invalid executions and database failures surface as processing errors and roll back settlement. Reconciliation is pending. A future `OrderCancelledEvent` could let Portfolio release the reservation for a canceled order.

See [transactions and idempotency](architecture.md#transactions-and-idempotency) for duplicate handling and the database/Kafka publication boundary.
