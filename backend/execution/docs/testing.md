# Order Execution Service testing

## Test organization

Place tests under `src/test/java/com/tradebrim/execution` when requested. Match the package to the scope of the test.

| Package | What belongs there |
| --- | --- |
| `controller`, `dto`, `domain`, `service`, `repository`, `messaging/handler`, `messaging/publisher` | Tests focused on the corresponding component or layer. Keep a PostgreSQL repository test in `repository`. |
| `integration` | Scenarios that exercise several components, such as competing approvals against PostgreSQL or an approval received through Kafka. |
| `support` | Shared fixtures and configuration. Keep fixtures used by one test close to that test. |

Use `*Test.java` for focused tests that can run without Docker, PostgreSQL, Kafka, or Auth Service. Use `*IT.java` for infrastructure suites once a separate integration test runner is configured. `ExecutionApplicationTests` and `ExecutionKafkaTests` currently run through Surefire and use Testcontainers.

## Testing stages

Each stage has its own completion criteria. Start with the stage closest to the behavior under change. See [Existing coverage](#existing-coverage) for the automated checks available today.

### 1. Startup and execution

- Start the application with PostgreSQL and Kafka using the existing context test. Verify that Liquibase applies the migrations and Hibernate validates the schema.
- Check that approved `MARKET` orders execute in full for both `BUY` and `SELL`. Verify that the trade uses the latest stored price for the asset and that `OrderExecutedEvent` carries the same trade details.
- Check that price updates are ordered by source timestamp. An older or equal timestamp leaves the stored price unchanged, and an update by itself creates no trade. For a broker scenario, wait for the intended price to be stored before submitting the approval because `market-data` and `orders` are separate streams.
- Check that an old but available price can be used. An approval with no usable price raises `PriceNotFoundException` and leaves no trade, successful processing record, or execution event. An unsupported order type produces no trade.

### 2. Idempotency and transactions

- Redeliver an approval with the same `eventId`, then submit an equivalent approval with a different `eventId`. Change the market price between deliveries and verify that the original trade keeps its price and quantity and that only one execution event is published.
- Submit a conflicting approval with the same `orderId` and a new `eventId`. Verify that processing reports a conflict and preserves the existing trade. [Known risk for reuse of an event ID](known-risks.md#reuse-of-an-event-id-for-a-different-order-approval)
- Process competing approvals in separate transactions against PostgreSQL with the production Liquibase migrations. Reload the committed state and verify that the order has one trade.
- Force an unexpected failure during processing and verify that the processed-event record, approved order changes, and trade changes roll back together. Remove the failure and retry the same event to verify that it can still be processed.

### 3. REST API and service integration

- Exercise `GET /trades` and `GET /trades/{tradeId}` through Spring MVC with the security filters enabled. Check authentication, the `TRADER` role, the UUID JWT subject, request validation, filters, sorting, and pagination. Use persisted trades to verify that listing is scoped to the trader and that a lookup for a missing or foreign trade returns `404`.
- Check the Kafka contract with the application serializers, listeners, and publisher. Publish `MarketPriceUpdatedEvent` to `market-data` and `OrderApprovedEvent` to `orders`. Observe `OrderExecutedEvent` in `orders` using a separate consumer group. Verify the `orderId` key, event payload, and committed PostgreSQL state independently. For a listener processing failure, check the configured retry and dead-letter behavior. [MVP publication limitations](../README.md#transactional-outbox)
- When Market Data, Portfolio, Execution, and Order Management can run together, follow a single order from Portfolio approval to execution and confirm that Portfolio and Order Management consume the event for the same trade. Portfolio owns verification of settlement, balances, and positions. Order Management owns verification of the order lifecycle.

## Running the tests

Run the Maven Wrapper from the Execution Service directory with Java 21 and a running Docker-compatible container runtime.

| Check | PowerShell | macOS or Linux |
| --- | --- | --- |
| Current Surefire suite | `.\mvnw.cmd test` | `./mvnw test` |
| Startup check only | `.\mvnw.cmd "-Dtest=ExecutionApplicationTests" test` | `./mvnw -Dtest=ExecutionApplicationTests test` |
| Execution scenarios | `.\mvnw.cmd "-Dtest=ExecutionKafkaTests" test` | `./mvnw -Dtest=ExecutionKafkaTests test` |

Surefire writes reports to `target/surefire-reports`. A separate Failsafe suite would require Maven configuration. [Surefire test selection](https://maven.apache.org/surefire/maven-surefire-plugin/examples/inclusion-exclusion.html) · [Failsafe setup](https://maven.apache.org/surefire/maven-failsafe-plugin/usage.html)

The startup test activates the `test` profile, which loads the public key from `src/test/resources/test_keys/public.pem`. It can run without a live Auth Service.

## Existing coverage

| Test | What it verifies |
| --- | --- |
| `ExecutionApplicationTests.contextLoads` | The Spring application context starts with PostgreSQL and Kafka provided by Testcontainers. |
| `ExecutionKafkaTests` | Kafka price updates preserve timestamp ordering and create no trades. Approved market buys and sells execute in full at the latest stored price, including an old available price. Execution events match committed trades. Missing prices and unsupported order types reach the dead-letter topic without committing execution state or publishing an execution event. |

Idempotency, REST, and cross-service scenarios remain planned coverage. `TestcontainersConfiguration` supplies the infrastructure, and `TestExecutionApplication` is a local launcher.

## Verification responsibilities

- Add or change tests only when explicitly requested. Preserve existing test expectations unless the requested behavior changes.
- Run the smallest existing suite that covers the affected behavior.
- Record the commands run, results, and any stages or infrastructure checks that remain unverified.
