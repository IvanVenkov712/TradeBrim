# Kafka events

| Topic | Direction | Event | Record key | Execution consumer group |
| --- | --- | --- | --- | --- |
| `market-data` | Inbound | Market Data's `PriceUpdatedEvent`, read as `MarketPriceUpdatedEvent` | Asset symbol | `execution-service-market-data` |
| `orders` | Inbound | Portfolio's `OrderApprovedEvent` | Order UUID as a string | `execution-service` |
| `orders` | Outbound | `OrderExecutedEvent` for Order Management and Portfolio | Order UUID as a string | |

Both consumer groups start from the earliest retained records when they have no committed offset. Order lifecycle producers use the same order ID key serialization and partitioning so records for an order stay on the same partition. The two topics have independent ordering.

## Market price update

The listener reads JSON as `MarketPriceUpdatedEvent` regardless of Kafka type headers. The `timestamp` is an ISO-8601 date-time string representing the source time. Price updates are ordered by that timestamp within each asset. The payload has no event ID.

```json
{
  "asset": "ACME",
  "price": 12.50,
  "timestamp": "2026-01-02T10:00:00.123456789Z"
}
```

## Order approval

Send JSON with the Kafka `__TypeId__` header set to `order-approved`. The top-level `eventId` and every field of `order` are required. The three IDs in `order` are UUIDs. The quantity is a positive integer and the side is `BUY` or `SELL`. Portfolio forwards the order snapshot it received, so the state can still be `PENDING_APPROVAL` in the approval payload. [Trading policies](trading-policies.md)

```json
{
  "eventId": "11111111-1111-4111-8111-111111111111",
  "order": {
    "id": "22222222-2222-4222-8222-222222222222",
    "userId": "33333333-3333-4333-8333-333333333333",
    "portfolioId": "44444444-4444-4444-8444-444444444444",
    "quantity": 7,
    "asset": "ACME",
    "side": "BUY",
    "type": "MARKET",
    "state": "PENDING_APPROVAL"
  }
}
```

Execution recognizes the other configured order type aliases and ignores successfully deserialized records for those types. For redelivery, preserve both the event ID and the original payload. [Kafka configuration](../src/main/resources/application.yaml)

## Order execution

The `__TypeId__` header is `order-executed`. The payload has two fields, a newly generated UUID `eventId` and a `trade` object with the same fields as the [REST trade response](rest-api.md#trade-response). The event key is `trade.orderId`. In the full-fill MVP, `trade.orderQuantity` equals `trade.executionQuantity`.

## Retries and dead-letter topics

| Property | Default |
| --- | --- |
| `app.kafka.error-handling.backoff.interval-ms` | `2000` |
| `app.kafka.error-handling.backoff.max-attempts` | `3` retries after the initial delivery |
| `app.kafka.error-handling.dlt-topic-postfix` | `.execution.DLT` |

A retryable failure such as `PriceNotFoundException` gets one initial attempt and three retries at the default settings. Spring Kafka's fatal classifications, including deserialization failures, go directly to dead-letter recovery. [Spring Kafka error handling](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)

After retries are exhausted or skipped, the recoverer targets `orders.execution.DLT` or `market-data.execution.DLT` on the original partition. Provision each dead-letter topic with at least as many partitions as its source. The record carries the original key, source topic, partition, and offset, and exception details. Values that failed deserialization are published as their original bytes. A failed dead-letter send is surfaced as a recovery failure. These dead-letter records are operational diagnostics. The service has no automatic consumer or replay process for them.
