# Portfolio Service testing

## Test organization

The test package root is `../src/test/java/com/tradebrim/portfolio`. Follow the existing package skeleton when placing tests.

| Location | What belongs there |
| --- | --- |
| `controller`, `dto`, `service`, `repository`, `messaging/handler` | Tests focused on a single component or layer. A repository test that needs PostgreSQL stays in `repository` and uses the `IT` suffix. |
| `integration` | Scenario tests that check how multiple components work together. `OrderApprovalIT` covers approval and reservations, `TradeSettlementIT` covers trade application, `KafkaTradingIT` covers trading through Kafka, `PortfolioHttpIT` checks portfolio creation against PostgreSQL, and `PortfolioApplicationIT` checks application startup with its infrastructure. |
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

The JPA test slice starts a disposable PostgreSQL instance through Testcontainers and applies the production Liquibase migrations. Each case seeds its own portfolio and asset and calls the service with an `OrderCreatedEvent`. The test reloads the portfolio, position, and processed order after commit to verify total cash and quantity, aggregate reservations, per-order reservations, and persisted decisions. A Mockito `EventPublisher` captures the outgoing decisions at the service boundary.

## Trade settlement

`TradeSettlementIT` approves orders through `OrderCreatedEvent` and settles them through `OrderExecutedEvent` against PostgreSQL. It verifies the committed balance, position, and reservation state.

| Scenario | Expected result |
| --- | --- |
| First BUY at $14.00 per unit with a cached price of $12.50 | Two units debit $28.00 and create a position. Settlement releases the order's $26.25 reservation and preserves the other BUY reservation. |
| SELL at $14.00 per unit with a cached price of $12.50 | Two units credit $28.00 and reduce the position by two. Settlement releases only the executed SELL's reserved units. |
| Valid BUY that leaves negative cash | Settlement commits with a balance of −$1.75 and emits an internal Spring event with a $1.75 shortfall. A subsequent BUY is rejected with `INSUFFICIENT_CASH`, and a SELL can reserve the available units. |
| SELL execution quantity differs from the approved quantity | The service rejects the execution and preserves the balance, position, and reservations. The order stays unexecuted. |

## Concurrency, idempotency, and rollback

| Suite | Scenario | Verified outcome |
| --- | --- | --- |
| `OrderApprovalIT` | Two concurrent BUY orders, then a separate case with two concurrent SELL orders | Each case starts two PostgreSQL transactions together with resources for only one order. One order is approved, one is rejected for insufficient resources, and only the approved order adds a reservation. The outgoing decisions match the saved decisions. |
| `OrderApprovalIT` | Redeliver `OrderCreatedEvent` with the same `eventId`, then send a new `eventId` for the same order ID | The original reservation remains and the publisher receives one approval decision. |
| `TradeSettlementIT` | Redeliver `OrderExecutedEvent` with the same `eventId`, then send a new `eventId` for the same trade ID | The trade settles once. The balance, position, and reservation remain at their post-settlement values after each redelivery. |
| `TradeSettlementIT` | Inject a failure after the BUY position write, then retry the same `OrderExecutedEvent` | PostgreSQL rolls back the cash debit, position update, reservation release, execution flag, processed-event record, and applied-trade record. The retry commits with the same `eventId` and trade ID. |

These PostgreSQL tests verify database behavior, calls to the mocked decision publisher, and the internal Spring shortfall signal. Kafka delivery and atomicity between PostgreSQL and Kafka are outside their scope.

### Run the approval and settlement scenarios

Use the Failsafe `it.test` filter to run the two PostgreSQL suites together. Set it to a single class name to run one suite.

```powershell
.\mvnw.cmd "-Dit.test=OrderApprovalIT,TradeSettlementIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw -Dit.test=OrderApprovalIT,TradeSettlementIT test-compile failsafe:integration-test failsafe:verify
```

## Repository integration tests

The `*RepositoryIT` classes share a JPA test slice with PostgreSQL Testcontainers and the production Liquibase migrations. Each test runs in a transaction that rolls back after the assertions. Tests reload affected entities after bulk updates to verify the database state.

- Portfolio and position tests cover reservation and release limits, the balance returned by a withdrawal, and the position insert-or-increment query.
- Processed event, processed order, and applied trade tests exercise conflict-safe inserts. The order tests also verify that only the first update marks an order as executed.
- The market price test verifies that a price one nanosecond newer replaces the stored price and that older and equal timestamps preserve it.

```powershell
.\mvnw.cmd "-Dit.test=*RepositoryIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw '-Dit.test=*RepositoryIT' test-compile failsafe:integration-test failsafe:verify
```

## Service unit tests

`OrderProcessingServiceTest` calls the public approval and settlement methods with Mockito collaborators and real `ProcessedOrder` instances. The regular Maven suite runs it without a Spring context, PostgreSQL, or Kafka.

| Area | Behavior under test |
| --- | --- |
| Approval | BUY requests the estimated cost plus the configured 5% buffer. SELL requests the ordered units without a price lookup. The service records the reserved resource and sends the approval decision. |
| Rejection | BUY and SELL for a portfolio unavailable to the user are rejected before reserving resources. Unsupported order types, missing usable prices, and insufficient resources produce the documented rejection reasons and record no reservation for the rejected order. |
| Settlement | BUY releases the recorded cash reservation, debits the actual execution cost, and adds units. SELL credits the actual proceeds, releases reserved units, and withdraws the executed quantity. A BUY that leaves the balance negative still settles and emits an internal shortfall signal. Zero and positive balances do not emit that signal. |
| Invalid execution | BUY and SELL reject both smaller and larger fills before changing resources. A rejected order cannot settle, and a different trade ID cannot settle an already executed order. |
| Business idempotency | A duplicate order ID produces no additional reservation or decision. An already applied trade ID does not settle again. |

`OrderEventProcessingServiceTest` verifies that redelivery with the same `eventId` stops before dispatching order approval or trade settlement again. `PricesServiceTest` verifies that BUY approval uses only a positive stored price and that price updates pass the event timestamp to PostgreSQL as epoch seconds with nanosecond precision. Both classes run in the regular Surefire suite.

### Deferred reconciliation check

The agreed behavior for a repeat with the same trade ID and order ID but a different execution price is to flag it for reconciliation without applying another settlement. The current `applied_trades` record contains the trade and order IDs, so it cannot compare execution prices. Tracking the price and testing the mismatch are a separate change.

## Kafka and market prices

`OrderEventHandlerTest` checks dispatch of `OrderCreatedEvent` and `OrderExecutedEvent` to `OrderEventProcessingService`, including the default handler for other events on the shared topic. `MarketDataEventHandlerTest` checks that the price listener passes the event's asset, price, and timestamp to `PricesService`.

`KafkaTradingIT` starts Kafka and PostgreSQL with Testcontainers and uses the application listeners and publisher. A separate consumer group reads the published order decisions. The test context supplies mock JWT beans, so running this suite requires Docker and the container images but no local Auth Service key.

| Kafka input | Verified outcome |
| --- | --- |
| `OrderCreatedEvent` with sufficient cash | `OrderApprovedEvent` carries the original order, and PostgreSQL records the approval and buffered cash reservation. |
| `OrderCreatedEvent` with insufficient cash | `OrderRejectedEvent` carries the order ID and `INSUFFICIENT_CASH`, and PostgreSQL records the rejection with zero reserved cash. |
| `OrderExecutedEvent` for an approved BUY | PostgreSQL records the applied trade and execution flag, debits the actual execution cost, releases the cash reservation, and creates the position. |
| Newer `PriceUpdatedEvent` followed by an older event for the same asset | The test waits for PostgreSQL to store the newer price, sends the older update, and waits for the market data consumer group's committed offset to pass that record before checking that the newer price is still stored. The two event timestamps differ by one nanosecond. |

The approval and rejection tests check Kafka delivery and committed PostgreSQL state independently. The current publisher and database transaction provide separate guarantees, so these assertions establish the result in each system during successful processing. [Transactions and idempotency](architecture.md#transactions-and-idempotency)

### Run the Kafka scenarios

```powershell
.\mvnw.cmd "-Dit.test=KafkaTradingIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw -Dit.test=KafkaTradingIT test-compile failsafe:integration-test failsafe:verify
```

## REST API and portfolio access

| Test class | Scope | Verified behavior |
| --- | --- | --- |
| `PortfolioCreateRequestTest` | Bean Validation in the Surefire suite | Valid name length boundaries and positive cash are accepted. Missing or invalid names and missing, zero, or negative cash fail validation. |
| `PortfolioControllerTest` | Controller unit tests in the Surefire suite | The controller passes the UUID from the JWT subject to the services for creation, portfolio reads, and position reads. |
| `PortfolioHttpTest` | Spring MVC slice in the Surefire suite | MockMvc uses the real security filters, role mapping, controller, and services with a mock JWT decoder and mock repositories. Requests without a token return `401`, a token without the `TRADER` role returns `403`, a trader can read their own portfolio and positions, and requests for a foreign portfolio or its positions return `404`. Invalid create requests return `400` before repository access. |
| `PortfolioHttpIT` | MockMvc and PostgreSQL via Testcontainers in the Failsafe suite | Creating a portfolio returns `200`. Reusing the name for the same JWT subject returns `409` and preserves the original balance. The same name can be created for a different JWT subject. |

`PortfolioHttpIT` applies the production Liquibase migrations and checks PostgreSQL after the HTTP requests complete. It uses a test JWT, disables Kafka listeners, and requires only the PostgreSQL container. See the [REST API reference](rest-api.md) for endpoint behavior.

### Run the REST scenarios

```powershell
.\mvnw.cmd "-Dtest=PortfolioCreateRequestTest,PortfolioControllerTest,PortfolioHttpTest" test
.\mvnw.cmd "-Dit.test=PortfolioHttpIT" test-compile failsafe:integration-test failsafe:verify
```

```bash
./mvnw -Dtest=PortfolioCreateRequestTest,PortfolioControllerTest,PortfolioHttpTest test
./mvnw -Dit.test=PortfolioHttpIT test-compile failsafe:integration-test failsafe:verify
```
