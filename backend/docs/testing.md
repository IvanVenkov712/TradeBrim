# Backend test commands

Run the Maven Wrapper from the individual service directory with Java 21. Start a Docker-compatible runtime for Testcontainers. The Maven goal alone does not tell you whether Docker is needed.

## Order and Portfolio

| Suite | PowerShell | macOS or Linux |
| --- | --- | --- |
| Surefire | `.\mvnw.cmd test` | `./mvnw test` |
| Failsafe only | `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify` | `./mvnw test-compile failsafe:integration-test failsafe:verify` |
| Both suites | `.\mvnw.cmd verify` | `./mvnw verify` |

Both projects run integration tests through Failsafe. Order also runs OrderApplicationTests with PostgreSQL and Kafka under Surefire. See [Order](../order/docs/testing.md#running-the-tests) and [Portfolio](../portfolio/docs/testing.md#running-the-tests) for individual classes and environment requirements.

## Execution

Execution runs its infrastructure suites through Surefire. Use the first row above for the full suite. For focused tests use `.\mvnw.cmd "-Dtest=*Test" test` in PowerShell or `./mvnw '-Dtest=*Test' test` on Unix. See [Execution scenarios](../execution/docs/testing.md#running-the-tests).

## Outbox verification

| Check | Evidence |
| --- | --- |
| Service calls the publisher | A mocked publisher captures the event and call count. |
| Event commits with business state | [OrderKafkaIT](../order/docs/testing.md), [KafkaTradingIT and TradeSettlementIT](../portfolio/docs/testing.md) and [ExecutionKafkaTests](../execution/docs/testing.md) inspect stored rows. Compare the key, type and payload with the committed business record. |
| Debezium delivers the event | Follow the [connector pause and resume check](transactional-outbox.md#local-verification). Match the row ID to `eventId` in Kafka and verify downstream state by order and trade ID. |

## Cross-service checks

Use the [Compose deployment](../../docs/deployment.md) and the [browser trading walkthrough](../../README.md#try-a-trading-session) for a manual check through the frontend and gateway.

When changing an [event contract](kafka-events.md), check the producer and every consumer. Verify the key, type header where used and serialized value against the receiver. Observe outgoing Kafka records and committed database state separately. Include identical redelivery, a fresh ID for the same order, conflicting data and rollback followed by retry. For price updates use older and equal source timestamps instead of event IDs.

[Auth testing](../auth/docs/TESTING.md) and [Market Data](../market_data/README.md) describe their own environments.
