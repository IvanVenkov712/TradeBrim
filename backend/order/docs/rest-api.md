# Order REST API

Examples call Order Service directly at `http://localhost:8080`. See [Local development](local-development.md) for startup instructions. The shell examples use `ORDER_TOKEN` for the caller's JWT.

## Authentication

Apply the [shared trader authentication rules](../../docs/system-rules.md#identity-and-access). Order uses the subject for creation, lookup and search. A malformed UUID subject returns 401.

## Create an order

`POST /api/orders/create` requires `Content-Type: application/json` and an `Idempotency-Key` header containing a UUID. Set `ORDER_KEY` to a new UUID for each new order and reuse that value when retrying the same order.

| Required field | Value |
| --- | --- |
| `portfolioId` | Portfolio UUID. Portfolio Service makes the approval decision after creation. |
| `quantity` | Positive integer JSON number. |
| `asset` | String of 1–255 characters containing at least one non-whitespace character. |
| `side` | `BUY` or `SELL`. |
| `type` | Use `MARKET` for the implemented trading flow. The HTTP binding also accepts `LIMIT` and `STOP` enum values, whose execution rules are planned. |

```bash
curl -i 'http://localhost:8080/api/orders/create' \
  -H "Authorization: Bearer $ORDER_TOKEN" \
  -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $ORDER_KEY" \
  -d '{
    "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
    "quantity": 2,
    "asset": "AAPL",
    "side": "BUY",
    "type": "MARKET"
  }'
```

Replace the example portfolio UUID with a portfolio you can use if you want to exercise approval. A successful first request returns HTTP `200 OK` with the stored order in `PENDING_APPROVAL`.

```json
{
  "id": "b146d338-0276-4442-93a7-b94ca638cae8",
  "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
  "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
  "quantity": 2,
  "asset": "AAPL",
  "side": "BUY",
  "type": "MARKET",
  "state": "PENDING_APPROVAL",
  "rejectionReason": null,
  "createdAt": "2026-01-15T10:00:00Z",
  "updatedAt": "2026-01-15T10:00:00Z"
}
```

A rejected order includes the recorded `rejectionReason` when available. See [order transitions and rejection reasons](trading-policies.md).

A successful creation confirms that PostgreSQL committed the order and its `OrderCreatedEvent` outbox row. The order can remain pending while Debezium catches up. Reuse the same idempotency key after a lost response. [Delivery and recovery](known-risks.md#order-creation-delivery)

### Retry and conflict

Run the same command again with the same trader, header, and field values. It returns HTTP `200` with the same order ID and the order's current state. Only the initial insert triggers an `OrderCreatedEvent` submission.

Change `quantity` from `2` to `3` while keeping the trader and header unchanged. The service returns HTTP `409 Conflict` with the text `Conflicting orders for the same operation`. The same key can be used independently by a different trader.

## Get an order by ID

`GET /api/orders/{orderId}` takes the order UUID from the path. Set `ORDER_ID` to the `id` from a create or search response.

```bash
curl -i "http://localhost:8080/api/orders/$ORDER_ID" \
  -H "Authorization: Bearer $ORDER_TOKEN"
```

An order belonging to the authenticated trader returns HTTP `200 OK` with its current state and the same JSON fields as the create response. A missing order and an order belonging to another trader produce the same HTTP `404 Not Found` response with the text `Order was not found`. A path value that cannot be parsed as a UUID returns HTTP `400 Bad Request`.

## Search orders

`GET /api/orders` returns HTTP `200` and a Spring Data page. The `content` array contains order objects with the same fields as the create response. The current page response includes `number`, `size`, `totalElements`, and `totalPages` at the top level. The search applies all supplied filters together and is always scoped to the trader's UUID. Searching by `orderId` returns an empty `content` array if the order is absent or belongs to another trader.

| Optional filter | Value and behavior |
| --- | --- |
| `orderId` | UUID. Matches the exact order ID. |
| `minQuantity`, `maxQuantity` | Inclusive integer bounds. |
| `asset` | Case-insensitive substring match. The underlying SQL `LIKE` also interprets `%` and `_` as wildcards. |
| `side` | `BUY` or `SELL`. |
| `type` | `MARKET`, `LIMIT`, or `STOP`. Matches the stored type. |
| `state` | `PENDING_APPROVAL`, `PENDING_EXECUTION`, `REJECTED`, `EXECUTED`, or `CANCELED`. The last is an enum value reserved for the planned cancellation flow. |
| `createdAfter`, `createdBefore` | Inclusive creation-time bounds. Use ISO 8601 instants such as `2026-01-15T10:00:00Z`. |
| `updatedAfter`, `updatedBefore` | Inclusive update-time bounds in the same format. |

Page numbers are zero-based and default to `page=0` with `size=20`. The maximum supported offset (`page × size`) is 2,147,483,647.

By default, orders are sorted by `createdAt` descending, then by `id` ascending. Use `sort=field,asc` or `sort=field,desc` with an order property such as `createdAt`, `updatedAt`, `quantity`, or `id`. Repeat `sort` to specify multiple criteria in order of precedence. The service appends `sort=id,asc` as a final tie-breaker unless you already specify `id` in either direction. See [Spring Data web support](https://docs.spring.io/spring-data/commons/reference/repositories/core-extensions-web.html) for paging and sorting syntax.

```bash
curl -i -G 'http://localhost:8080/api/orders' \
  -H "Authorization: Bearer $ORDER_TOKEN" \
  --data-urlencode 'asset=aapl' \
  --data-urlencode 'type=MARKET' \
  --data-urlencode 'page=0' \
  --data-urlencode 'size=10' \
  --data-urlencode 'sort=createdAt,desc' \
  --data-urlencode 'sort=id,asc'
```

## Error responses

| Status | Typical cause |
| --- | --- |
| `400 Bad Request` | Missing or malformed idempotency key, invalid create body, invalid path UUID, invalid filter value or sort property, or a page offset above 2,147,483,647. |
| `401 Unauthorized` | Missing or invalid bearer token, including a token with a missing or invalid UUID in `sub`. |
| `403 Forbidden` | Valid token without the required `TRADER` role. |
| `404 Not Found` | Lookup by ID found no order belonging to the authenticated trader. |
| `409 Conflict` | The same trader reused a key with different order fields. |
