# Backend Kafka events

See the [event catalog](event-catalog.md) for producers, consumers and business effects.

## orders

All four events use the shared `orders` topic. Order Service consumes it in group `order-service` with `auto-offset-reset=earliest` when the group has no valid committed offset. It handles approval, rejection, and execution. Its default handler ignores successfully decoded events that have no matching handler, including its own creation event.

The Kafka record key is the order UUID as a string. The value is JSON. The `__TypeId__` Kafka header carries the event alias as UTF-8 bytes, allowing the services to map the same alias to their own Java classes. The examples below show the Kafka value only. [Order Service Kafka configuration](../order/src/main/resources/application.yaml) · [Spring Kafka JSON serialization](https://docs.spring.io/spring-kafka/reference/kafka/serdes.html)

| Event | Producer | `__TypeId__` | Record key from payload |
| --- | --- | --- | --- |
| `OrderCreatedEvent` | Order Service | `order-created` | `order.id` |
| `OrderApprovedEvent` | Portfolio Service | `order-approved` | `order.id` |
| `OrderRejectedEvent` | Portfolio Service | `order-rejected` | `orderId` |
| `OrderExecutedEvent` | Order Execution Service | `order-executed` | `trade.orderId` |

Use a distinct `eventId` UUID for each new event, regardless of type or producer. Preserve the ID, key, and payload when redelivering an unchanged event. The listener dispatches by the decoded event type and identifies the order by its payload ID. Use the same key for all events for an order to keep them in the same partition under normal keyed routing.

## Payloads

UUIDs and enum values are JSON strings. Quantities are positive JSON integers, and `executionPrice` is a positive JSON number represented as a decimal in Java. The Kafka deserializer rejects floating-point JSON values for integer fields. The listener validates required and nested fields for the three event types it applies. [Trading policies](../order/docs/trading-policies.md) describes the checks performed against the stored order.

### OrderCreatedEvent

Submitted after a successful insert in the HTTP creation transaction. The new order's state in the event is `PENDING_APPROVAL`.

```json
{
  "eventId": "11111111-1111-4111-8111-111111111111",
  "order": {
    "id": "b146d338-0276-4442-93a7-b94ca638cae8",
    "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
    "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
    "quantity": 2,
    "asset": "AAPL",
    "side": "BUY",
    "type": "MARKET",
    "state": "PENDING_APPROVAL"
  }
}
```

### OrderApprovedEvent

Portfolio reports approval using the same order fields. Portfolio can send back the original order snapshot with `state: PENDING_APPROVAL`. Order Service validates that the order data matches and uses the stored state to decide whether to apply approval.

```json
{
  "eventId": "22222222-2222-4222-8222-222222222222",
  "order": {
    "id": "b146d338-0276-4442-93a7-b94ca638cae8",
    "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
    "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
    "quantity": 2,
    "asset": "AAPL",
    "side": "BUY",
    "type": "MARKET",
    "state": "PENDING_APPROVAL"
  }
}
```

### OrderRejectedEvent

Order Service validates `userId` before deduplication. Replaying older rejections without this field fails validation.

The required `userId` identifies the user who placed the order, including when portfolio ownership validation fails. Portfolio reports a rejection as an alternative to approval. Supply one of the [supported rejection reasons](../order/docs/trading-policies.md#order-lifecycle).

```json
{
  "eventId": "33333333-3333-4333-8333-333333333333",
  "orderId": "b146d338-0276-4442-93a7-b94ca638cae8",
  "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
  "rejectionReason": "INSUFFICIENT_CASH"
}
```

### OrderExecutedEvent

Order Execution reports the trade for an approved order. The order and execution quantities must both match the original order quantity.

```json
{
  "eventId": "44444444-4444-4444-8444-444444444444",
  "trade": {
    "tradeId": "7ef7a2c6-2232-49cf-9589-6d3eaca02677",
    "orderId": "b146d338-0276-4442-93a7-b94ca638cae8",
    "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
    "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
    "asset": "AAPL",
    "side": "BUY",
    "orderQuantity": 2,
    "executionQuantity": 2,
    "executionPrice": 12.50
  }
}
```

## market-data

Market Data publishes [PriceUpdatedEvent](../market_data/src/tradebrim/main.py) keyed by asset symbol. Portfolio reads it as PriceUpdatedEvent and Execution as MarketPriceUpdatedEvent.

The Execution listener reads JSON as `MarketPriceUpdatedEvent` regardless of Kafka type headers. The `timestamp` is an ISO-8601 date-time string representing the published quote time. The [default replay](../market_data/README.md) shifts CSV timestamps relative to service startup. Price updates are ordered by that timestamp within each asset. The payload has no event ID.

```json
{
  "asset": "AAPL",
  "price": 12.50,
  "timestamp": "2026-01-02T10:00:00.123456789Z"
}
```


## portfolio-events

Portfolio stores the shortfall alert in the BUY settlement transaction. Debezium routes it after commit with string key `portfolioId` and `__TypeId__` set to `portfolio-cash-shortfall-detected`. The amount equals the absolute cash deficit in USD. [Realtime](../realtime/README.md#event-routing) consumes this topic in group `realtime-service` and forwards the alert to the affected user.

```json
{
  "eventId": "55555555-5555-4555-8555-555555555555",
  "portfolioId": "1ceff0fb-fce0-4b46-9df5-86363cf67fea",
  "userId": "5fa8459f-796f-47d3-b53a-2d60a919a299",
  "orderId": "b146d338-0276-4442-93a7-b94ca638cae8",
  "tradeId": "7ef7a2c6-2232-49cf-9589-6d3eaca02677",
  "cashBalance": -1.25,
  "shortfallAmount": 1.25,
  "currency": "USD"
}
```

## Delivery and recovery

The [transactional outbox](transactional-outbox.md) supplies `orders` and `portfolio-events`. Market Data and consumer dead-letter records follow separate publication paths.

| Consumer | orders group | market-data group | Dead-letter suffix |
| --- | --- | --- | --- |
| [Order](../order/src/main/resources/application.yaml) | order-service | none | .order.DLT |
| [Portfolio](../portfolio/src/main/resources/application.yaml) | portfolio-service | portfolio-service-market-data | .portfolio.DLT |
| [Execution](../execution/src/main/resources/application.yaml) | execution-service | execution-service-market-data | .execution.DLT |

[Realtime](../realtime/README.md#event-routing) uses `realtime-service` for both `orders` and `portfolio-events` and `realtime-service-market-data` for prices. Its [error handler](../realtime/src/main/java/com/tradebrim/realtime/config/KafkaConsumerConfig.java) uses fixed backoff and logs exhausted records.

### Trading service retries and dead-letter topics

Each group in the table starts at the earliest retained offset when it lacks a valid offset. Successfully decoded order events without a matching handler are ignored. Portfolio handles creation and execution, Execution handles approval, and Order handles both decisions and execution. Topic ordering is independent.

For retryable failures the default is three retries at two-second intervals after initial delivery. A missing execution price can recover during this window. Retries block later records in the same partition. Fatal failures such as deserialization errors go straight to recovery.

Append the consuming service's suffix to the source topic, for example `market-data.execution.DLT`. Provision at least as many partitions as the source. Recovery preserves the partition and key, adds source and exception headers and can retain undecodable bytes. A failed dead-letter send fails recovery. Replay requires separate handling.

Order skips previously processed IDs even if content changes. See [ID reuse](../order/docs/known-risks.md#reuse-of-an-event-id-for-a-different-event) and [creation delivery](../order/docs/known-risks.md#order-creation-delivery). Consumer retries cover incoming records only.
