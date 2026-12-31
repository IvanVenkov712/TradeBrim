# Trading rules

The supported path is a MARKET BUY or SELL of a positive whole number of units. Cash is in USD. Use decimal prices and amounts. One approval permits one trade for the entire order. Preserve order ID, trader, portfolio, asset, side, type and quantity through approval. A fill must identify that same order, trader, portfolio, asset and side, with both quantities equal to the original quantity and a positive execution price. See the [event examples](kafka-events.md#payloads).

| Stage | Rule and observable outcome |
| --- | --- |
| [Creation](../order/docs/rest-api.md#create-an-order) | HTTP success means the order exists. LIMIT and STOP can pass HTTP validation and still be rejected by Portfolio after the ownership check. |
| [Decision](../portfolio/docs/trading-policies.md#order-approval) | BUY reserves buffered cash. SELL reserves owned units, so short selling is excluded. Approval is conveyed by the event type even when the snapshot still says PENDING_APPROVAL. Rejection ends the order. |
| [Execution](../execution/docs/trading-policies.md) | Execution sets the trade ID and fill price. A price update alone cannot trigger a fill. |
| [Recording](../order/docs/trading-policies.md#order-lifecycle) | Order owns the public state. It accepts a fill only after approval. EXECUTED and REJECTED are terminal. |
| [Settlement](../portfolio/docs/trading-policies.md#settlement) | Portfolio applies the actual fill and releases the reservation together. Order and Portfolio consume the fill independently. EXECUTED can precede settlement. |

## Market prices

Use the exact same asset identifier and case in orders and [price updates](kafka-events.md#market-data). Portfolio and Execution independently store the first valid price per asset and replace it only on a strictly newer timestamp from the published event, with nanosecond precision. The [CSV replay clock](../market_data/README.md#csv-replay-clock) shifts recorded times by default. For updates at T2, T1, T2 where T1 precedes T2, the first T2 wins even if the last price differs. Both services require positive prices and impose no age limit.

The price and order topics have independent delivery. Each service uses its own latest stored price at lookup time.

| Local price unavailable | Outcome |
| --- | --- |
| Portfolio BUY | Reject with UNKNOWN_MARKET_PRICE. A later quote cannot reopen the rejected order. |
| Portfolio SELL | Approval depends on available units. Execution still needs a price. |
| Execution BUY or SELL | Roll back approval processing and retry. A price arriving before a retry can allow execution. After [dead-letter recovery](kafka-events.md#delivery-and-recovery), a quote alone cannot release the reservation or replay the approval. |

For example, buying two units at an estimated $50 with the default 5% buffer reserves $105. A fill at $54 costs $108. Settlement releases $105 and debits $108. With $106 starting cash and no other activity the resulting balance is -$2, triggering the [cash shortfall notification](kafka-events.md#portfolio-events).
