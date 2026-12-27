# Trade REST API

Both endpoints require `Authorization: Bearer <token>` and the `TRADER` role. The service verifies the RS256 signature using the configured RSA public key, checks issuer `tradebrim-auth-service`, audience `tradebrim-api`, and token timestamps, and requires a UUID subject. The `role` claim supplies the role. The subject identifies the trader and scopes every lookup and total count.

## Get a trade

`GET /trades/{tradeId}` returns `200 OK` with the trade object. An unknown trade ID or a trade owned by another user returns `404 Not Found`. A malformed path UUID returns `400 Bad Request`.

## List trades

`GET /trades` returns `200 OK` with a page of matching trades. All filters are optional and combined with AND. An empty result has an empty `content` array.

| Query parameter | Type and behavior |
| --- | --- |
| `tradeId`, `orderId`, `portfolioId` | Exact UUID match |
| `asset` | Case-insensitive substring match using SQL LIKE semantics, including `%` and `_` wildcards |
| `side` | `BUY` or `SELL` |
| `type` | `MARKET`, `LIMIT`, or `STOP`. MVP trades are `MARKET`. |
| `state` | State of the local approved order. Accepts `PENDING_APPROVAL`, `REJECTED`, `CANCELED`, `PENDING_EXECUTION`, or `EXECUTED`. Trades recorded by Execution have state `EXECUTED`. |
| `minPrice`, `maxPrice` | Inclusive decimal bounds on execution price |
| `minQuantity`, `maxQuantity` | Inclusive integer bounds on execution quantity |
| `createdAfter`, `createdBefore` | Inclusive bounds on the trade's creation time, as ISO-8601 instants |
| `updatedAfter`, `updatedBefore` | Inclusive bounds on the trade's update time, as ISO-8601 instants |
| `page`, `size` | Zero-based page number and page size. Defaults are `0` and `20`. |
| `sort` | Trade entity property and optional direction, for example `sort=executionPrice,desc`. Repeat the parameter to sort by multiple properties. |

Default sorting is `createdAt DESC, id ASC`. With explicit sorting, the controller appends `id ASC` unless the request already sorts by `id`. Use `id` to sort on the trade UUID exposed as `tradeId` in the response. The page response uses Spring Data's direct page serialization. It includes `content`, `number`, `size`, `totalElements`, and `totalPages`. [Spring Data web support](https://docs.spring.io/spring-data/commons/reference/repositories/core-extensions-web.html)

```http
GET /trades?asset=acme&side=BUY&minPrice=10&page=0&size=20&sort=executionPrice,desc
Authorization: Bearer <token>
```

## Trade response

```json
{
  "tradeId": "55555555-5555-4555-8555-555555555555",
  "orderId": "22222222-2222-4222-8222-222222222222",
  "userId": "33333333-3333-4333-8333-333333333333",
  "portfolioId": "44444444-4444-4444-8444-444444444444",
  "asset": "ACME",
  "side": "BUY",
  "orderQuantity": 7,
  "executionQuantity": 7,
  "executionPrice": 12.50
}
```

The quantities are whole shares and `executionPrice` is the recorded price per share. Order type, local order state, and timestamps are available for filtering without being returned in the trade object.

## Errors

| Status | When |
| --- | --- |
| `400 Bad Request` | Malformed path UUID, an invalid typed filter, an unknown sort property, or a resolved page offset above `2147483647`. |
| `401 Unauthorized` | Missing or invalid bearer token. |
| `403 Forbidden` | Valid token without the `TRADER` role. |
| `404 Not Found` | Trade lookup for an unknown or foreign trade ID. |
