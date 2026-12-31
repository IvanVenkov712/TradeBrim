# Shared backend rules

## Identity and access

Use the [Auth access token](../auth/docs/API.md#jwt-access-token) as `Authorization: Bearer <accessToken>`. Gateway and the trading APIs validate the RSA signature, time claims, issuer `tradebrim-auth-service` and audience `tradebrim-api` locally. Keep the public key aligned with Auth's signing key across deployments.

[Gateway](../gateway/docs/ROUTING.md) allows anonymous registration, login and the `GET /ws` upgrade. [Realtime](../realtime/README.md#connect-and-subscribe) validates the bearer token in the STOMP connection frame before allowing subscriptions. The remaining HTTP routes require a bearer token. Order, Portfolio and Execution independently require `role=TRADER` on their trader endpoints. The UUID in `sub` determines whose records the caller can access. A valid role alone grants no access to another trader's records. Missing or invalid credentials yield 401 and an authenticated caller lacking the required role receives 403. Resource lookup errors are documented per endpoint.

For asynchronous processing, Order carries the authenticated identity in `userId`. Portfolio checks that the specified portfolio belongs to that user before reserving anything. Preserve user and portfolio IDs through approval and execution. Kafka messages carry these IDs independently of the HTTP session.

See [trading rules](trading-rules.md) for order eligibility, price selection and settlement.

## Idempotency and recovery

The producer is responsible for assigning a distinct `eventId` to each new event across all event types and producers. Order, Portfolio and Execution use `UUID.randomUUID()` for every new event that carries an ID. Preserve the original ID, key and payload when redelivering the same event. Market data updates carry a timestamp per asset and no `eventId`. The [CSV replay clock](../market_data/README.md#csv-replay-clock) determines which timestamps downstream services receive.

| Identifier | Scope and retry behavior |
| --- | --- |
| Idempotency-Key | One creation request per trader and key. Retry identical fields to retrieve the current order. Changed fields return 409. |
| eventId | Order, Portfolio and Execution each deduplicate incoming order events by `eventId` alone. Each service registers the ID and applies its local changes in one transaction. Failure rolls back both. After commit, the service skips any event with that ID without comparing its type or payload. |
| orderId | A fresh event ID can still refer to an existing order. Portfolio skips another reservation and decision. Execution preserves a matching fill and fails conflicting approvals. Order checks transitions and stored details. |
| tradeId | Portfolio prevents repeated settlement. Order compares the recorded fill including numeric price. Portfolio's duplicate trade check for the same order does not compare the price. |

See [Order conflicts](../order/docs/trading-policies.md#repeated-and-conflicting-events), [Portfolio transactions](../portfolio/docs/architecture.md#transactions-and-idempotency) and [Execution repeats](../execution/docs/trading-policies.md#repeat-approvals).

Each trading service commits the outgoing event and its business change together. Rollback removes both. A broker outage delays delivery, and the original event survives an application crash after commit. Matching HTTP retries and duplicate inputs can reuse stored results while Debezium relays the original row. See the [transactional outbox](transactional-outbox.md) for recovery and replay risks.

When investigating a stalled order, correlate the order ID with the decision and reservation, the trade ID, the recorded order state and the settlement flag. Check each consumer group's offsets and dead-letter topic separately. Preserve the original event ID, key and payload on redelivery. A dead-letter record alone authorizes neither a second fill nor release of reserved resources.
