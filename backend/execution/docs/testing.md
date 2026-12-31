# Order Execution Service testing

## Test organization

Place tests under `src/test/java/com/tradebrim/execution` when requested. Match the package to the scope of the test.

| Package | What belongs there |
| --- | --- |
| `controller`, `dto`, `domain`, `service`, `repository`, `messaging/handler`, `messaging/publisher` | Tests focused on the corresponding component or layer. Keep a PostgreSQL repository test in `repository`. |
| `integration` | Scenarios that exercise several components, such as competing approvals against PostgreSQL or an approval received through Kafka. |
| `support` | Shared fixtures and configuration. Keep fixtures used by one test close to that test. |

Use `*Test.java` for focused tests that can run without Docker, PostgreSQL, Kafka, or Auth Service. Use `*IT.java` for infrastructure suites once a separate integration test runner is configured. All current tests run through Surefire. The startup, Kafka, PostgreSQL, and trade API suites use Testcontainers.

## MVP test plan

Run startup and core execution first, then idempotency and rollback, then REST and cross-service checks. The coverage column identifies scenarios with existing automation and checks that still need to be performed.

Use an isolated PostgreSQL database and Kafka broker. Assign fresh event IDs, order IDs, and asset symbols per scenario, except where a scenario deliberately reuses them. For broker checks, start Debezium and use a separate consumer group to observe output and correlate records by order ID. Wait for the intended price to be stored before submitting an approval because `market-data` and `orders` are separate streams. Read database state after processing has completed and the transaction has committed or rolled back.

### 1. Startup, prices, and execution

| Scenario | Steps | Expected result | Coverage |
| --- | --- | --- | --- |
| Startup | Run the application context test against clean PostgreSQL and Kafka containers. | Liquibase applies the migrations, Hibernate validates the schema, and the context starts. | Existing |
| Price ordering | Publish updates for one asset with source timestamps `T2`, `T1`, then `T2` again, where `T1 < T2`. Use a different price in each event. | The price from the first `T2` remains stored. Price updates alone create zero trades and zero execution events. | Existing |
| Market buy and sell | Store two prices for the same asset, then submit separate approved `BUY` and `SELL` market orders for 7 shares each. | Each order produces one committed trade for 7 shares at the newer stored price. Each stored `OrderExecutedEvent` for `orders` uses its `orderId` as the key and matches the committed trade. | Existing |
| Old available price | Store a price with an old source timestamp and submit a market approval for that asset. | The trade executes at the stored price and produces an execution event. | Existing |
| Missing price | Submit a market approval for an asset with no price. | Processing raises `PriceNotFoundException`. The approval reaches the configured dead-letter topic. There are zero trade, approved order, and processed-event rows for this approval and zero execution events. | Existing |
| Unsupported order type | Submit a `LIMIT` approval for an asset with a stored price. | Processing fails and the approval reaches the configured dead-letter topic. There are zero trade, approved order, and processed-event rows for this approval and zero execution events. | Existing |
| Kafka retry policy | Submit a market approval for an asset with no price on a nonzero orders partition and observe failed deliveries. | One initial delivery is followed by the configured number of retries, with at least the configured backoff between attempts within timer tolerance. After the retries, the dead-letter record preserves the approval, key, and source topic, partition, and offset, and includes the failure cause. | Existing |

### 2. Idempotency and transactions

These scenarios are automated in `ExecutionPostgresTests`. The suite runs the approval service against PostgreSQL with the production Liquibase migrations and replaces the event publisher with a mock to count calls to `EventPublisher.publish`. For committed outbox rows see `ExecutionKafkaTests`. For Kafka delivery see the [connector check](../../docs/transactional-outbox.md#local-verification). The concurrent cases wait for PostgreSQL to report that one transaction is blocked by the other before allowing the first transaction to commit.

| Scenario | Steps | Expected result |
| --- | --- | --- |
| Event redelivery | Execute an order, change its market price, and deliver the exact same approval with the same `eventId`. | One processed-event row and one trade remain. Trade ID, price, and quantity match the original execution. The publisher receives one call across both attempts. |
| Reapproval | After the price changes, send an equivalent approval for the same `orderId` with a new `eventId`. | Both event IDs are registered. One trade remains with the original ID, price, and quantity. The publisher receives only the original call. |
| Conflicting approval | Send a new `eventId` for an executed order, changing the approved quantity from 7 to 8. | A supported approval with conflicting order data raises `IdempotencyConflictException`. The conflicting event ID has no successful processing record. The original trade stays intact and the service makes no second publisher call. [Documented event ID reuse behavior](known-risks.md#reuse-of-an-event-id-for-a-different-order-approval) |
| Concurrent approvals | Start two calls to the approval service in separate transactions for the same order. Repeat with the same event ID and with distinct event IDs. Keep the approved order data identical. | After both transactions finish, the order has one approved order row, one trade, and one call to the mocked publisher. Each distinct event ID is registered once. |
| Rollback and retry | Inject a synchronous failure after the trade is saved in the service and at the publisher boundary. Once the failed transaction ends, restore the publisher and retry the same approval. | The failed attempt leaves no committed processed-event, approved order, or trade row and no execution event. The retry commits one trade and one processed-event row and calls the restored publisher once. |

The synchronous fault checks local rollback. Verify connector recovery separately using the [transactional outbox](../../docs/transactional-outbox.md). Missing-price recovery remains deferred.

### 3. REST and cross-service integration

| Scenario | Steps | Expected result | Coverage |
| --- | --- | --- | --- |
| Authentication and role | Call both trade endpoints through Spring MVC with security filters enabled. Exercise missing tokens, invalid signatures and claims, valid tokens without `TRADER`, and valid trader tokens. | Missing or invalid authentication returns `401`. A valid token without the role returns `403`. The trader with a valid token can query their own trades. | Existing |
| Trade lookup | Persist trades for two traders and query by own, foreign, unknown, and malformed trade ID. | Own trade returns `200` with matching details. Foreign and unknown trades return `404`. A malformed path UUID returns `400`. | Existing |
| Trade listing | Seed own and foreign trades, including equal creation timestamps. Query with explicit sorting, filters, and small pages. Send an invalid price filter, an unknown sort field, and an offset above `Integer.MAX_VALUE`. | Results and totals include only the caller's matching trades. The default order is `createdAt DESC, id ASC`, with no repeated or skipped rows across pages for a fixed dataset. The three invalid requests return `400`. | Existing |
| Service integration | Feed a price through Market Data and submit an order that Portfolio approves, with all downstream consumers running. | Execution commits one trade. Portfolio and Order Management both consume the execution event for that trade. Portfolio verifies settlement, balances, and positions. Order Management verifies the order lifecycle. | Deferred to a later stage |

### Completion criteria

- The existing Surefire suite passes. Record the command and report location.
- For each planned check exercised, record pass, fail, or blocked. Include the relevant event, order, and trade IDs and the observed database, Kafka, or HTTP output.
- The MVP test run is complete once all in-scope scenarios meet their expected results. Report blocked and unrun scenarios as unverified, with the missing environment or prerequisite.

## Running the tests

See [shared test commands](../../docs/testing.md#execution) for focused and full runs. The startup, Kafka, PostgreSQL, and trade API integration tests require a running Docker-compatible container runtime.

| Check | PowerShell | macOS or Linux |
| --- | --- | --- |
| Startup check only | `.\mvnw.cmd "-Dtest=ExecutionApplicationTests" test` | `./mvnw -Dtest=ExecutionApplicationTests test` |
| Execution scenarios | `.\mvnw.cmd "-Dtest=ExecutionKafkaTests" test` | `./mvnw -Dtest=ExecutionKafkaTests test` |
| PostgreSQL transaction scenarios | `.\mvnw.cmd "-Dtest=ExecutionPostgresTests" test` | `./mvnw -Dtest=ExecutionPostgresTests test` |
| Trade REST API | `.\mvnw.cmd "-Dtest=TradeApiTests" test` | `./mvnw -Dtest=TradeApiTests test` |

Surefire writes reports to `target/surefire-reports`. A separate Failsafe suite would require Maven configuration. [Surefire test selection](https://maven.apache.org/surefire/maven-surefire-plugin/examples/inclusion-exclusion.html) Р’В· [Failsafe setup](https://maven.apache.org/surefire/maven-failsafe-plugin/usage.html)

The startup test activates the `test` profile, which loads the public key from `src/test/resources/test_keys/public.pem`. It can run without a live Auth Service. [Local development](local-development.md)

## Existing coverage

| Test | What it verifies |
| --- | --- |
| `OrderExecutionServiceTest` | Full market execution for both sides, execution publisher calls, missing prices, unsupported types, equivalent reapprovals, and conflicting approvals. |
| `OrderExecutionEventServiceTest` | Event ID registration before execution, suppression of redelivered events, forwarding of approvals with distinct event IDs, and propagation of execution failures. |
| `ExecutionApplicationTests.contextLoads` | The Spring application context starts with PostgreSQL and Kafka provided by Testcontainers. |
| `ExecutionKafkaTests` | Kafka price updates preserve timestamp ordering and create no trades. Approved market buys and sells execute in full at the latest stored price, including an old available price. Execution outbox rows match committed trades. Missing prices and unsupported order types reach the dead-letter topic without committing execution state or storing an outbox row. The missing-price scenario also verifies the retry count, minimum backoff, and original record metadata in the dead-letter topic. |
| `ExecutionPostgresTests` | Committed state for redelivered and equivalent approvals, conflicting approvals, competing transactions with matching or distinct event IDs, and rollback of flushed changes followed by successful retry. |
| `TradeApiTests` | Spring MVC requests with signed JWTs and PostgreSQL trade fixtures verify authentication, the trader role, ownership, filters, sorting, and pagination. The tests generate signing keys and run without Auth Service or Kafka. |

Cross-service integration is deferred to a later stage. `TestcontainersConfiguration` supplies PostgreSQL and Kafka for the startup and Kafka tests, and `TestExecutionApplication` is a local launcher. [Spring Boot Testcontainers reference](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)

## Verification responsibilities

- Add or change tests only when explicitly requested. Preserve existing test expectations unless the requested behavior changes.
- Run the smallest existing suite that covers the affected behavior.
- Record the commands run, results, and any stages or infrastructure checks that remain unverified.
