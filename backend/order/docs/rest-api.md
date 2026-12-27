# Order REST API

Examples call Order Service directly at `http://localhost:8080`. See [Local development](local-development.md) for startup instructions. The shell examples use `ORDER_TOKEN` for the caller's JWT.

## Authentication

All order endpoints require `Authorization: Bearer <token>` and the `TRADER` role. The service verifies the RS256 signature against its configured public key and checks the token's time claims, issuer `tradebrim-auth-service`, and audience `tradebrim-api`. The token must contain `TRADER` in its `role` claim. The `sub` claim must contain the trader's UUID in standard hyphenated form. The service uses this UUID as the user ID for creation, lookup, and search. A missing `sub` or a `sub` with an invalid UUID causes HTTP `401 Unauthorized` during authentication.

## Create an order

`POST /orders/create` requires `Content-Type: application/json` and an `Idempotency-Key` header containing a UUID. Generate a new key for each new order intent and reuse it for retries of that intent.

| Required field | Value |
| --- | --- |
| `portfolioId` | Portfolio UUID. Portfolio Service makes the approval decision after creation. |
| `quantity` | Positive integer JSON number. |
| `asset` | String of 1–64 characters. |
| `side` | `BUY` or `SELL`. |
| `type` | Use `MARKET` for the implemented trading flow. The HTTP binding also accepts `LIMIT` and `STOP` enum values, whose execution rules are planned. |

```bash
curl -i 'http://localhost:8080/orders/create' \
  -H "Authorization: Bearer $ORDER_TOKEN" \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 6fe6fc80-a8c0-491b-94df-83be3c29192f' \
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
  "createdAt": "2026-01-15T10:00:00Z",
  "updatedAt": "2026-01-15T10:00:00Z"
}
```

Creation submits `OrderCreatedEvent` asynchronously. The HTTP response confirms persistence of the order. Kafka delivery is tracked separately. [Known publishing risk](known-risks.md#lost-order-creation-event-after-a-kafka-send-failure)

### Retry and conflict

Run the same command again with the same trader, header, and field values. It returns HTTP `200` with the same order ID and the order's current state. Only the initial insert triggers an `OrderCreatedEvent` submission.

Change `quantity` from `2` to `3` while keeping the trader and header unchanged. The service returns HTTP `409 Conflict` with the text `Conflicting orders for the same operation`. The same key can be used independently by a different trader.

## Get an order by ID

`GET /orders/{orderId}` takes the order UUID from the path. Use the `id` from a create or search response.

```bash
curl -i 'http://localhost:8080/orders/b146d338-0276-4442-93a7-b94ca638cae8' \
  -H "Authorization: Bearer $ORDER_TOKEN"
```

An order belonging to the authenticated trader returns HTTP `200 OK` with its current state and the same JSON fields as the create response. A missing order and an order belonging to another trader produce the same HTTP `404 Not Found` response with the text `Order was not found`. A path value that cannot be parsed as a UUID returns HTTP `400 Bad Request`.

## Search orders

`GET /orders` returns HTTP `200` and a Spring Data page. The `content` array contains order objects with the same fields as the create response. The current page response includes `number`, `size`, `totalElements`, and `totalPages` at the top level. The search applies all supplied filters together and is always scoped to the trader's UUID. Searching by `orderId` returns an empty `content` array if the order is absent or belongs to another trader.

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

The default is `page=0`, `size=20`, and `sort=createdAt,desc`. Page numbers are zero-based. Use `sort=field,asc` or `sort=field,desc` with an order property such as `createdAt`, `updatedAt`, `quantity`, or `id`. Repeat `sort` to specify tie-breakers. See [Spring Data web support](https://docs.spring.io/spring-data/commons/reference/repositories/core-extensions-web.html) for paging and sorting syntax.

```bash
curl -i -G 'http://localhost:8080/orders' \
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
| `400 Bad Request` | Missing or malformed idempotency key, invalid create body, invalid path UUID, or an invalid filter value or sort property. |
| `401 Unauthorized` | Missing or invalid bearer token, including a token with a missing or invalid UUID in `sub`. |
| `403 Forbidden` | Valid token without the required `TRADER` role. |
| `404 Not Found` | Lookup by ID found no order belonging to the authenticated trader. |
| `409 Conflict` | The same trader reused a key with different order fields. |
