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
| BUY | Require a positive stored market price and enough available cash to cover estimated cost, calculated as latest price × order quantity. |
| SELL | Require enough available units of the requested asset to cover the full order quantity. |

An ownership mismatch or missing portfolio, unavailable BUY price, or insufficient resources produces an order rejection. Expected rejections leave existing reservations intact. The implementation uses the latest stored price by event timestamp and checks positivity at approval. It currently has no price-age cutoff.

**Current BUY discrepancy.** The code multiplies the full estimate by `app.order-rules.reservation-buffer` and uses the result as the entire reservation and availability threshold. At the default factor of `0.05`, a $100 estimate requires and reserves $5. This allows approvals below the selected full-estimate requirement.

## Settlement

Use the actual execution price and quantity for settlement. Validate the execution against the approved order, including its user, portfolio, asset, side, and original quantity. Settle the trade and release its reservation in one database transaction.

| Side | Cash change | Position change |
| --- | --- | --- |
| BUY | Debit execution price × executed quantity. | Add the executed quantity, creating the position if needed. |
| SELL | Credit execution price × executed quantity. | Subtract the executed quantity while preserving units reserved for other orders. |

An executed BUY may overdraw cash if the execution costs more than the portfolio has available. Apply the valid execution and report the shortfall for reconciliation. Block new BUY approvals while cash is negative. SELL orders may still reserve and sell available owned units.

**Current fill behavior.** The service accepts a single positive execution quantity smaller than the ordered quantity. It releases the entire reservation and marks the order executed, which prevents applying a later fill. The selected policy calls for a full fill.

## Reconciliation and unfinished behavior

Inconsistent executions should be flagged for reconciliation. Current validation and database failures surface as processing errors and roll back settlement. A dedicated reconciliation flow and the cash shortfall event contract are pending. Reservation release for canceled or failed orders is also pending.

See [transactions and idempotency](architecture.md#transactions-and-idempotency) for duplicate handling and the database/Kafka publication boundary.
