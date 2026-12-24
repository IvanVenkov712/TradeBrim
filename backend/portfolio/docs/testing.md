# Portfolio Service testing

## Test organization

The test package root is `src/test/java/ivan/tradebrim/portfolio`. Follow the existing package skeleton when placing tests.

| Location | What belongs there |
| --- | --- |
| `controller`, `service`, `repository`, `messaging/handler` | Tests focused on a single component or layer. A repository test that needs PostgreSQL stays in `repository` and uses the `IT` suffix. |
| `integration` | Scenario tests that check how multiple components work together. `OrderApprovalIT` covers the approval workflow, and `PortfolioApplicationIT` checks application startup with its infrastructure. |
| `support` | Test helpers, data factories, configuration classes, and the launcher used to start the application with test containers. |

Use the `*Test.java` suffix for tests run regularly during development. Keep this suite independent of external infrastructure such as Docker, PostgreSQL, and Kafka. Use `*IT.java` for tests that need heavier infrastructure. The suffix selects the Maven runner, while the package reflects the scope of the test.

## Running the tests

Run the commands from the Portfolio Service directory with Java 21.

| Suite | PowerShell | macOS or Linux |
| --- | --- | --- |
| Regular tests via Surefire | `.\mvnw.cmd test` | `./mvnw test` |
| Integration tests only via Failsafe | `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify` | `./mvnw test-compile failsafe:integration-test failsafe:verify` |
| Both suites | `.\mvnw.cmd verify` | `./mvnw verify` |

The integration suite requires a running Docker-compatible container runtime. `PortfolioApplicationIT` provisions PostgreSQL and Kafka through Testcontainers and uses the `dev` profile and JWT public key described in the local development guide. [Local development](local-development.md)

## Order approval and reservations

`OrderApprovalIT` processes market orders through `OrderEventProcessingService`. It checks that an approval earmarks only the required resources, a rejection preserves existing reservations, and the decision sent to the publisher matches the result recorded in PostgreSQL.

| Scenario | Expected result | Why it matters |
| --- | --- | --- |
| BUY with exactly enough available cash | Two units at $12.50 require $26.25 with a 5% buffer. With $36.25 cash and $10.00 already reserved, the order is approved and total reserved cash becomes $36.25. | Verifies the inclusive availability boundary, the buffer, and the existing cash reservation. |
| BUY with one cent too little available cash | With $36.24 cash and $10.00 already reserved, the same order is rejected with `INSUFFICIENT_CASH`. | The unbuffered cost fits, so this catches approval that skips the buffer or uses total cash. |
| BUY with a missing or zero market price | Both cases produce `UNKNOWN_MARKET_PRICE`. | A BUY requires a positive price to calculate its reservation. |
| SELL with exactly enough available units | With 10 units owned and 3 reserved, a request for 7 is approved and total reserved quantity becomes 10. | Verifies the inclusive quantity boundary and that a SELL can be approved without a cached market price. |
| SELL with one unit too few available, or no position | A request for 8 when only 7 are available is rejected with `INSUFFICIENT_POSITION`. Selling a missing position produces the same reason and creates no position. | Prevents a SELL from using units already reserved or units the portfolio does not own. |
| BUY or SELL against another user's portfolio | Both sides produce `PORTFOLIO_NOT_FOUND` even though the portfolio has sufficient resources. | Confirms that ownership is required before resources can be reserved. |

### How the tests work

The JPA test slice starts a disposable PostgreSQL instance through Testcontainers and applies the production Liquibase migrations. Each case seeds its own portfolio and asset and calls the service with an `OrderCreatedEvent`. The service commits its own transaction before the test reloads the portfolio, position, and processed order. These reads verify the total cash and quantity, aggregate reservations, per-order reservations, and persisted decision.

A Mockito `EventPublisher` captures the single outgoing decision and lets the test verify the approved order or the rejected order ID and reason. This exercises the service up to the publisher boundary. Kafka delivery and database/Kafka atomicity are outside these tests.

### Run the order approval scenario

Use Failsafe's `it.test` filter to run just this scenario suite.

```powershell
.\mvnw.cmd "-Dit.test=OrderApprovalIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw -Dit.test=OrderApprovalIT test-compile failsafe:integration-test failsafe:verify
```

The focused suite provisions its own PostgreSQL container and uses a mocked publisher.

## OrderProcessingService unit tests

`OrderProcessingServiceTest` calls the public approval and settlement methods with Mockito collaborators and real `ProcessedOrder` instances. The regular Maven suite runs it without a Spring context, PostgreSQL, or Kafka.

| Area | Behavior under test |
| --- | --- |
| Approval | BUY requests the estimated cost plus the configured 5% buffer. SELL requests the ordered units without a price lookup. The service records the reserved resource and sends the approval decision. |
| Rejection | Unavailable portfolios, unsupported order types, missing usable prices, and insufficient resources produce the documented rejection reasons and record no reservation for the rejected order. A duplicate order ID produces no additional reservation or decision. |
| Settlement | BUY releases the recorded cash reservation, debits the actual execution cost, and adds units. SELL credits the actual proceeds, releases reserved units, and withdraws the executed quantity. A BUY that leaves the balance negative still settles and emits an internal shortfall signal. Zero and positive balances do not emit that signal. |
| Invalid execution | Both smaller and larger fills are rejected under the full-fill policy. A rejected order cannot settle, and a different trade ID cannot settle an already executed order. |

These tests check service decisions and their calls to collaborators. Database atomicity, rollback, and Kafka delivery require infrastructure tests. The shortfall assertion checks the internal signal and leaves the Kafka event schema outside its scope.

### Deferred reconciliation check

The agreed behavior for a repeat with the same trade ID and order ID but a different execution price is to flag it for reconciliation without applying another settlement. The current `applied_trades` record contains the trade and order IDs, so it cannot compare execution prices. Tracking the price and testing the mismatch are a separate change.
