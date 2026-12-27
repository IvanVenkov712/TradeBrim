# Order Management Service testing

## Test organization

Place tests under `src/test/java/com/tradebrim/order`. The package reflects the scope of the test, and the class suffix selects the Maven runner.

| Package | What belongs there |
| --- | --- |
| `controller`, `dto`, `domain`, `service`, `repository`, `messaging/handler`, `messaging/publisher` | Tests focused on the corresponding component or layer. A repository test that requires PostgreSQL stays in `repository` and uses the `IT` suffix. |
| `integration` | Scenarios that exercise several components together, such as a service transition against PostgreSQL or a Kafka event processed through the application listener. |
| `support` | Shared fixtures, data factories, configuration, and test launchers. Keep configuration used by a single test close to that test. |

Use `*Test.java` for regular development tests. Keep new tests in this suite independent of Docker, PostgreSQL, Kafka, and a running Auth Service. Use `*IT.java` for tests that need heavier infrastructure. The existing `OrderApplicationTests` is a Surefire exception. It and the existing shared Testcontainers configuration and launcher currently live in the root test package.

## Testing stages

Start with the stage closest to the changed behavior and continue through the boundaries the change affects. See [Existing coverage](#existing-coverage) for the tests available today.

1. **Unit tests.** Call the component under test directly and assert only the behavior it owns. Stub collaborators when the result depends on them and verify delegation when the component owns that decision. Exercise domain rules directly on the domain object. Use integration tests for behavior that depends on several components working together.
2. **HTTP component tests.** Exercise order creation, lookup by ID, and search through Spring MVC with the security filters enabled. Check request validation, JWT identity, the `TRADER` role, and the HTTP response for an idempotency conflict. Verify ownership against persisted orders in the PostgreSQL suite.
3. **PostgreSQL integration tests.** Check persistence and constraints with PostgreSQL Testcontainers. Apply Liquibase migrations for schema and constraint checks. Use separate transactions for competing writes, then reload the committed state to verify that stale updates are rejected. For event-processing failures, check that the processed-event record and order changes roll back together and that the event can be retried.
4. **Application and Kafka integration tests.** Check application startup with PostgreSQL and Kafka. For event flows, send approval, rejection, or execution events through the broker, then verify the committed order state. For order creation, read `OrderCreatedEvent` with a separate consumer group and verify that an HTTP retry does not publish a second event.
5. **Cross-service checks (planned).** Add these checks when Order, Portfolio, and Order Execution are ready to run together. Submit an order over HTTP and verify that a Portfolio rejection ends at `REJECTED`, or that approval and subsequent execution reach `PENDING_EXECUTION` and `EXECUTED`. Check the order ID and event payloads at the service boundaries. Portfolio settlement has its own verification.
6. **Regression verification.** Run the relevant suites using the commands below. Use Maven `verify` to run Surefire and Failsafe together. Report which stages ran, their results, and any gaps.

## Running the tests

Run the Maven Wrapper from the Order Service directory with Java 21.

| Suite | PowerShell | macOS or Linux |
| --- | --- | --- |
| Surefire | `.\mvnw.cmd test` | `./mvnw test` |
| Failsafe only | `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify` | `./mvnw test-compile failsafe:integration-test failsafe:verify` |
| Both suites | `.\mvnw.cmd verify` | `./mvnw verify` |

Use `-Dtest=ClassName` to select a Surefire class and `-Dit.test=ClassName` to select a Failsafe class. Quote these arguments in PowerShell. Maven writes reports to `target/surefire-reports` and `target/failsafe-reports`.

The component tests run without external infrastructure. The Testcontainers suites require a running Docker-compatible container runtime. `OrderPostgresIT` and `OrderStateTransitionIT` start PostgreSQL only. `OrderKafkaIT` starts PostgreSQL and Kafka and uses a test JWT.

`OrderApplicationTests` starts PostgreSQL and Kafka and activates the `test` profile, which loads `classpath:test_keys/public.pem`. On a fresh checkout, put a readable X.509 RSA public key at `src/test/resources/test_keys/public.pem`, or pass `"-Dapp.jwt.public-key-path=file:/path/to/public.pem"` to the Maven Wrapper. Both `test` and `verify` include this startup check. The test only loads the public key and can run without an Auth Service.

Run both PostgreSQL suites with:

```powershell
.\mvnw.cmd "-Dit.test=OrderPostgresIT,OrderStateTransitionIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw -Dit.test=OrderPostgresIT,OrderStateTransitionIT test-compile failsafe:integration-test failsafe:verify
```

Run `OrderKafkaIT` on its own with the same Failsafe goals and `-Dit.test=OrderKafkaIT`.

## Existing coverage

| Test | What it verifies |
| --- | --- |
| `OrderEventServiceTest` | Registers each event before dispatch. Successful registration delegates with the event's data. Repeated delivery with unsuccessful registration skips dispatch. |
| `IdempotencyServiceTest` | Submits the event ID to the processed-event repository and reports whether the insert succeeded. |
| `OrderServiceTest` | Validates approval data, delegates approval and rejection to the order, and checks execution transitions, recorded executions, duplicates, and conflicts. |
| `OrderTest` | Applies approval and rejection rules, including safe repeats, invalid transitions, and conflicting rejection reasons. |
| `OrderHttpTest` | Exercises creation, lookup by ID, and search through MockMvc with the application's security filters and JWT role mapping. Checks validation, binding of the lookup UUID and JWT subject, pagination and filter binding, and the HTTP `409` response for an idempotency conflict. |
| `OrderJwtHttpTest` | Uses signed tokens with the configured JWT decoder. Checks signature, issuer, audience, expiry, and subject validation. A missing or invalid subject returns `401` on creation, lookup, and search. |
| `OrderApplicationTests` | The Spring application context starts with PostgreSQL and Kafka provided by Testcontainers. |
| `OrderKafkaIT` | The Kafka listener persists approval, rejection, and execution outcomes. A premature execution succeeds on retry if approval commits between deliveries. A persistently premature execution goes to the dead-letter topic after the configured retries. The first HTTP request produces one `OrderCreatedEvent`, and an equivalent retry returns the same order. |
| `OrderPostgresIT` | Production Liquibase constraints, HTTP idempotency including concurrent requests, lookup and search by owner against committed data, execution redelivery and conflicts, competing approval and rejection, and rollback and retry after a PostgreSQL write failure. The direct lookup returns the same `404` for missing orders and orders owned by another trader. |
| `OrderStateTransitionIT` | A transaction that already loaded a pending order cannot reject it after a separate transaction commits approval. The stale write raises an optimistic locking failure, and the saved order remains `PENDING_EXECUTION` without a rejection reason. |

`OrderPostgresIT` applies the production Liquibase migrations and uses Hibernate schema validation. HTTP requests run through MockMvc with a test JWT, and event tests call the transactional service directly. Kafka listeners are disabled and the publisher is mocked. The rollback test temporarily adds a constraint scoped to its order so PostgreSQL rejects the state update after the event and execution inserts. It checks all three records after rollback and retries the same event after removing the constraint.

`OrderKafkaIT` uses production Liquibase migrations, Kafka serialization, and the application listener and publisher. It checks committed database changes and processed event IDs. The retry test applies approval directly through `OrderEventService` between Kafka deliveries. The dead-letter test checks the number of failed deliveries, the original offset, and the absence of committed execution changes. For HTTP idempotency, the suite flushes the producer after each response and reads Kafka through a separate consumer up to the captured partition end offsets. The same record remains after retry.

`OrderStateTransitionIT` uses a JPA slice, PostgreSQL Testcontainers, and a mocked `EventPublisher`. Hibernate creates its schema with Liquibase disabled. Use tests that apply production Liquibase migrations when verifying migration or constraint behavior.

`OrderHttpTest` uses a mocked JWT decoder and order service. Lookup and search assertions verify that the controller passes the authenticated subject as the owner scope. `OrderPostgresIT` checks ownership against persisted rows.

## What Order Service tests own

Select scenarios relevant to the change when the user requests tests. The table describes the intended checks, including scenarios beyond the existing coverage.

| Area | Scenarios and expected results |
| --- | --- |
| REST API and authorization | Check request validation, including the `Idempotency-Key` header and lookup UUID, authentication, and the `TRADER` role. Verify that the JWT subject is a UUID and that it scopes order access to the trader. Verify lookup returns the trader's order or the same `404` for a missing or foreign order. Verify that search honors filters, sorting, and pagination. |
| Order creation and HTTP idempotency | A valid request creates a `PENDING_APPROVAL` order and submits one `OrderCreatedEvent`. Retrying the same request for the same user and key returns the stored order without another publish. Changed data with the same user and key is a conflict. A different user can reuse the key. Concurrent requests for the same user and key create at most one order. |
| Order lifecycle | Check approval and rejection from `PENDING_APPROVAL` and full execution from `PENDING_EXECUTION`. Verify the stored rejection reason or execution data. Exercise premature events, invalid transitions, and conflicting updates to terminal orders. |
| Event idempotency and conflicts | Redelivery of the same event ID does not apply the transition twice. Check semantically identical repeats with distinct event IDs, including the same trade ID. Verify that conflicting order data, rejection reasons, or trade identifiers are detected and that saved order and execution data are preserved. |
| Persistence, concurrency, and rollback | Exercise PostgreSQL constraints, conflict-safe inserts, and locking with real PostgreSQL. Use separate transactions for competing operations and reload the committed state before asserting. After an unexpected event-processing failure, verify that both the processed-event record and the event's database changes roll back and that retrying the same event remains safe. |
| Kafka and event contracts | Use focused handler tests for routing or validation. For broker behavior, run the real serializer, listeners, and publisher against Kafka Testcontainers. Observe outgoing records through a separate consumer group and verify committed PostgreSQL state independently. Each assertion covers its own system. [Known risks](known-risks.md#lost-order-creation-event-after-a-kafka-send-failure) |

Use Portfolio approval and rejection events as inputs to Order Service scenarios. Portfolio Service owns tests for resource availability, reservations, balances, positions, and settlement. Order Execution Service owns tests for trade creation and the calculation of execution price and quantity.

## Verification responsibilities

- Add tests only when the user explicitly requests them. Ask before changing the intended behavior of an existing test.
- Run existing tests that exercise the affected behavior and use the smallest suite that verifies it. Use both suites when the change affects both regular and integration coverage.
- Report the commands run, relevant failures, and any tests that could not run. Identify behavior that remains unverified, including infrastructure checks when a test uses a mock at that boundary.
