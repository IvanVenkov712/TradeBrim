# Portfolio Service

The Portfolio Service manages portfolio balances and order reservations. It checks whether a portfolio can cover a new order, reserves the required resources, and reflects executed orders in the portfolio. It also maintains a local cache of asset market prices.

## Balances and reservations

Available resources are the portion of a portfolio's cash and asset holdings that are free to cover new orders. A reservation sets aside the resources needed for a specific order. For example, a buy order can reserve cash, while a sell order can reserve units of the asset being sold. Reserved resources are excluded from availability checks for other orders.

## Intended event handling

### `OrderCreated`

1. Determine the resources required by the order and compare them with the portfolio's available balances.
2. If the portfolio can cover the order, reserve those resources for that order and publish `OrderApproved`.
3. If the portfolio cannot cover the order, publish `OrderRejected` and leave the available balances and existing reservations as they were.

### `OrderExecuted`

Apply the executed trade to the portfolio and release the reservation associated with the order. A buy decreases the cash balance and increases the asset holding. A sell decreases the asset holding and increases the cash balance.

If the portfolio has insufficient resources to apply the execution, publish an event reporting the shortfall. The event name is still to be decided.

### `PricesUpdated`

Update the service's local market price cache with the newest prices for the assets reported in the event. Add an entry for an asset the first time its price is received and refresh its entry when a newer price arrives.
