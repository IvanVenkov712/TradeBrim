# AGENTS.md — Portfolio Service

## Scope

The Portfolio Service is a microservice in TradeBrim, an event-driven trading simulation system. It owns portfolios, cash balances, asset positions, and order reservations. It approves or rejects orders based on resource availability and applies executed trades to portfolios.

Order creation and lifecycle management belong to the Order Management Service. Trade execution and execution prices belong to the Order Execution Service. Do not move these responsibilities into the Portfolio Service.

## Technology Stack

- Java 21, Spring Boot, Maven
- Spring Data JPA, Hibernate, PostgreSQL, Liquibase
- Spring for Apache Kafka
- Spring Security (OAuth2 Resource Server / JWT)
- JUnit and Testcontainers

Use `pom.xml` and the existing configuration as the source of truth for dependency versions. Consult the latest official documentation, but use APIs compatible with the project's installed versions. Avoid deprecated APIs.

## Business Rules

- Support market BUY and SELL orders, whole asset units, USD, and full fills only.
- Short selling and margin-based order approval are not supported.
- Position quantities must never become negative.
- Approve BUY orders only when available cash covers the estimated cost at approval time; reject if no usable market price is available.
- Approve SELL orders only when the requested quantity is available.
- Reservations earmark resources without immediately changing total cash or position quantity.
- Available cash = cash - reserved cash; available quantity = quantity - reserved quantity.
- Reserved cash must be non-negative. Reserved quantity must be non-negative and must not exceed the position quantity.
- An already executed BUY may result in negative cash due to a price change. Do not reject an already executed trade solely for this reason. Disallow further buys while cash is negative; allow sells of available owned assets. Report cash shortfalls for reconciliation.
- Each portfolio belongs to a user. Portfolio names are unique per user, and each portfolio has at most one position per asset.
- Use `BigDecimal` for monetary values and prices and `BigInteger` for whole asset quantities. Do not use floating-point types for these values.

## Event Processing

- `OrderCreatedEvent`: validate the order and ownership, check availability, atomically reserve resources, record the reservation, and publish either `OrderApprovedEvent` or `OrderRejectedEvent`.
- `OrderExecutedEvent`: apply the trade using its actual execution price and quantity, and release the corresponding reservation atomically. Create a missing position when applying a BUY. Flag inconsistent executions for reconciliation rather than silently ignoring them or producing negative positions.
- `PriceUpdatedEvent`: update the local market price cache. An older price update must not overwrite a newer one.
- Preserve existing event contracts and avoid introducing breaking changes without approval. The cash shortfall event contract is not yet finalized.

## Transactions and Consistency

- Availability checks and reservations must be atomic. Avoid separate read-then-write checks that can lead to oversubscription under concurrent requests.
- Prefer conditional database updates and appropriate database constraints where they directly enforce business invariants.
- Keep each logical database operation within an appropriate transaction. Trade application and reservation release must succeed or fail together.
- Prevent duplicate processing of events through persistent event IDs. Record the event ID and apply its database changes within the same transaction.
- Protect against duplicate business operations even when event IDs differ (e.g., duplicate application of the same trade or duplicate reservation for the same order).
- Do not use a caught database constraint violation as a normal deduplication mechanism inside an already failed PostgreSQL transaction. Prefer conflict-safe inserts where appropriate.
- Treat expected business rejections, such as insufficient available cash or quantity, as normal business outcomes. Prefer explicit results over exceptions when rejection is part of the ordinary workflow.
- Do not swallow technical failures or claim that a failed operation succeeded. Preserve safe retry behavior and idempotency.

## Current Scope: Transactional Outbox

**Transactional outbox is explicitly deferred to a later development stage.**

- Do not implement an outbox table, outbox publisher, polling job, CDC integration, or alternative outbox infrastructure at this stage.
- Retain the existing event publishing approach unless the user explicitly requests a change.
- Database transactions and Kafka publication are not currently guaranteed to be atomic. Acknowledge this limitation when relevant; do not claim end-to-end atomicity or exactly-once processing.
- Keep database transaction boundaries and event publishing responsibilities clear so that an outbox can be introduced later without unnecessary redesign.
- During reviews, identify outbox-related failure windows as known limitations, not as requirements to implement outbox now. Continue addressing unrelated correctness and consistency problems.

## Code and Architecture Guidelines

- Follow existing package structure, naming conventions, and service boundaries.
- Keep business logic in the service layer, persistence operations in repositories, and Kafka entry points in the messaging layer.
- Use constructor-based dependency injection. Prefer straightforward, maintainable implementations over unnecessary abstractions.
- Enforce data integrity through Liquibase migrations and PostgreSQL constraints where appropriate. Do not rely solely on application-side validation.
- Enforce ownership and authorization for user-facing operations; do not trust user-supplied identity fields over authenticated identity.
- Do not introduce new dependencies, change public contracts, or make major architectural changes without approval.
- Do not access databases owned by other microservices directly.

## Testing and Verification

- Do not add new tests unless explicitly requested. Avoid generating large amounts of boilerplate test code unnecessarily.
- Add or update tests for changed behavior, especially resource reservations, duplicate events, concurrent orders, transaction rollback, and trade application.
- Cover insufficient resources, negative-position prevention, execution-price differences, and the intended negative-cash policy.
- Prefer Testcontainers with PostgreSQL for database-specific behavior and concurrency tests.
- Name tests for regular development `*Test.java` and run them with Maven Surefire through `./mvnw test`. Keep them independent of external infrastructure.
- Name tests that need heavier infrastructure `*IT.java` and run them separately with Maven Failsafe through `./mvnw test-compile failsafe:integration-test failsafe:verify`. Run both suites with `./mvnw verify`. Use `.\mvnw.cmd` on Windows.
- Follow the existing skeleton under `src/test/java/ivan/tradebrim/portfolio`. Keep component-focused tests in the corresponding packages and put scenarios that exercise interactions across components in `integration`.
- Put test helpers, test data factories, and test configuration classes in `support`. See [Testing](docs/testing.md) for suite requirements and commands. Report unrun tests and failures.

## Working with the User

- Respond in English unless requested otherwise. Keep source code, identifiers, and technical documentation in English.
- Be direct and technically precise. Explain non-obvious trade-offs and challenge decisions when they create meaningful risks.
- Prioritize understanding and targeted guidance over generating large amounts of code unnecessarily.
- Inspect the relevant existing code and README before proposing changes. Distinguish current implementation from intended behavior; do not assume unfinished workflows already exist.
- Keep changes within the requested scope. Do not implement deferred features such as short selling, partial fills, or transactional outbox without explicit approval.
- When asked for a review, focus on more important and immediate issues. Do not spend time on some theoretical risks unless explicitly requested.
