# Order Kafka events

## Topics, keys, and headers

All four events use the shared `orders` topic. Order Service consumes it in group `order-service` with `auto-offset-reset=earliest` when the group has no valid committed offset. It handles approval, rejection, and execution. Its default handler ignores successfully decoded events that have no matching handler, including its own creation event.

The Kafka record key is the order UUID as a string. The value is JSON. The `__TypeId__` Kafka header carries the event alias as UTF-8 bytes, allowing the services to map the same alias to their own Java classes. The examples below show the Kafka value only. [Order Service Kafka configuration](../src/main/resources/application.yaml) · [Spring Kafka JSON serialization](https://docs.spring.io/spring-kafka/reference/kafka/serdes.html)

| Event | Producer | `__TypeId__` | Record key from payload |
| --- | --- | --- | --- |
| `OrderCreatedEvent` | Order Service | `order-created` | `order.id` |
| `OrderApprovedEvent` | Portfolio Service | `order-approved` | `order.id` |
| `OrderRejectedEvent` | Portfolio Service | `order-rejected` | `orderId` |
| `OrderExecutedEvent` | Order Execution Service | `order-executed` | `trade.orderId` |

Use a distinct `eventId` UUID for each new event, regardless of type or producer. Preserve the ID, key, and payload when redelivering an unchanged event. The listener dispatches by the decoded event type and identifies the order by its payload ID. Use the same key for all events for an order to keep them in the same partition under normal keyed routing.

## Payloads

UUIDs and enum values are JSON strings. Quantities are positive JSON integers, and `executionPrice` is a positive JSON number represented as a decimal in Java. The Kafka deserializer rejects floating-point JSON values for integer fields. The listener validates required and nested fields for the three event types it applies. [Trading policies](trading-policies.md) describes the checks performed against the stored order.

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

Portfolio reports a rejection as an alternative to approval. Supply one of the [supported rejection reasons](trading-policies.md#order-lifecycle).

```json
{
  "eventId": "33333333-3333-4333-8333-333333333333",
  "orderId": "b146d338-0276-4442-93a7-b94ca638cae8",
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

## Retries and dead-letter handling

- **Redelivery.** A processed `eventId` skips the order update. A new ID is checked against the stored order and trade data. If processing fails, the new ID and database changes roll back. Reusing an ID for changed content hides the change from the order checks. [Event ID reuse risk](known-risks.md#reuse-of-an-event-id-for-a-different-event)
- **Retryable failures.** The default configuration gives a record three retries after the initial attempt, with a 2-second fixed backoff. An execution received before approval can succeed if approval commits before a retry. The retries do not reorder records to process an approval queued behind the failing record in the same partition.
- **Non-retryable failures.** Spring Kafka's default fatal classifications, such as deserialization failures, go directly to recovery. For deserialization errors, the dead-letter record can carry the original bytes. [Spring Kafka error handling](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)
- **Dead-letter topic.** Recovery targets `orders.order.DLT` by default, using the original partition number and adding source and error headers. Provision at least as many partitions as `orders`. A failed dead-letter publish is treated as a recovery failure. Order Service subscribes to `orders`, so a dead-letter record needs separate handling before it can return to the order flow. [Kafka error handler configuration](../src/main/java/com/tradebrim/order/config/KafkaErrorHandlerConfig.java)
- **Outgoing events.** The consumer retry and dead-letter policy applies to records received by Order Service. A failed asynchronous `OrderCreatedEvent` send follows the separate [HTTP creation failure path](known-risks.md#lost-order-creation-event-after-a-kafka-send-failure).
